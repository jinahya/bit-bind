# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

`bit-bind` is a declarative binding between Java types (records and annotated classes) and bit streams, built on
[`bit-io`](../bit-io) (`io.github.jinahya:bit-io:6.0.0`). Early stage (`0.1.0-SNAPSHOT`).

Maven multi-module build. The root `pom.xml` (`io.github.jinahya:bit-bind`, packaging `pom`) is both the parent and the
aggregator; it inherits from `io.github.jinahya:jinahya-parent` and holds shared configuration only (no dependencies):

| Module               | Purpose                                                                           |
|----------------------|-----------------------------------------------------------------------------------|
| `bit-bind-api`       | The runtime binding (annotations, `BitBind`, `Model`, `ValueCodec`). Depends on `bit-io`. |
| `bit-bind-processor` | Optional annotation processor (`BitsProcessor`) validating `@Bits` at compile time. Depends on `bit-bind-api`. |

- Java 17 (`maven.compiler.release`). `bit-bind-api` is the JPMS module `io.github.jinahya.bit.bind`, which
  `requires transitive io.github.jinahya.bit.io` and exports only `com.github.jinahya.bit.bind`. `bit-bind-processor`
  has no `module-info.java` (classpath only).
- Shared in the root POM: `-parameters` (`@BitCreator` constructor parameters are matched to properties by name) and
  `-Xlint` compiler args, surefire version, and the junit-bom 6.x import. Modules declare their own dependencies.
- Project, SCM and issue URLs are pinned to `https://github.com/jinahya/bit-bind` with the `child.*.inherit.append.path`
  attributes set to `false`, so modules don't append their artifactId; keep it that way when adding modules.
- Tests: JUnit Jupiter.

## Commands

```sh
mvn test                                                              # build and run all tests in all modules
mvn -pl bit-bind-api test -Dtest=BitBindRecordTest                     # one test class
mvn -pl bit-bind-api test -Dtest='BitBindRecordTest#nested_roundTrips' # one test method
mvn -pl bit-bind-processor -am test -Dtest=BitsProcessorTest -Dsurefire.failIfNoSpecifiedTests=false
```

`bit-bind-processor` depends on `bit-bind-api`, so use `-am` (or `mvn install` the API first) when building it alone.

## Architecture

Runtime binding is in `bit-bind-api/src/main/java/com/github/jinahya/bit/bind/`.

### `bit-bind-processor`

`BitsProcessor` (`com.github.jinahya.bit.bind.processor`, registered via
`META-INF/services/javax.annotation.processing.Processor`) reports invalid `@Bits` on fields and record components
as compile errors, with the same rules as the runtime (`ValueCodec`), and points each error at the
offending annotation element. It deduplicates the record component and its
backing field, which javac both expose. It only validates; it never generates code. Keep its rules in sync with the
runtime checks in `bit-bind-api`. The module compiles with `maven.compiler.proc=none` so it doesn't run itself.
`BitsProcessorTest` compiles sources in-process with `ToolProvider.getSystemJavaCompiler()` and asserts diagnostics.

### `bit-bind-api`

- **`BitBind`**: the only public entry point. `reader(Class[, Lookup])` / `writer(Class[, Lookup])` return a
  `BitReader<T>` / `BitWriter<T>`, both backed by a `Model`. Without a lookup, only public types in exported packages
  work (`MethodHandles.publicLookup()`); with one, access goes through `MethodHandles.privateLookupIn`.
- **Annotations** (public API):
  - `@Bits(size, unsigned, exponentSize, fractionSize)`: wire size of a numeric property; applies per element on
    arrays. Without it a property uses its full width. Elements apply by type, and an element given for a type it
    doesn't apply to is rejected, never ignored. All elements default to `0`/`false`, meaning "not given" (valid
    sizes never include `0`). There is deliberately no `value()`, so it's always `@Bits(size = 7)`, never `@Bits(7)`.
    Ranges follow bit-io:
    - `byte`/`short`/`int`/`long`: `size` (required) and `unsigned`; signed `1..width`, unsigned `1..width-1`.
    - `char`: `size` (required) `1..16`, always unsigned (`unsigned` is ignored).
    - `float`/`double`: `exponentSize` and `fractionSize` (both required), mapped to bit-io's
      `readFloat`/`readDouble(exponentSize, fractionSize)` taking `1 + exponentSize + fractionSize` bits. Ranges are
      float `2..8`/`2..23` and double `2..11`/`2..52`. `size` and `unsigned` are rejected.
    - `boolean` and nested types: `@Bits` is rejected.
  - `@Count("name")`: required on every array; names an *earlier* integral property holding the element count.
  - `@BitStruct(order)`: required on ordinary classes, where `order` must list every non-static, non-`transient`,
    non-`@BitTransient` declared field exactly once (superclass fields come first; a superclass with fields must be annotated too).
    Optional on records; if `order` is given it must equal the declaration order of the bound (non-`@BitTransient`)
    components (a guard against reordering).
  - `@BitCreator`: at most one constructor of an ordinary class; takes every property (including superclass ones) by
    name. Without it, the class's no-arg constructor (any access) is used and each field is set directly, so bound
    fields must be non-`final`. Records use the canonical constructor.
  - `@BitTransient`: excludes a field or record component from binding; it may be of any (even unsupported) type.
    For classes it behaves like `transient` (not in `order`, not taken by a `@BitCreator`, left as the no-arg
    constructor set it). For records the canonical constructor gets the type's default (`0`/`false`/`null`), which a
    compact constructor may replace (`arguments` holds `-1` and `defaults` the value). Rejected with `@Bits`/`@Count`,
    on a static field, and as a `@Count` target. The processor also rejects `@Bits` on it.
  - A field (even `transient` or `@BitTransient`) shadowing a bound superclass field is rejected; names are bare in `@Count`/creators.
  - Field access only; getters/setters are never used (they'd add discovery ambiguity and could transform wire
    values). Design comparison against Jackson/JAXB/JSON-B: all allow no-arg construction, ordering in JSON-B
    defaults to lexicographical, so an explicit, exhaustive `order` is the only safe choice for classes.
- **`Model<T>`** (package-private): implements both `BitReader<T>` and `BitWriter<T>`. Built eagerly; all binding
  errors are `IllegalArgumentException` at `reader(...)`/`writer(...)` time, never at read/write time. Reads property
  values in wire order into an `Object[]`, then maps them onto the constructor via `arguments` and invokes a spreader
  `MethodHandle`. Without a creator, reads all values first, then invokes the no-arg constructor and sets fields via
  setter handles. Writes by calling getter handles first, then writing each property. Cycles between nested types are
  rejected (`models` set).
- **`ValueCodec`** (package-private record): a `BitReader<Object>`/`BitWriter<Object>` pair (bit-io's own interfaces;
  don't redeclare equivalents) per scalar type; maps each type to the matching `BitInput`/`BitOutput` method. Nested
  records and `@BitStruct` classes become a nested `Model`, whose `read`/`writeObject` serve as the pair.

Supported property types: the 8 primitives, nested records / `@BitStruct` classes, and one-dimensional arrays of
those. Anything else (e.g. `String`, enums, boxed types, collections) is rejected as unsupported.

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
