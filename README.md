# bit-bind

Declarative binding of Java records and classes to bit streams, built on
[`bit-io`](https://github.com/jinahya/bit-io).

```java
record Header(@Bits(size = 4, unsigned = true) int version,
              @Bits(size = 3, unsigned = true) byte flags,
              boolean last,
              @Bits(size = 7, unsigned = true) int length,
              @Count("length") byte[] payload) {
}

BitBind.writer(Header.class).write(output, header);
Header read = BitBind.reader(Header.class).read(input);
```

## Modules

| Module                                         | Artifact                                | Description                                                     |
|------------------------------------------------|-----------------------------------------|-----------------------------------------------------------------|
| [`bit-bind-api`](bit-bind-api/README.md)             | `io.github.jinahya:bit-bind-api`        | Binding annotations and the runtime readers and writers.        |
| [`bit-bind-processor`](bit-bind-processor/README.md) | `io.github.jinahya:bit-bind-processor`  | Optional annotation processor that checks `@Bits` at compile time. |

## Requirements

Java 17 or later.

## Building

```sh
mvn test       # build and test all modules
mvn install    # install the snapshots into the local repository for consumer builds
```

## License

[Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0)
