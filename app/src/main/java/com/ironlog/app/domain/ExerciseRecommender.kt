package com.ironlog.app.domain

import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup

data class RecentExerciseStat(
    val exerciseId: Long,
    val lastUsedMillis: Long,
    val sessionCount: Int
)

data class RecommendedExercise(
    val exercise: ExerciseEntity,
    val isRecent: Boolean,
    val isSimilarMuscle: Boolean,
    val score: Double,
    val reasonTag: String
)

object ExerciseRecommender {

    /**
     * Computes each performed exercise's most recent timestamp and session count from workout history.
     */
    fun computeRecentUsage(workouts: List<WorkoutWithDetails>): Map<Long, RecentExerciseStat> {
        if (workouts.isEmpty()) return emptyMap()
        val lastUsed = mutableMapOf<Long, Long>()
        val counts = mutableMapOf<Long, Int>()

        for (detail in workouts) {
            val ts = detail.workout.startTimeMillis
            val seenInWorkout = mutableSetOf<Long>()
            for (ex in detail.exercises) {
                val id = ex.workoutExercise.exerciseId
                val prev = lastUsed[id]
                if (prev == null || ts > prev) {
                    lastUsed[id] = ts
                }
                if (seenInWorkout.add(id)) {
                    counts[id] = (counts[id] ?: 0) + 1
                }
            }
        }

        return lastUsed.keys.associateWith { id ->
            RecentExerciseStat(
                exerciseId = id,
                lastUsedMillis = lastUsed[id] ?: 0L,
                sessionCount = counts[id] ?: 0
            )
        }
    }

    /**
     * Ranks recommended exercises prioritizing:
     * 1. Recent exercises targeting similar muscles (primary + ranked secondary overlap + movement type)
     * 2. Other exercises targeting similar muscles
     * 3. Recent exercises (when no muscle context is available or none match the current muscle filter)
     */
    fun recommend(
        candidates: List<ExerciseEntity>,
        recentUsage: Map<Long, RecentExerciseStat>,
        referenceExercise: ExerciseEntity? = null,
        contextExercises: List<ExerciseEntity> = emptyList(),
        excludeIds: Set<Long> = emptySet(),
        maxResults: Int = 8
    ): List<RecommendedExercise> {
        if (candidates.isEmpty() || maxResults <= 0) return emptyList()

        val eligible = candidates.filter { it.id !in excludeIds }
        if (eligible.isEmpty()) return emptyList()

        // Precompute recency ranks (0 = most recently performed)
        val recencyRankById: Map<Long, Int> = recentUsage.values
            .sortedWith(
                compareByDescending<RecentExerciseStat> { it.lastUsedMillis }
                    .thenByDescending { it.sessionCount }
            )
            .mapIndexed { index, stat -> stat.exerciseId to index }
            .toMap()

        fun recencyScore(exerciseId: Long): Double {
            val stat = recentUsage[exerciseId] ?: return 0.0
            val rank = recencyRankById[exerciseId] ?: 999
            val rankScore = 1.0 / (1.0 + rank * 0.10)
            val freqBonus = (stat.sessionCount.coerceAtMost(20) / 20.0) * 0.25
            return rankScore + freqBonus
        }

        val hasReference = referenceExercise != null
        val targetMuscles: Map<MuscleGroup, Double> = buildTargetMuscleProfile(referenceExercise, contextExercises)
        val targetMovements: Set<MovementAnimationType> = if (referenceExercise != null &&
            referenceExercise.movementType != MovementAnimationType.GENERAL
        ) {
            setOf(referenceExercise.movementType)
        } else {
            emptySet()
        }

        val hasMuscleContext = targetMuscles.isNotEmpty()

        val scored = eligible.mapNotNull { ex ->
            val isRecent = recentUsage.containsKey(ex.id)
            val recScore = if (isRecent) recencyScore(ex.id) else 0.0

            if (hasMuscleContext) {
                val sim = computeMuscleSimilarity(ex, targetMuscles, targetMovements)
                val isSimilar = sim.isSimilar

                when {
                    isRecent && isSimilar -> RecommendedExercise(
                        exercise = ex,
                        isRecent = true,
                        isSimilarMuscle = true,
                        score = 300.0 + sim.score * 45.0 + recScore * 40.0,
                        reasonTag = "Recent • Similar"
                    )
                    !isRecent && isSimilar -> RecommendedExercise(
                        exercise = ex,
                        isRecent = false,
                        isSimilarMuscle = true,
                        score = 150.0 + sim.score * 45.0,
                        reasonTag = "Similar"
                    )
                    else -> null
                }
            } else if (isRecent) {
                RecommendedExercise(
                    exercise = ex,
                    isRecent = true,
                    isSimilarMuscle = false,
                    score = 100.0 + recScore * 50.0,
                    reasonTag = "Recent"
                )
            } else {
                null
            }
        }

        // If muscle context produced no matches among the currently filtered candidates
        // (e.g. user filtered by a different muscle chip), fall back to recent exercises in this filter.
        val finalPool = if (scored.isEmpty() && !hasReference) {
            eligible.mapNotNull { ex ->
                if (!recentUsage.containsKey(ex.id)) return@mapNotNull null
                RecommendedExercise(
                    exercise = ex,
                    isRecent = true,
                    isSimilarMuscle = false,
                    score = 100.0 + recencyScore(ex.id) * 50.0,
                    reasonTag = "Recent"
                )
            }
        } else {
            scored
        }

        return finalPool
            .sortedWith(
                compareByDescending<RecommendedExercise> { it.score }
                    .thenBy { it.exercise.name.lowercase() }
            )
            .take(maxResults)
    }

    /**
     * Produces a lookup score map for sorting search results so recent & similar exercises float to top.
     */
    fun searchPriorityScores(
        candidates: List<ExerciseEntity>,
        recentUsage: Map<Long, RecentExerciseStat>,
        referenceExercise: ExerciseEntity? = null,
        contextExercises: List<ExerciseEntity> = emptyList()
    ): Map<Long, Double> {
        val recommended = recommend(
            candidates = candidates,
            recentUsage = recentUsage,
            referenceExercise = referenceExercise,
            contextExercises = contextExercises,
            excludeIds = emptySet(),
            maxResults = candidates.size.coerceAtLeast(1)
        )
        val map = HashMap<Long, Double>(recommended.size)
        for (r in recommended) {
            map[r.exercise.id] = r.score
        }
        // Still give a smaller boost to any recent exercise even if unrelated muscle
        for ((id, stat) in recentUsage) {
            if (!map.containsKey(id)) {
                map[id] = 20.0 + stat.sessionCount.coerceAtMost(20)
            }
        }
        return map
    }

    private fun buildTargetMuscleProfile(
        referenceExercise: ExerciseEntity?,
        contextExercises: List<ExerciseEntity>
    ): Map<MuscleGroup, Double> {
        val source = if (referenceExercise != null) listOf(referenceExercise) else contextExercises
        if (source.isEmpty()) return emptyMap()

        val weights = mutableMapOf<MuscleGroup, Double>()
        for (ex in source) {
            for (rank in ex.effectiveMuscleRanks()) {
                val w = (rank.activationPercent / 100.0).coerceIn(0.1, 1.0)
                val existing = weights[rank.muscleGroup] ?: 0.0
                if (w > existing) {
                    weights[rank.muscleGroup] = w
                }
            }
        }
        return weights
    }

    private data class SimilarityResult(val score: Double, val isSimilar: Boolean)

    private fun computeMuscleSimilarity(
        candidate: ExerciseEntity,
        targetMuscles: Map<MuscleGroup, Double>,
        targetMovements: Set<MovementAnimationType>
    ): SimilarityResult {
        val candRanks = candidate.effectiveMuscleRanks()
        val primaryTargetWeight = targetMuscles[candidate.muscleGroup] ?: legFamilyFallbackWeight(candidate.muscleGroup, targetMuscles)

        var overlap = 0.0
        for (r in candRanks) {
            val tw = targetMuscles[r.muscleGroup] ?: legFamilyFallbackWeight(r.muscleGroup, targetMuscles)
            if (tw > 0.0) {
                overlap += (r.activationPercent / 100.0) * tw
            }
        }

        val movementBonus = if (candidate.movementType in targetMovements) 0.55 else 0.0
        val primaryBonus = when {
            primaryTargetWeight >= 0.8 -> 1.3
            primaryTargetWeight > 0.0 -> 0.7 * primaryTargetWeight
            else -> 0.0
        }

        val total = primaryBonus + overlap * 0.6 + movementBonus
        val isSimilar = primaryTargetWeight >= 0.45 || overlap >= 0.45 || (movementBonus > 0.0 && overlap > 0.15)
        return SimilarityResult(score = total, isSimilar = isSimilar)
    }

    private fun legFamilyFallbackWeight(
        muscle: MuscleGroup,
        targetMuscles: Map<MuscleGroup, Double>
    ): Double {
        val legSubgroups = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES)
        return when {
            muscle == MuscleGroup.LEGS -> legSubgroups.maxOfOrNull { targetMuscles[it] ?: 0.0 }?.times(0.75) ?: 0.0
            muscle in legSubgroups -> (targetMuscles[MuscleGroup.LEGS] ?: 0.0) * 0.75
            else -> 0.0
        }
    }
}
