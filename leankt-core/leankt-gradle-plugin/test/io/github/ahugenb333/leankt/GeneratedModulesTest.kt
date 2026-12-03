package io.github.ahugenb333.leankt

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test

class GeneratedModulesTest {
    @TempDir
    lateinit var root: File

    @Test
    fun `quotes a package segment that is a Lean keyword`() {
        val file = File(root, "Generated/example/IntList.lean")
        file.parentFile.mkdirs()
        file.writeText("def unused := 0\n")

        assertEquals(
            listOf("+Generated.«example».IntList"),
            GeneratedModules.moduleArguments(root, "Generated"),
        )
    }

    @Test
    fun `lists every generated file`() {
        File(root, "Generated/example/Sort.lean").apply { parentFile.mkdirs(); writeText("") }
        File(root, "Generated/example/Tree.lean").apply { parentFile.mkdirs(); writeText("") }

        assertEquals(
            listOf("Generated/example/Sort.lean", "Generated/example/Tree.lean"),
            GeneratedModules.leanFiles(root, "Generated").map { it.relativeTo(root).invariantSeparatorsPath },
        )
    }
}
