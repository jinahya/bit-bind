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
record Header(@BitbIntegral(size = 4, unsigned = true) int version,
              @BitbIntegral(size = 4, unsigned = true) int ihl,
              @BitbIntegral(size = 3, unsigned = true) byte flags,
              @BitbIntegral(size = 5) int offset,                       // signed
              boolean last,
              @BitbIntegral(size = 7, unsigned = true) int length,
              @BitbCount("length") byte[] payload) {
}

final BitWriter<Header> writer = Bitb.writer(Header.class, MethodHandles.lookup());
final BitReader<Header> reader = Bitb.reader(Header.class, MethodHandles.lookup());

final BitOutput output = BitOutputs.from(stream);
writer.write(output, header);
output.align(1); // aligning and closing are the caller's responsibility

final Header read = reader.read(BitInputs.from(bytes));
```

Readers and writers are immutable and thread-safe; create them once and reuse them. Without a `Lookup`, only public
types in exported packages can be bound. All binding errors are reported as `IllegalArgumentException` when the reader
or writer is created, never while reading or writing.

## Annotations

| Annotation                                  | Target                       | Meaning |
|---------------------------------------------|------------------------------|---------|
| `@BitbIntegral(size, unsigned)`             | integral or `char` property  | Wire size (per element on arrays). See [Sizes](#sizes) below. |
| `@BitbFloating(exponentSize, fractionSize)` | `float` or `double` property | Wire size (per element on arrays). See [Sizes](#sizes) below. |
| `@BitbCodec(X.class)`                       | property                     | Reads and writes the whole value with an instance of `X`. See [`@BitbCodec`](#bitbcodec) below. |
| `@BitbCount("name")`                        | array property               | Required. Names an earlier integral property that holds the element count. |
| `@BitbStruct(order)`                        | class or record              | Required on classes, where `order` lists every non-static, non-`transient`, non-`@BitbTransient` declared field exactly once. Optional on records; if given, it must match the declaration order of the bound components. |
| `@BitbCreator`                              | constructor                  | At most one per class; takes every property by name. Without it, the no-arg constructor is used and fields are set directly. |
| `@BitbTransient`                            | field or record component    | Excludes the property from binding. See [`@BitbTransient`](#bitbtransient) below. |

## Sizes

`@BitbIntegral` and `@BitbFloating` set how many bits a numeric property takes. Their sizes have no defaults,
and each is an error on a type it doesn't apply to.

| Type                           | Annotation                                  | Valid sizes                              | Bits on the wire                  |
|--------------------------------|---------------------------------------------|------------------------------------------|-----------------------------------|
| `byte`, `short`, `int`, `long` | `@BitbIntegral(size, unsigned)`             | signed `1..width`, unsigned `1..width-1` | `size`                            |
| `char`                         | `@BitbIntegral(size)`                       | `1..16`, always unsigned                 | `size`                            |
| `float`                        | `@BitbFloating(exponentSize, fractionSize)` | exponent `2..8`, fraction `2..23`        | `1 + exponentSize + fractionSize` |
| `double`                       | `@BitbFloating(exponentSize, fractionSize)` | exponent `2..11`, fraction `2..52`       | `1 + exponentSize + fractionSize` |

Without them, a property takes the full width of its type, e.g. 32 bits for `int` and `float`. `boolean` is always
1 bit and takes neither.

```java
record Sample(@BitbIntegral(size = 12, unsigned = true) int id,
              @BitbFloating(exponentSize = 5, fractionSize = 10) float temperature,  // IEEE-like half precision; 16 bits
              @BitbFloating(exponentSize = 8, fractionSize = 7) double gain) {      // bfloat16-like; 16 bits
}
```

## `@BitbCodec`

For a property the built-in binding doesn't cover, name a class implementing bit-io's `BitCodec<T>`. The property
may be of any type, such as `String` or an enum.

```java
public final class Ascii8 implements BitCodec<String> {

    @Override
    public String read(final BitInput input) throws IOException {
        final byte[] bytes = new byte[input.readUnsignedInt(8)];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = input.readUnsignedByte(7);
        }
        return new String(bytes, StandardCharsets.US_ASCII);
    }

    @Override
    public void write(final BitOutput output, final String value) throws IOException {
        final byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
        output.writeUnsignedInt(8, bytes.length);
        for (final byte b : bytes) {
            output.writeUnsignedByte(7, b);
        }
    }
}

record Named(@BitbIntegral(size = 4, unsigned = true) int id, @BitbCodec(Ascii8.class) String name) {
}
```

- `T` must be exactly the property's type, declared directly or via a generic superclass. A primitive property uses
  its wrapper, e.g. `BitCodec<Integer>` for `int`.
- It must be a concrete, non-inner class with a no-arg constructor, which may be private if you pass a `Lookup`.
- One instance is created per property and shared, so it must be thread-safe (e.g. stateless). It gets values as
  they are, including `null`.
- On an array property it reads and writes the whole array, so `@BitbCount` doesn't apply. Neither do
  `@BitbIntegral` and `@BitbFloating`.

## `@BitbTransient`

An excluded property is neither read nor written, so it may be of any type, including unsupported ones like `String`.

- In a class, it behaves like a `transient` field. It isn't listed in `order`, a `@BitbCreator` constructor doesn't
  take it, and after reading it keeps whatever value the no-arg constructor gave it.
- In a record, the canonical constructor receives the type's default (`0`, `false` or `null`). A compact constructor
  can replace it:

```java
record Reading(@BitbIntegral(size = 12, unsigned = true) int raw, @BitbTransient double celsius) {

    Reading {
        celsius = raw / 16.0;
    }
}
```

It can't be combined with `@BitbIntegral`, `@BitbFloating`, `@BitbCodec` or `@BitbCount`, and a `@BitbCount` can't name it.

## Supported property types

- `boolean`, `byte`, `short`, `int`, `long`, `char`, `float`, `double`
- nested records and `@BitbStruct` classes
- one-dimensional arrays of the above

Anything else (`String`, enums, boxed types, collections, ...) is rejected unless it has a
[`@BitbCodec`](#bitbcodec).
