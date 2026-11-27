package com.ironlog.app.data.media

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class MediaCatalogEntry(
    val s: String = "",          // Slug in bryllim/workout-guide
    val n: String = "",          // Exercise name
    val e: String? = null,       // Equipment string
    val m: String? = null,       // Primary muscle string
    val f: List<String> = emptyList() // Relative SVG frame paths (frame-1.svg, frame-2.svg, frame-3.svg)
)

/**
 * Matches IronLog exercises against the uniform **Workout Guide** SVG library
 * (`bryllim/workout-guide`, CC BY-SA 4.0) bundled in `assets/workout_guide_index.json`
 * and returns direct raw CDN URLs for all 3 consistent transparent 512x512 SVG frames.
 */
object ExerciseMediaCatalog {

    private const val BASE_IMAGE_URL =
        "https://raw.githubusercontent.com/bryllim/workout-guide/main/packages/workout-guide/"

    @Volatile
    private var loadedEntries: List<IndexedEntry>? = null
    private val loadLock = Any()
    private val cacheByKey = ConcurrentHashMap<String, List<String>>()

    private data class IndexedEntry(
        val entry: MediaCatalogEntry,
        val normName: String,
        val tokens: Set<String>,
        val equipLower: String,
        val muscleLower: String
    )

    private val STOP_WORDS = setOf(
        "the", "with", "on", "to", "of", "and", "in", "a", "an", "for", "at", "from", "using", "grip"
    )

    private val EQUIPMENT_WORDS = setOf(
        "barbell", "dumbbell", "dumbbells", "cable", "machine", "smith", "ez", "kettlebell",
        "kettlebells", "band", "bands", "bodyweight", "plate", "plates"
    )

    private val MODIFIER_WORDS = setOf(
        "incline", "decline", "flat", "seated", "standing", "lying", "kneeling", "overhead",
        "lateral", "front", "rear", "reverse", "close", "wide", "neutral", "underhand", "narrow",
        "single", "one", "hammer", "preacher", "concentration", "arnold", "bulgarian", "romanian",
        "sumo", "hack", "goblet", "pendlay", "meadows", "spider", "face", "skull", "pec", "bayesian",
        "sissy", "nordic", "hanging", "weighted", "assisted", "straight", "rope", "v", "bar",
        "chest", "back", "leg", "calf", "hip", "glute", "tricep", "bicep", "shoulder", "wrist",
        "press", "fly", "row", "pulldown", "pushdown", "pullup", "chinup", "pushup", "dip",
        "curl", "extension", "raise", "squat", "deadlift", "lunge", "thrust", "shrug", "crunch",
        "plank", "pullover", "kickback", "abduction", "adduction", "clean", "snatch", "swing"
    )

    fun resolveImageUrls(context: Context, exercise: ExerciseEntity): List<String> {
        val cacheKey = "${exercise.id}|${exercise.name}|${exercise.equipment.name}|${exercise.muscleGroup.name}|${exercise.movementType.name}"
        cacheByKey[cacheKey]?.let { return it }

        val entries = ensureLoaded(context)
        val urls = resolveFromIndexed(entries, exercise)
        cacheByKey[cacheKey] = urls
        return urls
    }

    /**
     * Pure matching helper (also unit-testable without Android Context).
     */
    fun matchImageUrls(entries: List<MediaCatalogEntry>, exercise: ExerciseEntity): List<String> {
        val indexed = entries.map { toIndexed(it) }
        return resolveFromIndexed(indexed, exercise)
    }

    private fun ensureLoaded(context: Context): List<IndexedEntry> {
        loadedEntries?.let { return it }
        synchronized(loadLock) {
            loadedEntries?.let { return it }
            val parsed: List<MediaCatalogEntry> = runCatching {
                context.assets.open("workout_guide_index.json").bufferedReader().use { reader ->
                    val type = object : TypeToken<List<MediaCatalogEntry>>() {}.type
                    Gson().fromJson<List<MediaCatalogEntry>>(reader, type).orEmpty()
                }
            }.getOrDefault(emptyList())
            val indexed = parsed.map { toIndexed(it) }
            loadedEntries = indexed
            return indexed
        }
    }

    private fun toIndexed(entry: MediaCatalogEntry): IndexedEntry {
        val norm = canonicalize(entry.n)
        return IndexedEntry(
            entry = entry,
            normName = norm,
            tokens = tokenize(norm),
            equipLower = entry.e.orEmpty().lowercase(Locale.US),
            muscleLower = entry.m.orEmpty().lowercase(Locale.US)
        )
    }

    private fun resolveFromIndexed(
        entries: List<IndexedEntry>,
        exercise: ExerciseEntity
    ): List<String> {
        if (entries.isEmpty()) return emptyList()

        val queryNorm = canonicalize(exercise.name)
        val queryTokens = tokenize(queryNorm)
        val queryCoreTokens = queryTokens.filterNot { it in EQUIPMENT_WORDS }.toSet()

        val expectedEquip = expectedEquipments(exercise.equipment)
        val expectedMuscles = expectedMuscles(exercise.muscleGroup)
        val wantsSmith = exercise.equipment == Equipment.SMITH_MACHINE || queryNorm.contains("smith")
        val wantsEz = exercise.equipment == Equipment.EZ_BAR || queryNorm.contains("ez")
        val wantsUnilateral = exercise.isUnilateral || "single" in queryTokens || "one" in queryTokens

        var bestEntry: IndexedEntry? = null
        var bestScore = Double.NEGATIVE_INFINITY

        if (queryCoreTokens.isNotEmpty()) {
            for (item in entries) {
                if (item.entry.f.isEmpty()) continue

                val candCoreTokens = item.tokens.filterNot { it in EQUIPMENT_WORDS }.toSet()
                if (candCoreTokens.isEmpty()) continue

                val commonCore = queryCoreTokens.intersect(candCoreTokens)
                if (commonCore.isEmpty()) continue

                val precision = commonCore.size.toDouble() / candCoreTokens.size.toDouble()
                val recall = commonCore.size.toDouble() / queryCoreTokens.size.toDouble()
                val f1 = (2.0 * precision * recall) / (precision + recall).coerceAtLeast(0.001)

                var score = f1 * 100.0

                if (item.normName == queryNorm) {
                    score += 60.0
                } else if (item.normName.contains(queryNorm) || queryNorm.contains(item.normName)) {
                    score += 18.0
                }

                for (mod in MODIFIER_WORDS) {
                    val inQuery = mod in queryCoreTokens
                    val inCand = mod in candCoreTokens
                    if (inQuery && inCand) score += 8.0
                }
                if ("incline" in queryCoreTokens && "decline" in candCoreTokens) score -= 45.0
                if ("decline" in queryCoreTokens && "incline" in candCoreTokens) score -= 45.0
                if ("seated" in queryCoreTokens && "standing" in candCoreTokens) score -= 18.0
                if ("standing" in queryCoreTokens && "seated" in candCoreTokens) score -= 18.0
                if ("lying" in queryCoreTokens && "standing" in candCoreTokens) score -= 18.0
                if ("pulldown" in queryCoreTokens && "pushdown" in candCoreTokens) score -= 50.0
                if ("pushdown" in queryCoreTokens && "pulldown" in candCoreTokens) score -= 50.0

                val candUnilateral = "one" in candCoreTokens || "single" in candCoreTokens || "alternate" in candCoreTokens
                if (wantsUnilateral && candUnilateral) score += 14.0
                if (!wantsUnilateral && ("one" in candCoreTokens || "single" in candCoreTokens)) score -= 10.0

                val equipMatch = when {
                    wantsSmith && item.normName.contains("smith") -> 42.0
                    wantsSmith && (item.equipLower == "machine" || item.equipLower == "barbell") -> 20.0
                    wantsEz && (item.normName.contains("ez") || item.equipLower == "barbell") -> 26.0
                    item.equipLower in expectedEquip -> 34.0
                    item.equipLower.isEmpty() -> 0.0
                    else -> -22.0
                }
                score += equipMatch

                if (item.muscleLower in expectedMuscles) {
                    score += 26.0
                } else if (item.muscleLower.isNotEmpty() && exercise.muscleGroup != MuscleGroup.FULL_BODY &&
                    exercise.muscleGroup != MuscleGroup.CARDIO
                ) {
                    score -= 14.0
                }

                if (item.entry.f.size >= 3) {
                    score += 6.0
                }

                if (score > bestScore) {
                    bestScore = score
                    bestEntry = item
                }
            }
        }

        // Fallback so every exercise still gets a uniform Workout Guide illustration from the same theme
        if (bestEntry == null || bestScore < 55.0) {
            bestEntry = fallbackByMovementOrMuscle(entries, exercise, expectedMuscles, expectedEquip)
        }

        val chosen = bestEntry ?: return emptyList()
        return chosen.entry.f.map { relPath ->
            BASE_IMAGE_URL + relPath.trimStart('/')
        }
    }

    private fun fallbackByMovementOrMuscle(
        entries: List<IndexedEntry>,
        exercise: ExerciseEntity,
        expectedMuscles: Set<String>,
        expectedEquip: Set<String>
    ): IndexedEntry? {
        val movementKeywords = when (exercise.movementType) {
            MovementAnimationType.BENCH_PRESS -> listOf("bench press", "chest press", "pushup")
            MovementAnimationType.OVERHEAD_PRESS -> listOf("shoulder press", "overhead press")
            MovementAnimationType.SQUAT -> listOf("squat")
            MovementAnimationType.HINGE -> listOf("deadlift", "romanian deadlift", "back extension")
            MovementAnimationType.PULL_UP -> listOf("pullup", "lat pulldown")
            MovementAnimationType.ROW -> listOf("row")
            MovementAnimationType.CURL -> listOf("bicep curl", "curl")
            MovementAnimationType.TRICEP_EXT -> listOf("tricep extension", "pushdown")
            MovementAnimationType.LATERAL_RAISE -> listOf("lateral raise")
            MovementAnimationType.FLY -> listOf("chest fly", "fly")
            MovementAnimationType.LUNGE -> listOf("lunge", "split squat")
            MovementAnimationType.LEG_EXT_CURL -> listOf("leg extension", "leg curl")
            MovementAnimationType.CALF_RAISE -> listOf("calf raise")
            MovementAnimationType.HIP_THRUST -> listOf("hip thrust", "glute bridge")
            MovementAnimationType.CORE -> listOf("crunch", "plank")
            MovementAnimationType.CARDIO -> listOf("running", "jumping jack", "burpee")
            MovementAnimationType.GENERAL -> emptyList()
        }

        var bestFallback: IndexedEntry? = null
        var bestFallbackScore = Double.NEGATIVE_INFINITY

        for (item in entries) {
            if (item.entry.f.isEmpty()) continue
            var s = 0.0
            if (item.muscleLower in expectedMuscles) s += 40.0
            if (item.equipLower in expectedEquip) s += 20.0
            for ((idx, kw) in movementKeywords.withIndex()) {
                if (item.normName.contains(kw)) {
                    s += 35.0 - idx * 4.0
                    break
                }
            }
            if (s > bestFallbackScore) {
                bestFallbackScore = s
                bestFallback = item
            }
        }
        return bestFallback ?: entries.firstOrNull { it.entry.f.isNotEmpty() }
    }

    private fun canonicalize(raw: String): String {
        var s = raw.lowercase(Locale.US)
            .replace("-", " ")
            .replace("/", " ")
            .replace("(", " ")
            .replace(")", " ")
            .replace("'", "")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val replacements = listOf(
            "pull ups" to "pullups",
            "pull up" to "pullups",
            "chin ups" to "chinup",
            "chin up" to "chinup",
            "push ups" to "pushups",
            "push up" to "pushups",
            "sit ups" to "sit up",
            "skull crushers" to "skullcrusher",
            "skull crusher" to "skullcrusher",
            "pec deck" to "chest fly",
            "triceps" to "tricep",
            "biceps" to "bicep",
            "pulldowns" to "pulldown",
            "pushdowns" to "pushdown",
            "pressdowns" to "pushdown",
            "pressdown" to "pushdown",
            "raises" to "raise",
            "curls" to "curl",
            "rows" to "row",
            "flyes" to "fly",
            "flies" to "fly",
            "extensions" to "extension",
            "shrugs" to "shrug",
            "lunges" to "lunge",
            "squats" to "squat",
            "dips" to "dip",
            "crushes" to "crush",
            "crunches" to "crunch",
            "single arm" to "one arm",
            "single leg" to "single leg",
            "dumbbells" to "dumbbell",
            "ez bar" to "ez",
            "e z curl bar" to "ez",
            "e z" to "ez",
            "rdl" to "romanian deadlift",
            "ohp" to "overhead press",
            "shoulder press" to "shoulder press",
            "overhead press" to "shoulder press",
            "hyperextension" to "back extension",
            "calf raise" to "calf raise",
            "calf raises" to "calf raise",
            "lat pull down" to "lat pulldown",
            "tricep push down" to "tricep pushdown"
        )
        for ((from, to) in replacements) {
            s = s.replace(Regex("""\b${Regex.escape(from)}\b"""), to)
        }
        return s.replace(Regex("""\s+"""), " ").trim()
    }

    private fun tokenize(norm: String): Set<String> {
        return norm.split(' ')
            .asSequence()
            .map { it.trim() }
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }

    private fun expectedEquipments(equipment: Equipment): Set<String> = when (equipment) {
        Equipment.BARBELL -> setOf("barbell")
        Equipment.DUMBBELL -> setOf("dumbbell")
        Equipment.CABLE -> setOf("cable")
        Equipment.MACHINE -> setOf("machine")
        Equipment.SMITH_MACHINE -> setOf("machine", "barbell")
        Equipment.BODYWEIGHT -> setOf("bodyweight", "pull-up bar", "bench", "wall")
        Equipment.KETTLEBELL -> setOf("kettlebell")
        Equipment.EZ_BAR -> setOf("barbell")
        Equipment.BANDS -> setOf("resistance band")
        Equipment.PLATE -> setOf("plate", "barbell")
    }

    private fun expectedMuscles(muscle: MuscleGroup): Set<String> = when (muscle) {
        MuscleGroup.CHEST -> setOf("chest")
        MuscleGroup.BACK -> setOf("back", "lats", "upper back", "lower back", "posterior chain")
        MuscleGroup.SHOULDERS -> setOf("shoulders", "rear delts")
        MuscleGroup.BICEPS -> setOf("biceps")
        MuscleGroup.TRICEPS -> setOf("triceps")
        MuscleGroup.FOREARMS -> setOf("forearms")
        MuscleGroup.QUADS, MuscleGroup.LEGS -> setOf("quads", "legs", "adductors")
        MuscleGroup.HAMSTRINGS -> setOf("hamstrings", "posterior chain")
        MuscleGroup.GLUTES -> setOf("glutes", "hips")
        MuscleGroup.CALVES -> setOf("calves")
        MuscleGroup.CORE -> setOf("core")
        MuscleGroup.FULL_BODY -> setOf("quads", "hamstrings", "glutes", "shoulders", "back", "chest", "posterior chain")
        MuscleGroup.CARDIO -> setOf("legs", "quads", "calves", "core", "mobility")
    }
}
