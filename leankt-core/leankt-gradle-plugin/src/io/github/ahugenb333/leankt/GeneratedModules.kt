package io.github.ahugenb333.leankt

import java.io.File

internal object GeneratedModules {
    fun moduleArguments(leanDirectory: File, modulePrefix: String): List<String> =
        leanFiles(leanDirectory, modulePrefix).map { "+${moduleName(leanDirectory, it)}" }

    fun leanFiles(leanDirectory: File, modulePrefix: String): List<File> {
        val root = File(leanDirectory, modulePrefix)
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "lean" }
            .sortedBy { it.relativeTo(leanDirectory).invariantSeparatorsPath }
            .toList()
    }

    fun moduleName(leanDirectory: File, file: File): String {
        val relative = file.relativeTo(leanDirectory).invariantSeparatorsPath.removeSuffix(".lean")
        return relative.split('/').joinToString(".") { leanSegment(it) }
    }

    private fun leanSegment(name: String): String =
        if (name in LEAN_KEYWORDS || name.any { !it.isLetterOrDigit() && it != '_' }) "«$name»" else name

    private val LEAN_KEYWORDS = setOf(
        "def", "theorem", "if", "then", "else", "match", "with", "fun", "let", "where", "in", "end",
        "true", "false", "Type", "Prop", "Sort", "by", "have", "show", "from", "import", "namespace",
        "open", "section", "variable", "axiom", "partial", "private", "protected", "public", "meta",
        "mutual", "inductive", "structure", "class", "instance", "abbrev", "sorry", "do", "return",
        "example",
    )
}
