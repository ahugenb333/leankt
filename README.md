# LeanKt

LeanKt checks proofs about ordinary Kotlin. You mark a function or a sealed type with `@Verified`. A Kotlin compiler plugin writes a Lean 4 definition of that code while kotlinc compiles it to JVM bytecode. You write theorems about the generated definitions in Lean. `gradlew check` runs those proofs, and the build fails when a proof does not go through.

The Kotlin that runs is the Kotlin you wrote. Lean sees a translation of it. The translation is the trusted part: a proof shows that the generated Lean definition has the property you stated.

The full rules are in [leankt-core/docs/design.md](leankt-core/docs/design.md). [purifier-skill/SKILL.md](purifier-skill/SKILL.md) is the procedure for rewriting ordinary Kotlin into this subset.

LeanKt is released under the [MIT license](LICENSE).

Typechecking the generated Lean before the proofs, and naming the Kotlin function when `lake` fails, follows JetBrains' [SnaKt](https://github.com/JetBrains/SnaKt): conversion runs before the slower verifier, and a prover result is reported against the source. LeanKt does not include SnaKt's code.

## What can be converted and proved

A piece of Kotlin can be converted when it is already, or can be rewritten as, a pure function in the verified subset. It can be proved when that function has been translated and a hand-written Lean theorem about the generated definition checks.

Converted code looks like this:

- Types are `Int`, `Boolean`, or a verified data type. A verified data type is a non-generic `sealed interface` in one file, whose direct subtypes are `data class` or `data object` values with `val` properties only.
- Functions are top-level, with an explicit return type, no receiver, no generics, no default arguments, and no `vararg`.
- The body is an expression, or `val` declarations followed by one `return`.
- `if` / `else` is an expression. `when (x)` matches a sealed value with one `is` branch per subtype and no `else`.
- Recursion is a direct call on a field taken from that `when`. `append`, `reverse`, and `length` in `leankt-example` are this shape.
- `Int` can use `+`, `-`, `*`, unary `-`, and `<`, `<=`, `>`, `>=`, `==`, `!=`. `Boolean` can use `&&`, `||`, `!`, `==`, and `!=`. `Int` arithmetic wraps, and the theorem has to hold with that wrapping.

`@Verified` goes on the sealed interface and on each of those functions. Anything they call must itself be verified. `gradlew check` then runs the Lean proofs. A proof that does not go through fails the build.

A loop that peels one constructor, or a method that only computes, can be rewritten into the shape above. The result is what gets proved. The original `var` or method call site stays as ordinary Kotlin and calls the verified function.

## What cannot

Anything outside the subset is a compile error on the Kotlin line. It is not translated, and there is nothing for Lean to prove.

That includes `var`, assignment, loops left as loops, `throw`, `try`, `null`, generics, lambdas, extension functions, and member functions left as members. It includes `Long`, `String`, `Double`, collections, and the rest of the standard library. It includes `/` and `%`, because Kotlin throws on division by zero and Lean's `Int32` division returns `0`. It includes `==` on a data type. A sealed subtype such as `Cons` cannot be used as a type of its own. Two verified functions cannot call each other in a cycle, and verified code cannot call ordinary Kotlin.

Lean also rejects a recursive function when it cannot see that the function ends. `leanCheck` names the Kotlin function and then prints the `lake` output. LeanKt does not emit `partial`, so an unproved recursive function is not a verified function with a hole in it.

Code that cannot move stays in a normal Kotlin shell. A function that reads a file and then reverses a list keeps the read in the shell. Only the reverse can be converted and proved.

## Layout

| Directory | What it is |
| --- | --- |
| `leankt-core` | The `@Verified` annotation, the compiler plugin, and the Gradle plugin. |
| `leankt-example` | Proved programs: a list, a tree, an expression evaluator, and insertion sort. |
| `purifier-skill` | How to rewrite ordinary Kotlin into the verified subset. |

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
