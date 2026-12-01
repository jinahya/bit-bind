# bit-bind-api

Binding annotations and the runtime readers and writers of [bit-bind](../README.md).

## Dependency

```xml
<dependency>
  <groupId>io.github.jinahya</groupId>
  <artifactId>bit-bind-api</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

The JPMS module is `io.github.jinahya.bit.bind`; it `requires transitive io.github.jinahya.bit.io`.

## Usage

```java
record Header(@Bits(size = 4, unsigned = true) int version,
              @Bits(size = 4, unsigned = true) int ihl,
              @Bits(size = 3, unsigned = true) byte flags,
              @Bits(size = 5) int offset,                       // signed
              boolean last,
              @Bits(size = 7, unsigned = true) int length,
              @Count("length") byte[] payload) {
}

final BitWriter<Header> writer = BitBind.writer(Header.class, MethodHandles.lookup());
final BitReader<Header> reader = BitBind.reader(Header.class, MethodHandles.lookup());

final BitOutput output = BitOutputs.from(stream);
writer.write(output, header);
output.align(1); // aligning and closing are the caller's responsibility

final Header read = reader.read(BitInputs.from(bytes));
```

Readers and writers are immutable and thread-safe; create them once and reuse them. Without a `Lookup`, only public
types in exported packages can be bound. All binding errors are reported as `IllegalArgumentException` when the reader
or writer is created, never while reading or writing.

## Annotations

| Annotation               | Target           | Meaning                                                                                       |
|--------------------------|------------------|-----------------------------------------------------------------------------------------------|
| `@Bits`                  | property         | Wire size of a numeric property (per element on arrays). See [`@Bits`](#bits) below.          |
| `@Count("name")`         | array property   | Required. Names an earlier integral property that holds the element count.                   |
| `@BitStruct(order)`      | class or record  | Required on classes, where `order` lists every non-static, non-`transient`, non-`@BitTransient` declared field exactly once. Optional on records; if given, it must match the declaration order of the bound components. |
| `@BitCreator`            | constructor      | At most one per class; takes every property by name. Without it, the no-arg constructor is used and fields are set directly. |
| `@BitTransient`          | field or record component | Excludes the property from binding. See [`@BitTransient`](#bittransient) below.     |

## `@Bits`

Elements apply by the property's type. Giving an element to a type it doesn't apply to is an error.

| Type                           | Elements                                   | Valid sizes                                    | Bits on the wire              |
|--------------------------------|--------------------------------------------|------------------------------------------------|-------------------------------|
| `byte`, `short`, `int`, `long` | `size` (required), `unsigned`              | signed `1..width`, unsigned `1..width-1`       | `size`                        |
| `char`                         | `size` (required)                          | `1..16`, always unsigned                       | `size`                        |
| `float`                        | `exponentSize`, `fractionSize` (both required) | exponent `2..8`, fraction `2..23`          | `1 + exponentSize + fractionSize` |
| `double`                       | `exponentSize`, `fractionSize` (both required) | exponent `2..11`, fraction `2..52`         | `1 + exponentSize + fractionSize` |

Without `@Bits`, a property takes the full width of its type, e.g. 32 bits for `int` and `float`. `boolean` is always
1 bit and takes no `@Bits`.

```java
record Sample(@Bits(size = 12, unsigned = true) int id,
              @Bits(exponentSize = 5, fractionSize = 10) float temperature,  // IEEE-like half precision; 16 bits
              @Bits(exponentSize = 8, fractionSize = 7) double gain) {      // bfloat16-like; 16 bits
}
```

## `@BitTransient`

An excluded property is neither read nor written, so it may be of any type, including unsupported ones like `String`.

- In a class, it behaves like a `transient` field. It isn't listed in `order`, a `@BitCreator` constructor doesn't
  take it, and after reading it keeps whatever value the no-arg constructor gave it.
- In a record, the canonical constructor receives the type's default (`0`, `false` or `null`). A compact constructor
  can replace it:

```java
record Reading(@Bits(size = 12, unsigned = true) int raw, @BitTransient double celsius) {

    Reading {
        celsius = raw / 16.0;
    }
}
```

It can't be combined with `@Bits` or `@Count`, and a `@Count` can't name it.

## Supported property types

- `boolean`, `byte`, `short`, `int`, `long`, `char`, `float`, `double`
- nested records and `@BitStruct` classes
- one-dimensional arrays of the above

Anything else (`String`, enums, boxed types, collections, ...) is rejected.
