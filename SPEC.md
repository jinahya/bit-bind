# bit-bind specification (sketch)

The working spec for bit-bind's bindings: which Java types bind, which annotations apply, and the exact wire format of
each. It is a sketch and changes freely; `CLAUDE.md` describes the code as it is.

Status: **done** (implemented and tested), **wip** (partly implemented, untested), **proposed** (agreed direction, no
code), **open** (undecided).

## Principles

- **Basic types, the JAXB/JSON-B/JPA way.** A fixed list of types binds without configuration. Anything else needs
  `@BitbCodec`.
- **bit-io's wire format, exactly.** A basic type is built in only when bit-io has an encoding for it, or when the
  composition is unambiguous. Types without a natural bit format stay with `@BitbCodec`.
- **Explicit where the wire format depends on a choice.** Sizes have no defaults. A wrapper type must carry its
  annotation, since its nullability changes the wire size.
- **Lenient on primitives.** `nullable` on a primitive is ignored at runtime. The processor warns when it is `true`.
- **Fail fast.** Every binding error is an `IllegalArgumentException` at `reader(...)`/`writer(...)` time, prefixed
  with `Type.property`. Writing `null` to a non-nullable property throws `NullPointerException("name is null")`, or
  `"name[i] is null"` for an element.

## Basic types

| Type | Annotation | Default wire format | Status |
|---|---|---|---|
| `boolean` | `@BitbBoolean` (ignored) | 1 bit | done |
| `byte` `short` `int` `long` `char` | `@BitbIntegral` (optional) | full width | done |
| `float` `double` | `@BitbFloating` (optional) | full width | done |
| `Boolean` | `@BitbBoolean` (**required**) | 1 bit; +1 presence bit if nullable | done |
| `Byte` `Short` `Integer` `Long` `Character` | `@BitbIntegral` (**required**) | `size` bits; +1 presence bit if nullable | done |
| `Float` `Double` | `@BitbFloating` (**required**) | `1+e+f` bits; +1 presence bit if nullable | done |
| nested record / `@BitbStruct` class | — | its properties, in order | done |
| arrays of the above | `@BitbCount` or `@BitbLength` | see [Arrays](#arrays) | done / wip |
| `byte[]` | implicit `@BitbLength(size = 31)` | bit-io `ByteArrayReader/Writer` | wip |
| `String` | implicit `@BitbLength(size = 31)` | bit-io `StringReader/Writer(UTF-8)` | wip |
| `UUID` | — | 2 × `long`, 128 bits | proposed |
| enums | ? | ordinal or name | open |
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
  `@BitbIntegral(size = 7, unsigned = true) byte[]` for ASCII.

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
| `String` | bit-io `StringReader/Writer(size, UTF_8)`; the length counts **encoded bytes** |
| any other array | `size`-bit length, then each element (the same layout as `ByteArrayWriter`) |

- **Implicit `size = 31`** on the basic types `byte[]` and `String` (up to `Integer.MAX_VALUE`). Any other array needs
  `@BitbCount` or `@BitbLength`.
- A length that doesn't fit in `size` bits is rejected at write time.
- Rejected on non-array, non-`String` types, with `@BitbCount`, with `@BitbCodec`, and with `@BitbTransient`.

```java
record Packet(byte[] payload,                                      // 31-bit length + 8 bits each
              @BitbLength(size = 8) String name,                   // 8-bit length + UTF-8 bytes
              @BitbLength(size = 4) @BitbIntegral(size = 7, unsigned = true) byte[] ascii,
              @BitbLength(size = 4) int[] values,                  // 4-bit length + 32 bits each
              @BitbLength(size = 16, nullable = true) byte[] extra,
              byte n, @BitbCount("n") long[] counted) {
}
```

### `@BitbCodec(X.class)`, `@BitbStruct(order)`, `@BitbCreator`, `@BitbTransient` — done

As described in `CLAUDE.md`. `@BitbCodec` and `@BitbTransient` each exclude every sizing annotation (`@BitbIntegral`,
`@BitbFloating`, `@BitbBoolean`, `@BitbLength`, `@BitbCount`).

## Arrays

| Form | Wire format | Status |
|---|---|---|
| `@BitbCount("n") T[]` | the elements only; the count comes from `n` | done |
| `@BitbLength(size = s) T[]` | an `s`-bit length, then the elements | wip |
| `byte[]` (no annotation) | a 31-bit length, then 8 bits each | wip |

Element annotations (`@BitbIntegral`/`@BitbFloating`/`@BitbBoolean`) apply to each element. Only one-dimensional
arrays are supported.

## Annotation processor

`BitbProcessor` mirrors the runtime rules for the sizing annotations. It reports each error at the offending annotation
element, and warns about `nullable = true` on primitives. It stays a single `Processor`; split its internals into
per-annotation checks once more rule families arrive (`@BitbCount` targets, `@BitbStruct.order`, `@BitbCodec` type
arguments).

## Open questions

1. **`String` encodings**: UTF-8 is the default. How do we expose bit-io's other variants: `@BitbString(charset)`,
   `@BitbAscii` (7 bits per character, `StringReader.ofAscii`), `@BitbUnicode` (`ofCompressedUnicode`)? Or a single
   annotation with a mode?
2. **Enums**: built in? If so, ordinal (with `@BitbIntegral` for the size) or name (as a `String`), like JPA's
   `@Enumerated(ORDINAL|STRING)`?
3. **`UUID`**: build it in as 128 bits (most significant `long` first)?
4. **`Byte[]` / `Character[]`**: JPA treats them as basic types alongside `byte[]` / `char[]`. Should they get an
   implicit length? Should `char[]`?
5. **`@BitbCount` on a wrapper**: allow a non-nullable `Integer` count?
6. **`nullable` defaults**: `@BitbBoolean.nullable` has no default, while the others default to `false`. Align them?
7. **Conflict messages** list every annotation and grow with each new one. Should they name only the offending
   annotation (e.g. `@BitbLength is not applicable to a @BitbCodec`)?
8. **Issue #1**: `@BitbBoolean` on numeric types: lossy round-trip, `-0.0`/`NaN`, and use as a count target.
