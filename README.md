# bit-bind

Declarative binding of Java records and classes to bit streams, built on
[`bit-io`](https://github.com/jinahya/bit-io).

```java
record Header(@BitbIntegral(size = 4, unsigned = true) int version,
              @BitbIntegral(size = 3, unsigned = true) byte flags,
              boolean last,
              @BitbIntegral(size = 7, unsigned = true) int length,
              @BitbCount("length") byte[] payload) {
}

Bitb.writer(Header.class).write(output, header);
Header read = Bitb.reader(Header.class).read(input);
```

## Modules

| Module                                         | Artifact                                | Description                                                     |
|------------------------------------------------|-----------------------------------------|-----------------------------------------------------------------|
| [`bit-bind-api`](bit-bind-api/README.md)             | `io.github.jinahya:bit-bind-api`        | Binding annotations and the runtime readers and writers.        |
| [`bit-bind-processor`](bit-bind-processor/README.md) | `io.github.jinahya:bit-bind-processor`  | Optional annotation processor that checks `@BitbIntegral`/`@BitbFloating` at compile time. |

## Requirements

Java 17 or later.

## Building

```sh
mvn test       # build and test all modules
mvn install    # install the snapshots into the local repository for consumer builds
```

## License

[Apache License, Version 2.0](https://www.apache.org/licenses/LICENSE-2.0)
