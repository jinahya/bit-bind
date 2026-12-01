# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

`bit-bind` is a declarative binding between Java types (records and annotated classes) and bit streams, built on
[`bit-io`](../bit-io) (`io.github.jinahya:bit-io:6.0.0`). Early stage (`0.1.0-SNAPSHOT`). Parent POM is `io.github.jinahya:jinahya-parent`.

- Java 17 (`maven.compiler.release`), JPMS module `io.github.jinahya.bit.bind`, which `requires transitive
  io.github.jinahya.bit.io` and exports only `com.github.jinahya.bit.bind`.
- Compiled with `-parameters` (`@BitCreator` constructor parameters are matched to properties by name) and `-Xlint`.
- Tests: JUnit Jupiter (junit-bom 6.x).

## Commands

```sh
mvn test                                  # build and run all tests
mvn test -Dtest=BitBindRecordTest         # one test class
mvn test -Dtest='BitBindRecordTest#nested_roundTrips'   # one test method
```

## Architecture

Everything is in `src/main/java/com/github/jinahya/bit/bind/`.

- **`BitBind`**: the only public entry point. `reader(Class[, Lookup])` / `writer(Class[, Lookup])` both return a
  `Model`. Without a lookup, only public types in exported packages work (`MethodHandles.publicLookup()`); with one,
  access goes through `MethodHandles.privateLookupIn`.
- **Annotations** (public API):
  - `@Bits(value, unsigned)`: bit width for `byte`/`short`/`int`/`long`/`char`; applies per element on arrays. Without
    it a property uses its full width. Valid sizes follow bit-io: signed `1..width`, unsigned `1..width-1`; `char`
    `1..16` and always unsigned.
  - `@Count("name")`: required on every array; names an *earlier* integral property holding the element count.
  - `@BitStruct(order)`: required on ordinary classes, where `order` must list every non-static, non-transient
    declared field exactly once (superclass fields come first; a superclass with fields must be annotated too).
    Optional on records; if `order` is given it must equal the declaration order (a guard against reordering).
  - `@BitCreator`: exactly one constructor of an ordinary class; takes every property (including superclass ones) by
    name. Records use the canonical constructor.
- **`Model<T>`** (package-private): implements both `BitReader<T>` and `BitWriter<T>`. Built eagerly; all binding
  errors are `IllegalArgumentException` at `reader(...)`/`writer(...)` time, never at read/write time. Reads property
  values in wire order into an `Object[]`, then maps them onto the constructor via `arguments` and invokes a spreader
  `MethodHandle`. Writes by calling getter handles first, then writing each property. Cycles between nested types
  are rejected (`models` set).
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
