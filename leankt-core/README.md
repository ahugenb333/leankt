# LeanKt

How to build and check the example is in the [repository README](../README.md).

LeanKt translates a restricted subset of Kotlin into Lean 4 during compilation, so the code you prove things about is the code that runs on the JVM.

The design is in [docs/design.md](docs/design.md).

`leankt-core` contains three modules, following the JetBrains compiler-plugin template:

- `leankt-annotations`: the `@Verified` annotation.
- `leankt-compiler-plugin`: the K2 checker and the Lean emitter.
- `leankt-gradle-plugin`: applies the compiler plugin and runs `lake build`.

The plugin id is `io.github.ahugenb333.leankt`. `leankt-example` is a separate build that consumes this one.
