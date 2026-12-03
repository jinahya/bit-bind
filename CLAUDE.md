# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

`bit-bind` is a declarative binding between Java types (records and annotated classes) and bit streams, built on
[`bit-io`](../bit-io) (`io.github.jinahya:bit-io:6.0.1`). Early stage (`0.1.0-SNAPSHOT`).

Maven multi-module build. The root `pom.xml` (`io.github.jinahya:bit-bind`, packaging `pom`) is both the parent and the
aggregator; it inherits from `io.github.jinahya:jinahya-parent` and holds shared configuration only (no dependencies):

| Module               | Purpose                                                                           |
|----------------------|-----------------------------------------------------------------------------------|
| `bit-bind-api`       | The runtime binding (annotations, `Bitb`, `Model`, `ValueCodec`). Depends on `bit-io`. |
| `bit-bind-processor` | Optional annotation processor (`BitbProcessor`) validating `@BitbIntegral`/`@BitbFloating` at compile time. Depends on `bit-bind-api`. |

- Java 17 (`maven.compiler.release`). `bit-bind-api` is the JPMS module `io.github.jinahya.bit.bind`, which
  `requires transitive io.github.jinahya.bit.io` and exports only `com.github.jinahya.bit.bind`. `bit-bind-processor`
  has no `module-info.java` (classpath only).
- Shared in the root POM: `-parameters` (`@BitbCreator` constructor parameters are matched to properties by name) and
  `-Xlint` compiler args, surefire version, and the junit-bom 6.x import. Modules declare their own dependencies.
- Project, SCM and issue URLs are pinned to `https://github.com/jinahya/bit-bind` with the `child.*.inherit.append.path`
  attributes set to `false`, so modules don't append their artifactId; keep it that way when adding modules.
- Tests: JUnit Jupiter.

## Commands

```sh
mvn test                                                              # build and run all tests in all modules
mvn -pl bit-bind-api test -Dtest=BitbRecordTest                       # one test class
mvn -pl bit-bind-api test -Dtest='BitbRecordTest#nested_roundTrips'   # one test method
mvn -pl bit-bind-processor -am test -Dtest=BitbProcessorTest -Dsurefire.failIfNoSpecifiedTests=false
```

`bit-bind-processor` depends on `bit-bind-api`, so use `-am` (or `mvn install` the API first) when building it alone.

## Architecture

Runtime binding is in `bit-bind-api/src/main/java/com/github/jinahya/bit/bind/`.

### `bit-bind-processor`

`BitbProcessor` (`com.github.jinahya.bit.bind.processor`, registered via
`META-INF/services/javax.annotation.processing.Processor`) reports invalid `@BitbIntegral`/`@BitbFloating`/`@BitbBoolean` on fields
and record components as compile errors, with the same rules as the runtime (`ValueCodec`), and points each error at
the offending annotation element. It deduplicates the record component and its
backing field, which javac both expose. It only validates; it never generates code. Keep its rules in sync with the
runtime checks in `bit-bind-api`. The module compiles with `maven.compiler.proc=none` so it doesn't run itself.
`BitbProcessorTest` compiles sources in-process with `ToolProvider.getSystemJavaCompiler()` and asserts diagnostics.

### `bit-bind-api`

- **`Bitb`**: the only public entry point. `reader(Class[, Lookup])` / `writer(Class[, Lookup])` return a
  `BitReader<T>` / `BitWriter<T>`, both backed by a `Model`. Without a lookup, only public types in exported packages
  work (`MethodHandles.publicLookup()`); with one, access goes through `MethodHandles.privateLookupIn`.
- **Annotations** (public API):
  - Naming follows JSON-B (`Jsonb`, `JsonbTransient`, ...): the entry point is `Bitb` and every annotation is
    `@Bitb*`.
  - `@BitbIntegral(size, unsigned, nullable)` and `@BitbFloating(exponentSize, fractionSize, nullable)`: wire size
    of a numeric property; apply per element on arrays. Without them a primitive or wrapper uses its full width, and
    a wrapper is non-null (`null` is rejected at write time). Sizes have no defaults, so the compiler requires them. `nullable` (default `false`) works the same way as in `@BitbBoolean`: it adds a bit-io
    presence flag on wrappers, is ignored on primitives, and makes the processor warn when `true` there. Each is rejected on a type it doesn't apply to (including `boolean` and nested
    types), never ignored. There is deliberately no `value()`. Ranges follow bit-io:
    - `@BitbIntegral` on `byte`/`short`/`int`/`long`: signed `1..width`, unsigned `1..width-1`. On `char`: `1..16`,
      always unsigned (`unsigned` is ignored).
    - `@BitbFloating` on `float`/`double`: mapped to bit-io's `readFloat`/`readDouble(exponentSize,
      fractionSize)` taking `1 + exponentSize + fractionSize` bits. Ranges are float `2..8`/`2..23` and double
      `2..11`/`2..52`.
  - `@BitbBoolean(nullable = false)`: optional on `Boolean` (and `Boolean[]`, per element); an unannotated `Boolean`
    is the same as `nullable = false`. `nullable = false` is 1 bit, and `null` is rejected at write time (`name is null` / `name[i] is null`). `nullable = true` uses
    bit-io's `BitReaders.nullable`/`BitWriters.nullable`: a 1-bit presence flag, then 1 bit only when present. On
    primitive `boolean` it is allowed but ignored (always 1 bit). The processor warns when `nullable = true` there.
    Rejected on any other type, and with `@BitbCodec`/`@BitbTransient`. Numeric types are tracked in issue #1.
  - `@BitbCodec(X.class)` (`Class<? extends BitCodec<?>>`): reads/writes the whole property with an instance of `X`,
    a bit-io `BitCodec<T>` (no bit-bind codec interface, by design) whose `T`, resolved through generic supertypes by
    `ValueCodec.typeArgument`, must be exactly the (boxed) property type. The compiler rejects generic and raw
    classes. It must be concrete and non-inner with a no-arg constructor, accessed via the given lookup. One instance is created per property at `reader(...)`/`writer(...)` time and shared, so it
    must be thread-safe. The property may be of any type (e.g. `String`, enums) and gets `null` passed through. On an
    array it covers the whole array, so `@BitbCount` is rejected, as are `@BitbIntegral`/`@BitbFloating`. A coded
    integral property may be a `@BitbCount` target.
  - `@BitbCount("name")`: required on every (non-`@BitbCodec`) array; names an *earlier* integral property holding the element count.
  - `@BitbStruct(order)`: required on ordinary classes, where `order` must list every non-static, non-`transient`,
    non-`@BitbTransient` declared field exactly once (superclass fields come first; a superclass with fields must be annotated too).
    Optional on records; if `order` is given it must equal the declaration order of the bound (non-`@BitbTransient`)
    components (a guard against reordering).
  - `@BitbCreator`: at most one constructor of an ordinary class; takes every property (including superclass ones) by
    name. Without it, the class's no-arg constructor (any access) is used and each field is set directly, so bound
    fields must be non-`final`. Records use the canonical constructor.
  - `@BitbTransient`: excludes a field or record component from binding; it may be of any (even unsupported) type.
    For classes it behaves like `transient` (not in `order`, not taken by a `@BitbCreator`, left as the no-arg
    constructor set it). For records the canonical constructor gets the type's default (`0`/`false`/`null`), which a
    compact constructor may replace (`arguments` holds `-1` and `defaults` the value). Rejected with `@BitbIntegral`/
    `@BitbFloating`/`@BitbCodec`/`@BitbCount`, on a static field, and as a `@BitbCount` target. The processor also rejects
    `@BitbIntegral`/`@BitbFloating` on it, and with `@BitbCodec`.
  - A field (even `transient` or `@BitbTransient`) shadowing a bound superclass field is rejected; names are bare in `@BitbCount`/creators.
  - Field access only; getters/setters are never used (they'd add discovery ambiguity and could transform wire
    values). Design comparison against Jackson/JAXB/JSON-B: all allow no-arg construction, ordering in JSON-B
    defaults to lexicographical, so an explicit, exhaustive `order` is the only safe choice for classes.
- **`Model<T>`** (package-private): implements bit-io's `BitCodec<T>`. Built eagerly; all binding
  errors are `IllegalArgumentException` at `reader(...)`/`writer(...)` time, never at read/write time. Reads property
  values in wire order into an `Object[]`, then maps them onto the constructor via `arguments` and invokes a spreader
  `MethodHandle`. `Property.nullable` says whether the codec takes `null` (per element for arrays; an array itself is
  never `null`). Without a creator, reads all values first, then invokes the no-arg constructor and sets fields via
  setter handles. Writes by calling getter handles first, then writing each property. Cycles between nested types are
  rejected (`models` set).
- **`ValueCodec`** (package-private, static factories only): returns a bit-io `BitCodec<Object>` (bit-io's own
  interfaces; don't redeclare equivalents) per scalar type, mapping each type to the matching `BitInput`/`BitOutput`
  method via `BitCodec.of`. Nested records and `@BitbStruct` classes become `BitCodec.of(model::read,
  model::writeObject)`; `ValueCodec.coded` returns the `@BitbCodec` instance itself.

Supported property types: the 8 primitives, their wrappers (bare = the primitive's layout, non-null; or with
`@BitbBoolean`/`@BitbIntegral`/`@BitbFloating`),
nested records / `@BitbStruct` classes, and one-dimensional arrays of those. Anything else (e.g. `String`, enums,
collections) is rejected as unsupported, unless it carries `@BitbCodec`. A `@BitbCount` target must be a primitive
integral (or a coded one).

## Design principles

- **Caller's responsibility, not ours.** Readers and writers never `align` or close streams. Validation and policy
  that the caller can do themselves (e.g. strict charset decoding, as decided for bit-io's `StringReader`/`StringWriter`)
  stay downstream; don't add flags for them.
- Models are immutable and thread-safe: create once and reuse.
- Fail fast and descriptively: messages are prefixed with `Type.property` (`where`).
- Wire format must be deterministic and match bit-io exactly. Tests assert exact bytes (e.g. `header_writesExpectedBits`).

## Conventions

- Every source file carries the Apache-2.0 license header (`#%L ... #L%` block, `Copyright (C) 2026 Jinahya, Inc.`).
- Code style follows bit-io: `final` parameters and locals, `Objects.requireNonNull(x, "x is null")`, section-divider
  comments (`// ----...`), fields declared at the bottom of the class, full javadoc on public API with
  `@author Jin Kwon &lt;onacit_at_gmail.com&gt;`. Lines wrap at 120 columns.
- Test method names: `subject_behavior` (e.g. `write_rejectsLengthMismatch`, `invalidBindings_areRejectedEagerly`).
