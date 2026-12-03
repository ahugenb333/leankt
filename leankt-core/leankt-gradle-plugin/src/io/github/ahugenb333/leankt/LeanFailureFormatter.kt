package io.github.ahugenb333.leankt

import java.io.File

internal object LeanFailureFormatter {
    private val location = Regex("""(?m)^(.+\.lean):(\d+):\d+:""")
    private val marker = Regex("""^-- leankt: (\S+) (\S+)$""")

    fun explain(output: String, lineAt: (file: String, oneBasedLine: Int) -> String?): String {
        val subjects = linkedSetOf<String>()
        for (match in location.findAll(output)) {
            val file = match.groupValues[1].trim()
            val line = match.groupValues[2].toInt()
            if (File(file).name == "Proofs.lean") {
                subjects += "theorems in Proofs.lean"
                continue
            }
            var cursor = line
            var found: String? = null
            while (cursor >= 1 && found == null) {
                val text = lineAt(file, cursor) ?: break
                val marked = marker.matchEntire(text.trim())
                if (marked != null) {
                    found = "${marked.groupValues[2]} in ${marked.groupValues[1]}"
                }
                cursor--
            }
            if (found != null) subjects += found
        }
        val header = if (subjects.isEmpty()) {
            "Lean check failed."
        } else {
            "Lean check failed for ${subjects.joinToString(", ")}."
        }
        return header + "\n\n" + output.trim()
    }
}
