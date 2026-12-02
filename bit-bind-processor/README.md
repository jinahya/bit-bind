# bit-bind-processor

An optional annotation processor for [bit-bind](../README.md) that reports invalid `@BitbIntegral` and
`@BitbFloating` declarations on fields and record components as compile errors, instead of waiting for
`Bitb.reader(...)`/`writer(...)` to reject them at runtime. It only validates; it generates no code.

## What it checks

The same rules as the runtime (see [Sizes](../bit-bind-api/README.md#sizes)):

- `@BitbIntegral` is on a `byte`, `short`, `int`, `long` or `char` property (or an array of one), and its `size` is in
  range (`1..width` signed, `1..width-1` unsigned, `1..16` for `char`).
- `@BitbFloating` is on a `float` or `double` property (or an array of one), and its `exponentSize` and
  `fractionSize` are in range.
- Neither is on a `@BitbTransient` or a `@BitbCodec` property.

It doesn't check `@BitbCodec` classes themselves; the runtime does, when the reader or writer is created.

```text
error: @BitbIntegral.size for int must be in 1..32, but was 2323
error: @BitbIntegral.size for byte must be in 1..7 (unsigned), but was 8
error: @BitbIntegral is not applicable to boolean
error: @BitbIntegral is not applicable to float
error: @BitbFloating.exponentSize must be in 2..8, but was 9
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
