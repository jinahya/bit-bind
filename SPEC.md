# bit-bind specification (sketch)

The working spec for bit-bind's bindings: which Java types bind, which annotations apply, and the exact wire format of
each. It is a sketch and changes freely; `CLAUDE.md` describes the code as it is.

Status: **done** (implemented and tested), **wip** (partly implemented, untested), **proposed** (agreed direction, no
code), **open** (undecided).

## Principles

- **Basic types, the JAXB/JSON-B/JPA way.** A fixed list of types binds without configuration. Anything else needs
  `@BitbCodec`.
- **bit-io's wire format, exactly.** A basic type is built in only when bit-io has an encoding for it, or when the
  composition is unambiguous. Types without a natural bit format stay with `@BitbCodec`. JPA and JSON-B can build in
  `BigDecimal` or `java.time.*` because their targets (SQL types, JSON text) already define the representation. A bit
  stream defines none, so a format we chose would be invented, not mirrored.
- **Wrappers are first-class.** Binding users (e.g. of persistence) tend to model with wrappers (`Boolean`,
  `Integer`, ...), and a wrapper expresses nullability. So wrappers bind, and their `null` is part of the wire format.
- **Explicit where the wire format depends on a choice.** Sizes have no defaults. A wrapper type must carry its
  annotation, since its nullability changes the wire size.
- **Lenient on primitives.** `nullable` on a primitive is ignored at runtime. The processor warns when it is `true`.
- **Never write a value that doesn't fit.** bit-io writes only the lower `size` bits, so bit-bind range-checks every
  narrowed value before writing (see [Range checks](#range-checks)).
- **Fail fast.** Every binding error is an `IllegalArgumentException` at `reader(...)`/`writer(...)` time, prefixed
  with `Type.property`. Writing `null` to a non-nullable property throws `NullPointerException("name is null")`, or
  `"name[i] is null"` for an element.

## Basic types

| Type | Annotation | Default wire format | Status |
|---|---|---|---|
| `boolean` | `@BitbBoolean` (ignored) | 1 bit | done |
| `byte` `short` `int` `long` `char` | `@BitbIntegral` (optional; → `@BitbIntegral{Signed,Unsigned}`, proposed) | full width | done |
| `float` `double` | `@BitbFloating` (optional) | full width | done |
| `Boolean` | `@BitbBoolean` (**required**) | 1 bit; +1 presence bit if nullable | done |
| `Byte` `Short` `Integer` `Long` `Character` | `@BitbIntegral` (**required**) | `size` bits; +1 presence bit if nullable | done |
| `Float` `Double` | `@BitbFloating` (**required**) | `1+e+f` bits; +1 presence bit if nullable | done |
| nested record / `@BitbStruct` class | — | its properties, in order | done |
| arrays of the above | `@BitbCount` or `@BitbLength` | see [Arrays](#arrays) | done / wip |
| `byte[]` | implicit `@BitbLength(size = 31)` | bit-io `ByteArrayReader/Writer` | wip |
| `Byte[]` `char[]` `Character[]` | omitted for now: no special handling, just ordinary arrays | `@BitbCount`/`@BitbLength`, element annotations per element | deferred |
| `String` | `@BitbLength`/`@BitbCount` as `byte[]`, plus optional `@BitbString` | see [Strings](#strings) | wip (UTF-8 only) |
| `UUID` | — | 2 × `long`, 128 bits | proposed |
| enums | optional `@BitbEnumerated` (+ `@BitbEnumeratedValue`), as JPA | `ORDINAL`, 32 bits | proposed |
| `BigInteger` `BigDecimal` `java.time.*` `Date` `URI` | — | — (`@BitbCodec`) | deferred |
| anything else | `@BitbCodec` | the codec's | done |

## Nullability

A `nullable` property uses bit-io's `BitReaders.nullable`/`BitWriters.nullable`: a 1-bit presence flag (`1` = present),
followed by the value only when present.

| Annotation | `nullable` default | Applies to |
|---|---|---|
| `@BitbBoolean` | none (required) | `Boolean` |
| `@BitbIntegral` | `false` | `Byte` `Short` `Integer` `Long` `Character` |
| `@BitbFloating` | `false` | `Float` `Double` |
| `@BitbLength` | `false` | the whole array / `String` |
| `@BitbCodec` | always (passes `null` through) | any |

For an array, the numeric/boolean annotations' `nullable` applies **per element**. The array itself is nullable only
through `@BitbLength(nullable = true)`.

## Annotations

### `@BitbIntegral(size, unsigned = false, nullable = false)` — done

- `byte`/`short`/`int`/`long` and their wrappers: signed `1..width`, unsigned `1..width-1`.
- `char`/`Character`: `1..16`, always unsigned (`unsigned` is ignored).
- **`byte[]`: each element takes its lower `size` bits** (sign-extended when signed). With an inline length, this is
  bit-io's `ByteArrayReader/Writer(lengthSize, unsigned, size)`; e.g.
  `@BitbIntegral(size = 7, unsigned = true) byte[]` for 7-bit bytes.

### `@BitbIntegralSigned(size, nullable = false)` / `@BitbIntegralUnsigned(size, nullable = false)` — proposed

These replace `@BitbIntegral(size, unsigned)` with one annotation per signedness. There's no `unsigned` flag to forget,
and no flag that is silently ignored (as `unsigned` is on `char` today). Each **verifies `size` against the property's
type** (the element type for arrays, and the primitive type for wrappers), using bit-io's ranges:

| Type | `@BitbIntegralSigned` | `@BitbIntegralUnsigned` | bit-io |
|---|---|---|---|
| `byte` / `Byte` / `byte[]` elements | `1..8` | `1..7` | `readByte` / `readUnsignedByte` |
| `short` / `Short` | `1..16` | `1..15` | `readShort` / `readUnsignedShort` |
| `int` / `Integer` | `1..32` | `1..31` | `readInt` / `readUnsignedInt` |
| `long` / `Long` | `1..64` | `1..63` | `readLong` / `readUnsignedLong` |
| `char` / `Character` | **rejected** (`char` is unsigned) | `1..16` | `readChar` |
| anything else | rejected | rejected | — |

- Error format: `Type.property: @BitbIntegralUnsigned.size for int must be in 1..31, but was 32`, reported by both the
  runtime and the processor, at the `size` element.
- Both annotations on the same property: rejected. They conflict with `@BitbFloating`/`@BitbBoolean` the same way
  `@BitbIntegral` does.
- `nullable` works as described in [Nullability](#nullability).
- Without either annotation, a primitive takes its full width (signed; `char` 16 bits unsigned), and a wrapper is
  rejected.
- `@BitbCount` targets and `byte[]` element bits are unchanged, except that the signedness now comes from which
  annotation is used.

Open: naming, and dropping `@BitbIntegral` (open question 8). The sketch annotations exist package-private in the
working tree, unused.

### `@BitbFloating(exponentSize, fractionSize, nullable = false)` — done

`float`/`Float`: `2..8`/`2..23`; `double`/`Double`: `2..11`/`2..52`. Takes `1 + exponentSize + fractionSize` bits (bit-io
`readFloat`/`readDouble(e, f)`).

### `@BitbBoolean(nullable)` — done

Required on `Boolean`, ignored on `boolean`, and rejected elsewhere. Issue #1 proposes extending it to numeric types
(zero = `false`, non-zero = `true`).

### `@BitbCount("name")` — done

The element count is held by an **earlier** primitive integral property (or a coded one). It is mutually exclusive with
`@BitbLength`.

### `@BitbLength(size, nullable = false)` — wip

An **inline**, unsigned length prefix of `size` bits (`1..31`, bit-io's `lengthSize`).

| Target | Wire format |
|---|---|
| `byte[]` | bit-io `ByteArrayReader/Writer(size, unsigned, elementSize)` |
| `String` | as `byte[]`, over the encoded bytes; see [Strings](#strings) |
| any other array | `size`-bit length, then each element (the same layout as `ByteArrayWriter`) |

- **Implicit `size = 31`** on the basic types `byte[]` and `String` (up to `Integer.MAX_VALUE`). Any other array needs
  `@BitbCount` or `@BitbLength`.
- A length that doesn't fit in `size` bits is rejected at write time.
- Rejected on non-array, non-`String` types, with `@BitbCount`, with `@BitbCodec`, and with `@BitbTransient`.

```java
record Packet(byte[] payload,                                      // 31-bit length + 8 bits each
              @BitbLength(size = 8) String name,                   // 8-bit length + UTF-8 bytes (see Strings)
              @BitbLength(size = 4) @BitbIntegral(size = 7, unsigned = true) byte[] septets,
              @BitbLength(size = 4) int[] values,                  // 4-bit length + 32 bits each
              @BitbLength(size = 16, nullable = true) byte[] extra,
              byte n, @BitbCount("n") long[] counted) {
}
```

### `@BitbString(charset = "UTF-8", size = 8)` — proposed

How a `String`'s text maps to bytes. Both elements have defaults because they describe a full-width default, the same
way a primitive without `@BitbIntegral*` takes its full width. The annotation is optional. See [Strings](#strings).

- `charset`: the charset the text is encoded to and decoded from. It is resolved eagerly with `Charset.forName` at
  `reader(...)`/`writer(...)` time, and an illegal or unsupported name is an `IllegalArgumentException` prefixed with
  `Type.property`. The processor reports an *illegal* name (`IllegalCharsetNameException`) as an error. It reports an
  *unsupported* one only as a warning, since the compiler's JVM may support different charsets than the runtime's.
- `size`: the number of **lower bits** read/written per encoded byte, `1..8`.
  - `8` is full bytes, bit-io's `ByteArrayReader/Writer.Signed8`, exactly as `StringReader/Writer`.
  - `1..7` is unsigned lower bits, bit-io's `ByteArrayReader/Writer(lengthSize, true, size)`.
  - There's no signedness choice: below 8 bits "lower bits" can only mean unsigned, and at 8 bits both give the same
    bits.
- Rejected on any type other than `String`, including `byte[]` (use `@BitbIntegral*` there).

### `@BitbCodec(X.class)`, `@BitbStruct(order)`, `@BitbCreator`, `@BitbTransient` — done

As described in `CLAUDE.md`. `@BitbCodec` and `@BitbTransient` each exclude every sizing annotation (`@BitbIntegral`,
`@BitbFloating`, `@BitbBoolean`, `@BitbLength`, `@BitbCount`, `@BitbString`, `@BitbEnumerated`).

## Enums

These follow Jakarta Persistence's `@Enumerated`/`EnumType` and its `@EnumeratedValue` (added in 3.2), with the `Bitb`
prefix: `@BitbEnumerated(BitbEnumType)`, `BitbEnumType { ORDINAL, STRING }`, and `@BitbEnumeratedValue`. bit-bind
declares its own types; there's no dependency on `jakarta.persistence`.

### `@BitbEnumerated(value = BitbEnumType.ORDINAL)` — proposed

Placed on an enum-typed property (or an enum array, applying per element). As in JPA, it's optional, and the default
is `ORDINAL`.

| `BitbEnumType` | The value written | Encoded as | Sized by |
|---|---|---|---|
| `ORDINAL` | `ordinal()`, or the `@BitbEnumeratedValue` field (`byte`/`short`/`int`) | an integral | `@BitbIntegralSigned/Unsigned` on the property. Without one: the full width of `int`, or of the value field's type |
| `STRING` | `name()`, or the `@BitbEnumeratedValue` field (`String`) | a `String` | [Strings](#strings): `@BitbLength`/`@BitbCount`, `@BitbString` |

- **Size checks by type**: `@BitbIntegral*` on an `ORDINAL` enum is checked against `int`, or against the value
  field's type (e.g. `@BitbIntegralUnsigned(size = 8)` on a `byte`-valued enum is rejected, since the range is
  `1..7`).
- **Nullability**: an enum is a reference type. `ORDINAL` takes `nullable` from `@BitbIntegral*` and `STRING` from
  `@BitbLength`, as for wrappers and `String`. Without either, it's non-null, and writing `null` throws
  `NullPointerException("name is null")`.
- **Reading an unknown value** (an ordinal out of range, or a name/value matching no constant) is a data error, not a
  binding error: an `IOException` at read time, like an invalid count.
- **Writing a value that doesn't fit** the size (e.g. ordinal `9` in `@BitbIntegralUnsigned(size = 3)`) must be
  rejected at write time, by **bit-bind's** range check (see [Range checks](#range-checks)). bit-io masks it silently.
- `@BitbEnumerated` on a non-enum is rejected. It conflicts with `@BitbFloating`/`@BitbBoolean`, and `STRING`
  conflicts with `@BitbIntegral*` (use `@BitbString`). An enum can't be a `@BitbCount` target.
- Like JPA's `ORDINAL`, ordinals are fragile: reordering or inserting constants changes the wire. `@BitbEnumeratedValue`
  (or `STRING`) is the stable choice.

### `@BitbEnumeratedValue` — proposed

Placed on **one field of the enum class** that supplies each constant's wire value instead of `ordinal()`/`name()`.
It follows JPA's rules:

- It must be `final`, and of type `byte`/`short`/`int` for `ORDINAL`, or `String` for `STRING`. A type that doesn't
  match the property's `BitbEnumType` is rejected.
- Its value must be non-null and **distinct** for each constant. It's checked eagerly at `reader(...)`/`writer(...)`
  time, by reading every constant's value (through the given lookup, since the field is usually private).
- At most one per enum. It's rejected on a field of a non-enum class.
- The processor checks the placement, `final`, the type, and uniqueness per enum. Distinct values can only be checked
  at runtime.

```java
enum Color { RED, GREEN, BLUE }

enum Level {
    LOW(1), HIGH(9);
    @BitbEnumeratedValue final byte code;
    Level(final int code) { this.code = (byte) code; }
}

enum Unit {
    METER("m"), FOOT("ft");
    @BitbEnumeratedValue final String symbol;
    Unit(final String symbol) { this.symbol = symbol; }
}

record Reading(Color color,                                                   // ORDINAL, 32 bits
               @BitbIntegralUnsigned(size = 2) Color small,                   // ORDINAL, 2 bits
               @BitbIntegralUnsigned(size = 4, nullable = true) Level level,  // 1 bit, +4 bits (code) when present
               @BitbEnumerated(BitbEnumType.STRING) @BitbLength(size = 4) Color name, // 4-bit length + "RED"...
               @BitbEnumerated(BitbEnumType.STRING) @BitbLength(size = 3) Unit unit,  // 3-bit length + "m"/"ft"
               byte n, @BitbCount("n") @BitbIntegralUnsigned(size = 2) Color[] colors) {
}
```

## Strings

**A `String` is a `byte[]` plus a charset.** On the wire it is exactly the `byte[]` of `value.getBytes(charset)`, and it
is read back as `new String(bytes, charset)`. This is how bit-io builds its own `StringReader/Writer` (over
`ByteArrayReader/Writer`). The **length** works as for `byte[]`. The **text-to-bytes mapping** is `@BitbString`'s.

| Annotation | On `String` | Status |
|---|---|---|
| `@BitbLength(size, nullable)` | an inline length of the **encoded byte count**; implicit `size = 31` | wip |
| `@BitbCount("n")` | the encoded byte count is held by the earlier property `n`; the writer rejects a mismatch | proposed |
| `@BitbString(charset, size)` | the charset (`UTF-8`) and the lower bits per encoded byte (`8`) | proposed |
| `@BitbIntegral*` / `@BitbFloating` / `@BitbBoolean` | rejected; use `@BitbString(size = ...)` | proposed |

Equivalences with bit-io (same bits, exactly):

| Binding | bit-io |
|---|---|
| `String` | `new StringReader/Writer(31, UTF_8)` |
| `@BitbLength(size = 8) @BitbString(charset = "ISO-8859-1") String` | `new StringReader/Writer(8, ISO_8859_1)` |

```java
record Greeting(String text,                                                  // 31-bit length + UTF-8 bytes
                @BitbLength(size = 8) @BitbString(charset = "UTF-16BE") String wide,
                @BitbLength(size = 5) @BitbString(charset = "ISO-8859-1", size = 7) String code, // 7 bits per byte
                @BitbIntegralUnsigned(size = 7) byte n,
                @BitbCount("n") String counted) {                             // n UTF-8 bytes, no prefix
}
```

Rules:
- **Encoding and decoding follow bit-io and the JDK, with no strictness of our own.** Unmappable characters are
  replaced on write (`String#getBytes(Charset)`), and malformed input is replaced on read (`new String(byte[], Charset)`).
  Strict validation is the caller's responsibility, as bit-io decided for `StringReader/Writer`.
- An encoded byte that doesn't fit `size` (e.g. `é` in UTF-8 with `size = 7`) must be rejected at write time, by
  **bit-bind's** range check (see [Range checks](#range-checks)). bit-io masks it silently.
- `@BitbCount` on a `String` means the caller must set `n` to the *encoded* length before writing. That is awkward,
  but consistent with `byte[]`. `@BitbLength` is the natural choice.
- Nullability comes from `@BitbLength(nullable = true)`, as for arrays.
- Implementation note: the wip code uses `StringReader/Writer(lengthSize, UTF_8)`. Supporting `@BitbString.size` and
  `@BitbCount` means composing `ByteArrayReader/Writer` with the charset directly, as bit-io itself does.

## Arrays

| Form | Wire format | Status |
|---|---|---|
| `@BitbCount("n") T[]` | the elements only; the count comes from `n` | done |
| `@BitbLength(size = s) T[]` | an `s`-bit length, then the elements | wip |
| `byte[]` (no annotation) | a 31-bit length, then 8 bits each | wip |

Element annotations (`@BitbIntegral`/`@BitbFloating`/`@BitbBoolean`) apply to each element. Only one-dimensional
arrays are supported.

## Range checks

**Found by the blind review, and verified.** bit-io's narrowed writes mask the value without checking it.
`AbstractBitOutput.unsigned8` does `value & ((1 << size) - 1)`, and `writeInt(size, v)` writes the sign bit plus the
low `size - 1` bits. Today's bit-bind passes values straight through, so:

- A 3-bit unsigned `@BitbCount` holding `8`, with an 8-element array, passes the length-equality check and is written
  as `0`. The reader then interprets the payload as whatever follows. **Silent wire corruption.**
- The same happens for any narrowed integral, for `byte[]`/`String` element bits, and for enum codes.

Rule (proposed, high priority): before writing, check every narrowed integral value against its range: signed `N` bits
is `-2^(N-1)..2^(N-1)-1`, unsigned is `0..2^N-1`. Special-case the full carrier width to avoid overflow in the bound.
Out of range is an `IllegalArgumentException("name: value(8) doesn't fit in 3 unsigned bits")`. A `@BitbCodec` used
as a count must round-trip the count's logical value.

## Write atomicity and decoder limits

Also from the blind review (proposed):

- **Preflight before writing.** Today the writer captures all values, then writes property by property. A count
  mismatch, a `null` element, or (once added) a range failure can throw after earlier bits are already written, leaving
  a partial message. Run the built-in checks (nullability, ranges, counts, length fits) against the captured values
  first, then write. Document that I/O errors and custom-codec failures can still leave partial output. A caller who
  needs atomic emission can stage the frame in a buffer.
- **Bound allocation by decoded lengths.** `@BitbCount`/`@BitbLength` values, and bit-io's `ByteArrayReader`, allocate
  straight from the decoded length. A few malformed bits can request a ~2 GiB array before the missing payload is
  noticed. Enforce limits before allocating, uniformly for arrays and strings. When a bit-io delegate can't enforce
  the limit, the binding reads the length itself. Limits come from:
  - `BitbConfig` (proposed, immutable, passed to `reader(...)`): operational limits only (`maxSequenceElements`,
    `maxDecodedBytes`, `maxDepth`). It must never change the bits produced, unlike JSON-B's `JsonbConfig`, which can.
  - `@BitbMaxLength(n)` (proposed): a per-property protocol maximum.

## Annotation processor

`BitbProcessor` mirrors the runtime rules for the sizing annotations. It reports each error at the offending annotation
element, and warns about `nullable = true` on primitives (and, proposed, about an unsupported `@BitbString.charset`).

**One `Processor`, split internally as it grows.** One entry point per annotation family is the norm (e.g. Hibernate
Validator's processor delegates to per-rule checks). Several processors would run in no guaranteed order and scan the
same elements again. The cross-annotation rules (`@BitbCodec`, `@BitbTransient`, conflicting sizing annotations)
need every annotation on an element at once anyway. Once more rule families arrive (`@BitbCount` targets,
`@BitbStruct.order`, `@BitbCodec` type arguments, `@BitbString`), keep a thin `process()` that dispatches to small
package-private checks.

- It only validates. It never generates code, so multiple rounds don't matter. It returns `false`, so it claims no
  annotations.
- It removes the duplicate that javac exposes for a record component and its backing field.
- The rules are written twice: with `Class<?>` at runtime and with `TypeMirror` in the processor. The range constants
  are duplicated as well, since the API exports only `com.github.jinahya.bit.bind` and we don't want a public
  constants holder. Mirrored tests on both sides are the safeguard.

## Blind review (Codex, 2026-12-02)

Codex analyzed the code and bit-io against JAXB 4.0, Jakarta Persistence 3.2/4.0-M4 and JSON-B 3.0, without seeing
this spec or our discussion. Where it agrees, the decision is stronger. Where it differs, the alternative is recorded
here, not adopted. Its verified risks are in [Range checks](#range-checks) and
[Write atomicity and decoder limits](#write-atomicity-and-decoder-limits).

### Agreements

- bit-io's 1-bit presence flag for `null`. Reject `nullable` where it can't apply (Codex: reject it on primitives;
  ours: ignore it with a warning).
- An earlier-property count (`@BitbCount`) and an inline prefix (`@BitbLength`, `1..31`), with the same rules for
  arrays and strings.
- `BigInteger`, `BigDecimal`, `java.time`: codecs/adapters, since the protocol must choose signedness, scale, epoch,
  zone and so on.
- `UUID` as 128 bits, most significant `long` first (Codex: as an opt-in codec, not built in).
- `String`: UTF-8 by default, `@BitbString(charset)`, and the length counts encoded octets.
- Declaration order for records, with `@BitbStruct(order)` as an exhaustive assertion. Exhaustive order for classes.
  Field access. Shadowing rejected. Excluded members take zero bits.
- `@BitbCodec` stays as the whole-property escape hatch.
- Conditional fields keyed by an earlier boolean (Codex's `@BitbPresentIf("flag")` matches our `@BitbPresent` idea).
  Codex adds: `false` takes zero bits and reads as `null`, `true` requires non-null on write, and it can't be combined
  with `nullable`.
- The processor stays optional and validation-only. Runtime model creation stays authoritative, and the two need
  parity tests.

### Differences (alternatives to decide)

| Topic | This spec | Codex | Jakarta precedent Codex cites |
|---|---|---|---|
| Implicit lengths | `byte[]`/`String` get an implicit `@BitbLength(size = 31)` | No implicit framing. Require exactly one of `@BitbFixedLength(n)` (new: n elements/octets, no length bits), `@BitbCount`, `@BitbLength` | XML/JSON grammar delimits values; a bit stream must declare it |
| Nullability | `nullable` on each sizing annotation; per element on arrays; `@BitbLength(nullable)` for the container | Orthogonal `@BitbNullable` (the value/container) and `@BitbNullableElements`, independent of width/charset/length. Drop `@BitbBoolean` | JSON-B `@JsonbNillable`, JPA `@Basic(optional)` |
| Wrappers | Must carry their annotation | Same as the primitive: full width, non-null by default | JPA/JSON-B treat wrappers as basic types |
| Signed/unsigned | Split into `@BitbIntegralSigned`/`Unsigned` (proposed) | Keep one `@BitbIntegral(size, unsigned)`: a split adds a mutual-exclusion rule and duplicates the checks | — |
| String element bits | `@BitbString(size)`: the lower bits per encoded byte | No generic element size on arbitrary charsets (underspecified). Add a named encoding later if 7-bit text recurs | — |
| Charset errors | Replace, as the JDK/bit-io do; strictness is the caller's job | Report malformed/unmappable input by default (strict) | — |
| Enums | JPA style: `@BitbEnumerated(ORDINAL\|STRING)` + an `@BitbEnumeratedValue` field | JAXB style: `@BitbEnumValue(long)` on **each constant**, with width at the use site `@BitbEnum(size, unsigned = true)`. No built-in ordinal/name; a distinct code required per constant | JAXB `@XmlEnum`/`@XmlEnumValue` |
| Adapters | Only `@BitbCodec` | Add `BitbAdapter<J, W>` + `@BitbAdapt(X.class)`: convert to an already-bindable type, then the normal sizing applies (e.g. `Temperature` → `Integer` + `@BitbIntegral(size = 16)`). One step, not with `@BitbCodec` | JPA `AttributeConverter`/`@Convert`, JAXB `XmlAdapter`, JSON-B `JsonbAdapter` |
| Creator parameters | Matched by name (`-parameters`) | Add `@BitbParam("id")`, independent of `-parameters` | JSON-B `@JsonbCreator` + `@JsonbProperty` |
| Polymorphism | — | `@BitbVariants(tag = "kind", value = {@BitbVariant(code = 1, type = Ping.class), ...})`: an earlier integral tag, a closed table, exact class match on write, unknown tag fails | JSON-B 3.0 `@JsonbTypeInfo`/`@JsonbSubtype`, JPA `@DiscriminatorColumn` |
| Versioning | — | An explicit version field in a stable envelope, a distinct layout per version (via variants), skipping only with a trusted boundary | — |
| Collections | Arrays only | `List<T>` after generic type resolution (same rules as arrays). `Set`/`Map`/multidimensional via codecs. `Optional` deferred | JSON-B collections, JPA element collections |
| Type defaults | — | `@BitbDefaults(charset = ...)` at type scope later. No package scope (moving a class would change its encoding). No global byte order | JAXB package `@XmlSchema`, JSON-B `JsonbConfig` |
| Property access | Fields only | `@BitbAccess(PROPERTY)` only if beans become a real use case | JPA `@Access`, JAXB `@XmlAccessorType` |
| Processor scope | Sizing annotations | Validate the whole layout: order, back-references, conflicts, creator coverage, codec/adapter generics, enum tables. Later, maybe a generated layout descriptor | JPA metamodel generation |

### Other findings (medium)

- **Codec type checks erase generics.** `Member` keeps `Class<?>`, and the codec check reduces a `ParameterizedType`
  to its raw class, so a `BitCodec<List<String>>` passes for a `List<Integer>` property. Keep the declared `Type`, or
  reject parameterized property types for codecs.
- **Reader and writer access are coupled.** Both build the full model (constructor, setters, getters), so a writer
  can need construction access it never uses. Acquire handles per direction. Also, `publicLookup()` reaches only
  *unconditionally* exported packages, which is narrower than `Bitb`'s javadoc says.
- **Drift between code, processor and docs.** The processor doesn't trigger on a declaration with only `@BitbCodec`.
  `CLAUDE.md` still says strings are codec-only and arrays count-only. `BitbIntegralSigned`/`Unsigned` have no
  consumers yet.
- **Wire fixtures.** Exact-byte fixtures are the compatibility reference. Extend them to zero-length, unaligned,
  oversize, truncated and malformed payloads.

## Decisions

| Decision | Why | Rejected alternatives |
|---|---|---|
| `boolean` is exactly 1 bit, with no wider encodings | One bit is the only encoding with a single obvious meaning. "0x00 = false, else true" flags are policy, which belongs in `@BitbCodec`. | `@BitbBoolean(size = 8)` |
| `Boolean` binds through `@BitbBoolean(nullable)` | A wrapper expresses nullability (see Principles). | Rejecting `Boolean`. Treating it as `boolean` and failing on `null` (a trap). A Boolean-only 2-bit three-state code (`00`/`01`/`10`), which would be invented and wouldn't generalize. |
| `null` is bit-io's presence flag (1 bit, then the value) | It already exists in bit-io (`BitReaders/BitWriters.nullable`), so it's mirrored, not invented. | Our own null encodings |
| The same `nullable` on every wrapper-capable annotation | One rule for `Boolean`, the integral wrappers, `Float`/`Double`, and arrays/`String` (via `@BitbLength`). | Boolean-specific handling |
| `nullable` on primitives is ignored, and the processor warns when `true` | Lenient where it's harmless, but visible. | Rejecting it |
| A wrapper must carry its annotation | The wire size depends on its nullability and size. | Defaulting to full width and non-null |
| `@BitbLength` applies to every array; implicit 31 only on `byte[]`/`String` | `byte[]` and `String` are basic types (as in JPA). Other arrays stay explicit. 31 is bit-io's maximum `lengthSize` (= `Integer.MAX_VALUE`). | An implicit length on every array |
| `@BitbIntegral*` on `byte[]` gives each element's lower bits | It's exactly bit-io's `ByteArrayReader/Writer(lengthSize, unsigned, elementSize)`. | — |
| `String` = `byte[]` + charset, configured by `@BitbString(charset, size)` | It mirrors how bit-io builds `StringReader/Writer`. One annotation says how text maps to bytes, and integral annotations stay meaning numbers. | `@BitbCharset` plus `@BitbIntegral*` on a `String` |
| `Byte[]`, `char[]` and `Character[]` are omitted for now: not basic types, no implicit length | Jakarta Persistence 3.2 deprecated `Byte[]`/`Character[]` as basic types "in favor of primitive array types", and 4.0 (Jakarta EE 12, in development) removes them; Hibernate also deprecated its `Byte[]` mapping. `char[]` (still basic in JPA) isn't needed yet. They bind as ordinary arrays. | An implicit length, as on `byte[]` |
| Enums follow JPA: `@BitbEnumerated(ORDINAL\|STRING)` (default `ORDINAL`) and `@BitbEnumeratedValue` | Familiar to binding users. `@BitbEnumeratedValue` gives stable wire values. `ORDINAL` is an integral and `STRING` is a `String`, so the existing sizing annotations apply unchanged. | Built-in ordinal-only; leaving enums to `@BitbCodec` |
| `ORDINAL` without `@BitbIntegral*` takes 32 bits (the full width of `int`) | Consistent with "no annotation = full width", and with JPA mapping `ORDINAL` to an integer column. | Deriving the width from the number of constants (it silently changes the wire when a constant is added) |
| ASCII and compressed-Unicode strings are out of scope | Not needed. `@BitbCodec` covers them if ever required. | `@BitbAscii`, `@BitbUnicode` |
| `@BitbIntegral(size, unsigned)` splits into `@BitbIntegralSigned`/`Unsigned` (proposed) | There's no flag to forget or to be silently ignored, and each verifies `size` against the type. | Keeping the `unsigned` flag |

## Ideas (not planned)

- **Conditional properties, `@BitbPresent("flag")`**: present only when an earlier `boolean` is `true`, otherwise
  `null`. This is the common `if (flag) { field }` pattern of bit-level protocol syntax (e.g. MPEG). It would reuse
  the back-reference design of `@BitbCount`, and give `boolean` a structural role. It's the generalization of the
  inline presence flag, for protocols whose flag isn't adjacent to its field.
- **`@BitbBoolean` on numeric types**: issue #1.

## Open questions

(Items 9 to 14 come from the blind review.)

1. **`UUID`**: build it in as 128 bits (most significant `long` first)?
2. **`@BitbCount` on a wrapper**: allow a non-nullable `Integer` count?
3. **`nullable` defaults**: `@BitbBoolean.nullable` has no default, while the others default to `false`. Align them?
4. **Conflict messages** list every annotation and grow with each new one. Should they name only the offending
   annotation (e.g. `@BitbLength is not applicable to a @BitbCodec`)?
5. **Issue #1**: `@BitbBoolean` on numeric types: lossy round-trip, `-0.0`/`NaN`, and use as a count target.
6. **`null` from a `@BitbCodec` on a primitive**: a `BitCodec<Boolean>` on a `boolean` property that returns `null`
   fails at read time with an NPE/`ClassCastException`, not a clear error. Should `@BitbCodec` on a primitive be
   rejected, or should the read result be checked for non-null?
7. **All-in-one `@BitbString`**: should `@BitbString` also carry the length size and `nullable` (making it the single
   annotation for strings)? Currently the length stays in `@BitbLength`/`@BitbCount`, as for arrays.
8. **Integral annotation names**: `@BitbIntegralSigned`/`Unsigned`, or the shorter `@BitbSigned`/`@BitbUnsigned`? And
    drop `@BitbIntegral` outright (pre-0.1)?
9. **Act on the review's differences**: implicit lengths vs `@BitbFixedLength`, orthogonal `@BitbNullable` vs
   per-annotation `nullable`, wrappers needing an annotation, signed/unsigned split, `@BitbString.size`, strict
   charsets, JPA- vs JAXB-style enums. See [Differences](#differences-alternatives-to-decide).
10. **Is any snapshot wire format already in use?** If so, freeze its bytes with fixtures before changing defaults (e.g.
    removing implicit prefixes). If not, settle framing, nullability, range checks and checked allocation before
    growing the type catalog.
11. **Root values**: are scalar or generic roots needed (`Bitb.reader(String.class)`, `List<T>`), or do struct roots on
    `Class<T>` suffice?
12. **Overridden record accessors**: records are read through their accessors, so an overriding accessor can transform
    the written value and break round-trips. Allow it, document it, or read the backing field instead?
13. **Unknown payloads**: when variants/versioning arrive, skip or retain unknown payloads? Both need a trusted bit
    boundary, and retention needs an exact bit count (possibly ending mid-octet).
14. **Other length forms**: lengths in bits, lengths including a header, terminators, derived lengths. Codecs for now.
    A bit-length feature needs a bounded substream and a rule for leftover bits.
