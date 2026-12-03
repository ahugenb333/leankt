# LeanKt

LeanKt checks proofs about ordinary Kotlin. You mark a function or a sealed type with `@Verified`. A Kotlin compiler plugin writes a Lean 4 definition of that code while kotlinc compiles it to JVM bytecode. You write theorems about the generated definitions in Lean. `gradlew check` runs those proofs, and the build fails when a proof does not go through.

The Kotlin that runs is the Kotlin you wrote. Lean sees a translation of it. The translation is the trusted part: a proof shows that the generated Lean definition has the property you stated.

The verified subset is small on purpose. The rules are in [leankt-core/docs/design.md](leankt-core/docs/design.md). Anything outside the subset is a compile error on the Kotlin line.

LeanKt is released under the [MIT license](LICENSE).

## Layout

| Directory | What it is |
| --- | --- |
| `leankt-core` | The `@Verified` annotation, the compiler plugin, and the Gradle plugin. |
| `leankt-example` | Proved programs: a list, a tree, an expression evaluator, and insertion sort. |

`leankt-example` consumes `leankt-core` through a Gradle included build. The plugin id is `io.github.ahugenb333.leankt`. What each program proves is written up in [leankt-example/CATALOG.md](leankt-example/CATALOG.md).

## Requirements

- JDK 17
- [elan](https://github.com/leanprover/elan), installed so that `lake` is at `%USERPROFILE%\.elan\bin\lake` (or `~/.elan/bin/lake`). The example pins Lean 4.36.0 in `leankt-example/lean/lean-toolchain`.

Kotlin 2.5.0 and Gradle 9.6.1 come from the wrappers and version catalog. You do not install them separately.

## Check the example

From `leankt-example`:

```bat
gradlew.bat check
```

On macOS or Linux, use `./gradlew check`.

`check` does three things:

1. Compiles `src/main/kotlin` and writes `lean/Generated`. That directory is generated. Do not edit it.
2. Runs the JVM tests in `src/test`.
3. Runs `lake build` in `lean`. That checks `lean/Proofs.lean` against the generated definitions. A `sorry`, a failed proof, or a missing `lake` fails the build.

## Test the translator

From `leankt-core`:

```bat
gradlew.bat :leankt-compiler-plugin:test
```

Those tests compile small `@Verified` programs with the plugin. The differential test then runs the same functions on the JVM and evaluates the emitted Lean definitions. The test fails when a result disagrees. `lake` has to be installed for that test.

## Continuous integration

GitHub Actions runs both of those checks. The workflow installs JDK 17 and Lean 4.36.0, then:

1. `leankt-core`: `./gradlew :leankt-compiler-plugin:test`, including the differential test.
2. `leankt-example`: `./gradlew check`, which compiles the Kotlin, runs the JVM tests, and runs `lake build` on the proofs.
