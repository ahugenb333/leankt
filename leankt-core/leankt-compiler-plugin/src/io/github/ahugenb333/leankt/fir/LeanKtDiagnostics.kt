package io.github.ahugenb333.leankt.fir

import org.jetbrains.kotlin.com.intellij.psi.PsiElement
import org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap
import org.jetbrains.kotlin.diagnostics.KtDiagnosticsContainer
import org.jetbrains.kotlin.diagnostics.error1
import org.jetbrains.kotlin.diagnostics.errorWithoutSource
import org.jetbrains.kotlin.diagnostics.rendering.BaseDiagnosticRendererFactory

internal const val VERIFIED_FQ_NAME = "io.github.ahugenb333.leankt.Verified"

internal object LeanKtMessages {
    const val VAR = "verified code cannot use 'var'"
    const val DIVISION =
        "verified code cannot use division or remainder, because Kotlin and Lean disagree on division by zero"
    const val NULLABLE = "verified code cannot use nullable types"
    const val GENERICS = "verified code cannot use generics"
    const val TOP_LEVEL = "verified functions must be top-level"
    const val EXPLICIT_RETURN = "verified functions need an explicit return type"
    const val RECEIVER = "verified functions cannot have a receiver"
    const val DEFAULT_ARGUMENT = "verified functions cannot have default arguments"
    const val VARARG = "verified code cannot use vararg"
    const val EARLY_RETURN = "verified code cannot return early"
    const val ELSE_BRANCH = "verified when expressions cannot have an else branch"
    const val WHEN_SUBJECT = "a verified when subject must be a parameter or a local val"
    const val WHEN_CONDITION = "verified when branches must be 'is' checks of data subtypes"
    const val WHEN_GUARD = "verified code cannot use when guards"
    const val SEALED = "put @Verified on a sealed interface, not on this declaration"
    const val SAME_FILE = "verified sealed subtypes must be declared in the same file as the interface"
    const val DATA_SUBTYPE = "a verified sealed subtype must be a data class or a data object"
    const val NO_SUBTYPES = "a verified sealed interface needs a data subtype in the same file"
    const val MEMBER = "verified data types cannot declare members other than constructor vals"
    const val NO_BODY = "verified functions need a body"
    const val TYPE = "this type is not in the verified subset"
    const val EXPRESSION = "this expression is not in the verified subset"
}

internal object LeanKtDiagnostics : KtDiagnosticsContainer() {
    val LEANKT_ERROR by error1<PsiElement, String>()
    val LEANKT_EMIT_ERROR by errorWithoutSource()

    override fun getRendererFactory(): BaseDiagnosticRendererFactory = Messages

    private object Messages : BaseDiagnosticRendererFactory() {
        override val MAP: KtDiagnosticFactoryToRendererMap by KtDiagnosticFactoryToRendererMap("LeanKt") { map ->
            map.put(LEANKT_ERROR, "{0}", null)
            map.put(LEANKT_EMIT_ERROR, "{0}")
        }
    }
}
