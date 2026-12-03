# LeanKt

LeanKt checks hand-written Lean proofs about a small subset of Kotlin. You write functions in that subset and mark them `@Verified`. A compiler plugin writes a Lean 4 definition of that code while kotlinc compiles the same function to JVM bytecode. You write the theorems in Lean. `gradlew check` runs them, and the build fails when a proof does not go through.

The function that runs is the function you wrote. Lean sees a translation of it. The translation is the trusted part: a proof shows that the generated definition has the property you stated. It does not show that an arbitrary Kotlin program has that property. A marked function outside the subset is a compile error on that line. Unmarked code is not verified, and it can call a verified function.

## Documentation

| Document | What it answers |
| --- | --- |
| [leankt-core/docs/design.md](leankt-core/docs/design.md) | The subset, how Kotlin becomes Lean, what a proof does and does not cover, and the [roadmap](leankt-core/docs/design.md#roadmap). |
| [leankt-example/CATALOG.md](leankt-example/CATALOG.md) | The proved programs: a list, a tree, an expression evaluator, and insertion sort, with the Kotlin and the theorem statements. |
| [purifier-skill/SKILL.md](purifier-skill/SKILL.md) | How to rewrite Kotlin into the subset. The design doc wins when the two disagree. |
| [purifier-skill/examples.md](purifier-skill/examples.md) | Before-and-after rewrites, including a loop turned into recursion. |
| [leankt-core/README.md](leankt-core/README.md) | The annotation, the compiler plugin, and the Gradle plugin. |
| [LICENSE](LICENSE) | The MIT license. |

## The subset

The allowed and rejected lists are [Verified subset v0](leankt-core/docs/design.md#verified-subset-v0). A verified function uses `Int`, `Boolean`, or a sealed data type declared in one file. The body is `if`, an exhaustive `when`, and a recursive call on a field taken from that `when`. `Int` arithmetic wraps. `@Verified` goes on the sealed interface and on each function, and anything they call must itself be verified.

Three limits are easy to miss. `/` and `%` are rejected, because Kotlin throws on division by zero and Lean's `Int32` division returns `0`. Two verified functions cannot call each other in a cycle. Lean also rejects a recursive function when it cannot see that the function ends. `leanCheck` names the Kotlin function and then prints the `lake` output. LeanKt does not emit `partial`.

Code that cannot move stays unmarked. A function that reads a file and then reverses a list keeps the read outside `@Verified`. Only the reverse can be translated and proved. The [purifier skill](purifier-skill/SKILL.md) is that rewrite.

`leankt-example` consumes `leankt-core` through a Gradle included build. The plugin id is `io.github.ahugenb333.leankt`.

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

`check` does four things:

1. Compiles `src/main/kotlin` and writes `lean/Generated`. That directory is generated. Do not edit it.
2. Runs the JVM tests in `src/test`.
3. Runs `leanDefinitions`, which typechecks every generated Lean file and does not read `Proofs.lean`.
4. Runs `leanCheck`, a `lake build` in `lean`. That checks `lean/Proofs.lean` against the generated definitions. A failure in a generated definition names the Kotlin function, then prints the `lake` output. A `sorry`, a failed proof, or a missing `lake` fails the build.

## Test the translator

From `leankt-core`:

```bat
gradlew.bat :leankt-compiler-plugin:test
```

Those tests compile small `@Verified` programs with the plugin. The differential test then runs the same functions on the JVM and evaluates the emitted Lean definitions. The test fails when a result disagrees. `lake` has to be installed for that test.

## Continuous integration

GitHub Actions runs both of those checks. The workflow installs JDK 17 and Lean 4.36.0, then:

1. `leankt-core`: `./gradlew :leankt-compiler-plugin:test`, including the differential test.
2. `leankt-example`: `./gradlew check`, which compiles the Kotlin, runs the JVM tests, typechecks the generated Lean, and runs `lake build` on the proofs.

Typechecking the generated Lean before the proofs, and naming the Kotlin function when `lake` fails, follows an idea from JetBrains' [SnaKt](https://github.com/JetBrains/SnaKt). LeanKt does not include SnaKt's code.
