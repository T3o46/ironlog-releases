package com.ironlog.app.util

object ExerciseNameCleaner {

    private val EQUIPMENT_PAREN_REGEX = Regex(
        """\s*\((?:barbell|dumbbell|dumbbells|cable|machine|smith\s+machine|ez[\s-]*bar|e-z\s+curl\s+bar|body\s*weight|kettlebell|kettlebells|band|bands|resistance\s+band|plate|plates|leverage\s+machine|suspension|olympic\s+barbell)\)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_SEP_REGEX = Regex("""[\s\-–—•:|/]+$""")

    /**
     * Removes redundant trailing parenthetical equipment tags like `(Cable)`, `(Machine)`,
     * `(Barbell)`, `(Dumbbell)`, `(Smith Machine)`, `(EZ Bar)`, etc., since equipment is
     * already shown as a dedicated tag/subtitle in the UI.
     *
     * Preserves meaningful non-equipment qualifiers like `(Weighted)`, `(Assisted)`,
     * `(Hyperextension)`, `(Close Grip)`, `(Single Arm)`, etc.
     */
    fun stripEquipmentSuffix(rawName: String): String {
        var current = rawName.trim()
        if (current.isEmpty()) return current

        var prev: String
        do {
            prev = current
            current = EQUIPMENT_PAREN_REGEX.replace(current, "").trim()
            current = TRAILING_SEP_REGEX.replace(current, "").trim()
        } while (current != prev && current.isNotEmpty())

        return current.ifBlank { rawName.trim() }
    }
}
