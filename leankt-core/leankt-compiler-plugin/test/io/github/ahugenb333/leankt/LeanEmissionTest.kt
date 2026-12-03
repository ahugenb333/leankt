package io.github.ahugenb333.leankt

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.io.path.writeText

class LeanEmissionTest {
    @Test
    fun `emits Lean for the verified list`() {
        val result = compile(VERIFIED_LIST)
        assertEquals(ExitCode.OK, result.exit, result.output)
        val generated = Files.walk(result.lean).use { paths ->
            paths.filter { it.toString().endsWith(".lean") }.findFirst().orElseThrow().readText()
        }
        assertTrue(generated.contains("inductive IntList where"), generated)
        assertTrue(generated.contains("-- leankt: Input.kt append"), generated)
        assertTrue(generated.contains("def append"), generated)
        assertTrue(generated.contains("def reverse"), generated)
        assertTrue(generated.contains("def length"), generated)
        assertTrue(generated.contains("Int32"), generated)
        assertTrue(!generated.contains("partial "), generated)
    }

    @Test
    fun `rejects var inside a verified function`() {
        val result = compile(
            """
            package example
            import io.github.ahugenb333.leankt.Verified
            @Verified
            fun broken(x: Int): Int {
                var y = x
                return y
            }
            """.trimIndent(),
        )
        assertEquals(ExitCode.COMPILATION_ERROR, result.exit, result.output)
        assertTrue(result.output.contains("verified code cannot use 'var'"), result.output)
    }

    @Test
    fun `rejects division inside a verified function`() {
        val result = compile(
            """
            package example
            import io.github.ahugenb333.leankt.Verified
            @Verified
            fun broken(x: Int): Int = x / 2
            """.trimIndent(),
        )
        assertEquals(ExitCode.COMPILATION_ERROR, result.exit, result.output)
        assertTrue(result.output.contains("division"), result.output)
    }

    private fun compile(source: String): CompileResult {
        val root = Files.createTempDirectory("leankt")
        val sourceFile = root.resolve("Input.kt")
        val classes = root.resolve("classes")
        val lean = root.resolve("lean")
        Files.createDirectories(classes)
        sourceFile.writeText(source)
        val output = ByteArrayOutputStream()
        val exit = PrintStream(output).use { stream ->
            K2JVMCompiler().exec(
                stream,
                "-Xplugin=${System.getProperty("leankt.plugin.jar")}",
                "-P",
                "plugin:io.github.ahugenb333.leankt:outputDir=${lean.toAbsolutePath()}",
                "-d",
                classes.toString(),
                "-classpath",
                System.getProperty("annotationsRuntime.jvm.classpath"),
                sourceFile.toString(),
            )
        }
        return CompileResult(exit, output.toString(), lean)
    }
}

private class CompileResult(
    val exit: ExitCode,
    val output: String,
    val lean: java.nio.file.Path,
)

private val VERIFIED_LIST = """
    package example

    import io.github.ahugenb333.leankt.Verified

    @Verified
    sealed interface IntList
    data object Nil : IntList
    data class Cons(val head: Int, val tail: IntList) : IntList

    @Verified
    fun append(xs: IntList, ys: IntList): IntList = when (xs) {
        is Nil -> ys
        is Cons -> Cons(xs.head, append(xs.tail, ys))
    }

    @Verified
    fun reverse(xs: IntList): IntList = when (xs) {
        is Nil -> Nil
        is Cons -> append(reverse(xs.tail), Cons(xs.head, Nil))
    }

    @Verified
    fun length(xs: IntList): Int = when (xs) {
        is Nil -> 0
        is Cons -> length(xs.tail) + 1
    }
""".trimIndent()
