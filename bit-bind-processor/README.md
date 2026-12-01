# bit-bind-processor

An optional annotation processor for [bit-bind](../README.md) that reports invalid `@Bits` declarations on fields and
record components as compile errors, instead of waiting for `BitBind.reader(...)`/`writer(...)` to reject them at
runtime. It only validates; it generates no code.

## What it checks

The same rules as the runtime (see [`@Bits`](../bit-bind-api/README.md#bits)):

- `@Bits` is on a `byte`, `short`, `int`, `long`, `char`, `float` or `double` property (or an array of one).
- Integral and `char`: `size` is given and in range (`1..width` signed, `1..width-1` unsigned, `1..16` for `char`), and
  `exponentSize`/`fractionSize` are not given.
- `float` and `double`: `exponentSize` and `fractionSize` are given and in range, and `size`/`unsigned` are not given.
- `@Bits` isn't on a `@BitTransient` property.

```text
error: @Bits size for int must be in 1..32, but was 2323
error: @Bits size for byte must be in 1..7 (unsigned), but was 8
error: @Bits is not applicable to boolean
error: @Bits.size and @Bits.unsigned are not applicable to float and double
error: @Bits.exponentSize must be in 2..8, but was 9
```

## Setup

Keep [`bit-bind-api`](../bit-bind-api/README.md) as a regular dependency and add the processor, with the same version,
to the Maven Compiler Plugin's processor path.

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <annotationProcessorPaths>
      <path>
        <groupId>io.github.jinahya</groupId>
        <artifactId>bit-bind-processor</artifactId>
        <version>0.1.0-SNAPSHOT</version>
      </path>
    </annotationProcessorPaths>
  </configuration>
</plugin>
```

For local development, run `mvn install` from the repository root to make the snapshot available to consumer builds.
