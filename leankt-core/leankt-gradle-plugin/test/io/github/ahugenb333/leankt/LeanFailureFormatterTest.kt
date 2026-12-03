package io.github.ahugenb333.leankt

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LeanFailureFormatterTest {
    @Test
    fun `names the Kotlin function above a generated error`() {
        val lines = listOf(
            "-- leankt: IntList.kt append",
            "def append (xs : IntList) : IntList :=",
            "  match xs with",
        )
        val output = "Generated/example/IntList.lean:3:2: error: fail to show termination for\n  append"
        val explained = LeanFailureFormatter.explain(output) { _, line -> lines.getOrNull(line - 1) }
        assertTrue(explained.startsWith("Lean check failed for append in IntList.kt."), explained)
        assertTrue(explained.contains(output), explained)
    }

    @Test
    fun `names a Windows path and a hand-written proof`() {
        val output = "C:\\leankt\\lean\\Proofs.lean:8:0: error: unsolved goals"
        val explained = LeanFailureFormatter.explain(output) { _, _ -> null }
        assertTrue(explained.startsWith("Lean check failed for theorems in Proofs.lean."), explained)
        assertTrue(explained.contains(output), explained)
    }
}
