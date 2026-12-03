---
name: purify-kotlin
description: >-
  Rewrite Kotlin into the LeanKt @Verified subset, extracting pure provable
  functions and leaving effects in an ordinary shell. Use when the user asks
  to purify Kotlin, extract a verified core, make functions provable, or
  convert Kotlin into @Verified functions.
---

# Purify Kotlin

Split ordinary Kotlin into `@Verified` functions LeanKt can translate, and an ordinary shell that calls them. Maximize the verified part. Preserve behavior.

The subset is [leankt-core/docs/design.md](../leankt-core/docs/design.md), section "Verified subset v0". That document wins over this skill. Read its Allowed and Rejected lists before inventing a translation.

## Procedure

1. Find every value-to-value computation. Leave I/O, time, randomness, and Android or framework calls in the shell.
2. Rewrite the pure part into the shapes below. A construct the subset rejects stays in the shell, even when the rewrite would be shorter.
3. Keep data types as data. Move behavior to top-level functions.
4. Compile, when the code lives in a module that applies `io.github.ahugenb333.leankt`. From `leankt-example`, run `./gradlew compileKotlin` (`gradlew.bat` on Windows). A `verified code cannot use ...` error means that piece goes back to the shell or gets another rewrite. Repeat until the verified code compiles.
5. Report with the ledger below. Do not write Lean proofs unless the user asks.

## Shapes that can be verified

- Top-level function, no receiver, no generics, no default arguments, no `vararg`. Explicit return type. Parameters and result are `Int`, `Boolean`, or a verified data type.
- Body is an expression, or `val`s followed by one `return`.
- `if` / `else` as an expression.
- `when (x)` on a sealed value: every branch is `is Subtype`, no `else`. Inside the branch, use the subject's fields.
- Direct recursion on a field taken from that `when`.
- `Int` `+`, `-`, `*`, unary `-`, and `<`, `<=`, `>`, `>=`, `==`, `!=`. `Boolean` `&&`, `||`, `!`, `==`, `!=`.
- A non-generic `sealed interface` in one file, subtypes only `data class` or `data object`, properties only `val`s in the primary constructor. `@Verified` goes on the interface and on each top-level function.

## Rewrites

- A method on a data type becomes a top-level function. The receiver is the first parameter.
- A `var` that is assigned once per step becomes a `val`, or a parameter of a recursive function.
- A loop that peels one constructor of a sealed value becomes `when` plus a recursive call on that field.
- A block that computes one result becomes an expression body.

## Stays in the shell

`var` updated across a loop that is not structural recursion. Loops over arrays, strings, ranges, or iterators. `null`, `throw`, `try`, `/`, `%`, generics, lambdas, extension or member functions left as members. `Long`, `String`, `Double`, and standard-library collections. Mutual recursion. Anything the compiler rejects.

If a pure core is trapped inside one of those, pull the core out and leave the rejected wrapper in the shell. A function that reads a file and then reverses a list keeps the read in the shell and the reverse in `@Verified`.

## Ledger

After the code, report:

| Piece | Where it went | Why |
| --- | --- | --- |
| name | verified or shell | subset rule, or "unchanged" |

State what was not compiled, when step 4 did not run.

## Examples

See [examples.md](examples.md).
