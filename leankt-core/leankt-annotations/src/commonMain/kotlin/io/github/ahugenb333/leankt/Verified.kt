package io.github.ahugenb333.leankt

/**
 * Marks Kotlin to be translated to Lean 4.
 *
 * On a function, the function must belong to the verified subset: a pure function over `Int`,
 * `Boolean`, and verified data types. On a sealed interface, the interface and the data classes
 * and data objects that implement it in the same file become one Lean inductive type.
 *
 * The annotation is retained in the binary so later versions can see it across modules.
 */
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
@Retention(AnnotationRetention.BINARY)
public annotation class Verified
