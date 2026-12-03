package io.github.ahugenb333.leankt

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.cli.jvm.K2JVMCompiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import kotlin.io.path.writeText
import kotlin.random.Random

class DifferentialTest {
    @Test
    fun `JVM results match the evaluated Lean definitions`() {
        val root = Files.createTempDirectory("leankt-diff")
        val source = root.resolve("Functions.kt")
        val classes = root.resolve("classes")
        val lean = root.resolve("lean")
        Files.createDirectories(classes)
        source.writeText(SOURCE)
        val compilerOutput = ByteArrayOutputStream()
        val exit = PrintStream(compilerOutput).use { stream ->
            K2JVMCompiler().exec(
                stream,
                "-Xplugin=${System.getProperty("leankt.plugin.jar")}",
                "-P",
                "plugin:io.github.ahugenb333.leankt:outputDir=${lean.resolve("Generated").toAbsolutePath()}",
                "-P",
                "plugin:io.github.ahugenb333.leankt:modulePrefix=Generated",
                "-d",
                classes.toString(),
                "-classpath",
                System.getProperty("annotationsRuntime.jvm.classpath"),
                source.toString(),
            )
        }
        assertEquals(ExitCode.OK, exit, compilerOutput.toString())

        val guards = URLClassLoader(arrayOf(classes.toUri().toURL()), javaClass.classLoader).use { loader ->
            val program = JvmProgram(loader)
            buildList {
                addAll(program.listGuards())
                addAll(program.intGuards())
                addAll(program.boolGuards())
            }
        }
        lean.resolve("lean-toolchain").writeText("leanprover/lean4:v4.36.0\n")
        lean.resolve("lakefile.lean").writeText(LAKEFILE)
        lean.resolve("Checks.lean").writeText(checksFile(guards))

        val log = root.resolve("lake.log")
        val lake = lakeExecutable()
        val process = ProcessBuilder(lake.absolutePath, "build")
            .directory(lean.toFile())
            .redirectErrorStream(true)
            .redirectOutput(log.toFile())
            .start()
        val finished = process.waitFor(3, TimeUnit.MINUTES)
        val output = Files.readString(log)
        if (!finished) {
            process.destroyForcibly()
            error("lake build timed out\n$output")
        }
        assertEquals(0, process.exitValue(), output)
    }
}

private class JvmProgram(loader: ClassLoader) {
    private val listClass = loader.loadClass("example.IntList")
    private val functions = loader.loadClass("example.FunctionsKt")
    private val nil = loader.loadClass("example.Nil").getField("INSTANCE").get(null)
    private val cons = loader.loadClass("example.Cons").getConstructor(
        Int::class.javaPrimitiveType,
        listClass,
    )
    private val lists = sampleLists()

    fun listGuards(): List<String> = buildList {
        for (heads in lists) {
            val value = kotlinList(heads)
            add("length ${renderList(value)} == ${renderInt(callInt("length", value))}")
            add("sameList (reverse ${renderList(value)}) ${renderList(callList("reverse", value))}")
        }
        for (left in lists) {
            for (right in lists) {
                val xs = kotlinList(left)
                val ys = kotlinList(right)
                val appended = callList("append", xs, ys)
                add("sameList (append ${renderList(xs)} ${renderList(ys)}) ${renderList(appended)}")
            }
        }
    }

    fun intGuards(): List<String> {
        val values = listOf(0, 1, -1, 2, Int.MAX_VALUE, Int.MIN_VALUE, Int.MAX_VALUE - 1, Int.MIN_VALUE + 1)
        return buildList {
            for (left in values) {
                for (right in values) {
                    add(intGuard("add", left, right))
                    add(intGuard("sub", left, right))
                    add(intGuard("mul", left, right))
                    add("lt ${renderInt(left)} ${renderInt(right)} == ${callBoolean("lt", left, right)}")
                }
            }
            for (value in values) {
                add("neg ${renderInt(value)} == ${renderInt(callInt("neg", value))}")
            }
        }
    }

    fun boolGuards(): List<String> {
        val values = listOf(false, true)
        return buildList {
            for (left in values) {
                for (right in values) {
                    add("band $left $right == ${callBoolean("band", left, right)}")
                    add("bor $left $right == ${callBoolean("bor", left, right)}")
                    add(
                        "pick $left ${renderInt(left.toInt())} ${renderInt(right.toInt())} == " +
                            renderInt(callInt("pick", left, left.toInt(), right.toInt())),
                    )
                }
            }
            for (value in values) {
                add("bnot $value == ${callBoolean("bnot", value)}")
            }
        }
    }

    private fun intGuard(name: String, left: Int, right: Int): String =
        "$name ${renderInt(left)} ${renderInt(right)} == ${renderInt(callInt(name, left, right))}"

    private fun sampleLists(): List<List<Int>> {
        val rng = Random(20261202)
        val pool = intArrayOf(0, 1, -1, 7, -8, 42, Int.MAX_VALUE, Int.MIN_VALUE)
        return buildList {
            add(emptyList())
            add(listOf(1, 2, 3))
            add(listOf(Int.MIN_VALUE, 0, Int.MAX_VALUE))
            repeat(8) {
                add(List(rng.nextInt(5)) { pool[rng.nextInt(pool.size)] })
            }
        }
    }

    private fun kotlinList(heads: List<Int>): Any {
        var current = nil
        for (head in heads.asReversed()) {
            current = cons.newInstance(head, current)
        }
        return current
    }

    private fun callList(name: String, vararg arguments: Any): Any =
        functions.getMethod(name, *parameterTypes(arguments)).invoke(null, *arguments)

    private fun callInt(name: String, vararg arguments: Any): Int =
        functions.getMethod(name, *parameterTypes(arguments)).invoke(null, *arguments) as Int

    private fun callBoolean(name: String, vararg arguments: Any): Boolean =
        functions.getMethod(name, *parameterTypes(arguments)).invoke(null, *arguments) as Boolean

    private fun parameterTypes(arguments: Array<out Any>): Array<Class<*>> =
        arguments.map { argument ->
            when (argument) {
                is Int -> Int::class.javaPrimitiveType!!
                is Boolean -> Boolean::class.javaPrimitiveType!!
                else -> listClass
            }
        }.toTypedArray()
}

private fun renderList(value: Any): String {
    if (value.javaClass.simpleName == "Nil") return ".Nil"
    val head = value.javaClass.getMethod("getHead").invoke(value) as Int
    val tail = value.javaClass.getMethod("getTail").invoke(value)
    return "(.Cons ${renderInt(head)} ${renderList(tail)})"
}

private fun renderInt(value: Int): String =
    if (value == Int.MIN_VALUE) "Int32.minValue" else "($value : Int32)"

private fun Boolean.toInt(): Int = if (this) 1 else 0

private fun checksFile(guards: List<String>): String = buildString {
    appendLine("import Generated.example.Functions")
    appendLine()
    appendLine("open «example»")
    appendLine()
    appendLine("def sameList : IntList → IntList → Bool")
    appendLine("  | .Nil, .Nil => true")
    appendLine("  | .Cons h1 t1, .Cons h2 t2 => h1 == h2 && sameList t1 t2")
    appendLine("  | _, _ => false")
    appendLine()
    guards.forEach { appendLine("#guard $it") }
}

private fun lakeExecutable(): File {
    val home = File(System.getProperty("user.home"), ".elan/bin")
    return listOf("lake.exe", "lake").map { File(home, it) }.firstOrNull { it.isFile }
        ?: error("Lean's lake executable was not found in ${home.absolutePath}")
}

private val LAKEFILE = """
    import Lake
    open Lake DSL

    package differential where
      leanOptions := #[⟨`warningAsError, true⟩]

    @[default_target]
    lean_lib Checks

    lean_lib Generated
""".trimIndent() + "\n"

private val SOURCE = """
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

    @Verified fun add(x: Int, y: Int): Int = x + y
    @Verified fun sub(x: Int, y: Int): Int = x - y
    @Verified fun mul(x: Int, y: Int): Int = x * y
    @Verified fun neg(x: Int): Int = -x
    @Verified fun lt(x: Int, y: Int): Boolean = x < y
    @Verified fun band(x: Boolean, y: Boolean): Boolean = x && y
    @Verified fun bor(x: Boolean, y: Boolean): Boolean = x || y
    @Verified fun bnot(x: Boolean): Boolean = !x
    @Verified fun pick(flag: Boolean, x: Int, y: Int): Int = if (flag) x else y
""".trimIndent()
