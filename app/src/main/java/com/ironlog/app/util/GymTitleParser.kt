package com.ironlog.app.util

import java.util.Locale

object GymTitleParser {

    private val GENERIC_TRAILING_WORDS = setOf(
        "workout", "day", "push", "pull", "legs", "leg", "upper", "lower", "body",
        "full", "strength", "hypertrophy", "foundations", "ppl", "arms", "arm",
        "chest", "back", "shoulders", "shoulder", "core", "abs", "cardio", "glutes",
        "session", "morning", "afternoon", "evening", "night", "training", "routine",
        "split", "a", "b", "c", "d", "1", "2", "3", "4", "copy", "power", "heavy", "light"
    )

    private val EXPLICIT_DELIMITERS = listOf(" - ", " – ", " — ", " | ", " @ ", " / ", " : ")

    /**
     * Extracts the gym name placed at the end of a workout title.
     * Priority:
     * 1. Exact suffix match against known saved gyms (longest first, supports multi-word gyms).
     * 2. Trailing parenthetical suffix, e.g. "Push Day (Pulse)" -> "Pulse".
     * 3. Explicit separator near the end, e.g. "Legs - Next Level" -> "Next Level".
     * 4. Final space-separated word when title has >= 2 words and the last word is not a generic workout term.
     */
    fun extractGymFromTitle(
        rawTitle: String,
        knownGyms: Collection<String> = emptyList()
    ): String {
        val title = rawTitle.trim()
        if (title.isEmpty()) return ""

        // 1. Match known gyms (longest first so "Next Level Fitness" wins over "Fitness")
        val sortedKnown = knownGyms
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }

        val lowerTitle = title.lowercase(Locale.getDefault())
        for (gym in sortedKnown) {
            val lowerGym = gym.lowercase(Locale.getDefault())
            if (lowerTitle == lowerGym) return gym
            if (lowerTitle.endsWith(lowerGym)) {
                val beforeIdx = lowerTitle.length - lowerGym.length - 1
                if (beforeIdx >= 0) {
                    val ch = lowerTitle[beforeIdx]
                    if (ch == ' ' || ch == '-' || ch == '|' || ch == '@' || ch == '(' || ch == '/' || ch == ',') {
                        return gym
                    }
                }
            }
            if (lowerTitle.endsWith("($lowerGym)")) {
                return gym
            }
        }

        // 2. Trailing parentheses: "Push Day (Pulse)"
        val parenMatch = Regex("\\(([^()]{2,35})\\)$").find(title)
        if (parenMatch != null) {
            val candidate = parenMatch.groupValues[1].trim()
            if (candidate.lowercase(Locale.US) !in GENERIC_TRAILING_WORDS) {
                return candidate
            }
        }

        // 3. Explicit delimiter: "Push Day - Next Level"
        for (delim in EXPLICIT_DELIMITERS) {
            val idx = title.lastIndexOf(delim)
            if (idx > 0) {
                val candidate = title.substring(idx + delim.length).trim()
                if (candidate.length in 2..35 && candidate.lowercase(Locale.US) !in GENERIC_TRAILING_WORDS) {
                    return candidate
                }
            }
        }

        // 4. Last token fallback: "Push Day Pulse" -> "Pulse"
        val words = title.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size >= 2) {
            val lastWord = words.last().trim(',', '.', ')', ']', '-', ':')
            if (lastWord.length >= 2 && lastWord.lowercase(Locale.US) !in GENERIC_TRAILING_WORDS) {
                return lastWord
            }
        }

        return ""
    }

    /**
     * Strips the trailing gym name (and any separator/parentheses right before it) from a workout title.
     * Example: "Push Day - Next Level" + "Next Level" -> "Push Day"
     *          "Upper Body (Pulse)" + "Pulse" -> "Upper Body"
     *          "Legs Flais" + "Flais" -> "Legs"
     * Never returns an empty string — falls back to original trimmed title if nothing remains.
     */
    fun stripGymFromTitle(rawTitle: String, gymName: String): String {
        val title = rawTitle.trim()
        val gym = gymName.trim()
        if (title.isEmpty() || gym.isEmpty()) return title

        val lowerTitle = title.lowercase(Locale.getDefault())
        val lowerGym = gym.lowercase(Locale.getDefault())

        val stripped = when {
            lowerTitle.endsWith("($lowerGym)") -> {
                title.substring(0, title.length - gym.length - 2)
            }
            lowerTitle.endsWith(lowerGym) -> {
                val beforeIdx = title.length - gym.length - 1
                if (beforeIdx >= 0) {
                    val ch = title[beforeIdx]
                    if (ch == ' ' || ch == '-' || ch == '–' || ch == '—' || ch == '|' || ch == '@' || ch == '/' || ch == ':' || ch == ',') {
                        title.substring(0, title.length - gym.length)
                    } else {
                        title
                    }
                } else {
                    title
                }
            }
            else -> title
        }

        val cleaned = stripped
            .trimEnd()
            .trimEnd('-', '–', '—', '|', '@', '/', ':', ',')
            .trim()

        return cleaned.ifEmpty { title }
    }
}
