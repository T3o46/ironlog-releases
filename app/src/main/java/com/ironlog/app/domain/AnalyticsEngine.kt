package com.ironlog.app.domain

import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.RoutineWithExercises
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.util.Formatters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class OverviewStats(
    val totalWorkouts: Int,
    val totalVolumeKg: Double,
    val totalSets: Int,
    val totalPrs: Int,
    val currentStreakWeeks: Int,
    val bestStreakWeeks: Int
)

data class ChartPoint(
    val label: String,
    val value: Float,
    val detail: String? = null,
    val timestampMillis: Long = 0L
)

enum class ChartTimeRange(val label: String) {
    ALL("All"),
    THREE_MONTHS("3M"),
    SIX_MONTHS("6M"),
    ONE_YEAR("1Y"),
    CUSTOM("Custom")
}

data class MuscleDistributionItem(
    val muscleGroup: MuscleGroup,
    val setCount: Int,
    val fraction: Float
)

enum class PrAchievementType(
    val displayName: String,
    val shortLabel: String
) {
    MAX_LOAD("Max Load", "Max Load"),
    EST_1RM("Est. 1RM", "1RM"),
    BEST_SET_VOLUME("Best Set Vol", "Set Vol"),
    SESSION_VOLUME("Session Vol", "Sess Vol")
}

data class WorkoutAchievements(
    val setAchievements: Map<Long, List<PrAchievementType>> = emptyMap(),
    val sessionAchievements: Map<Pair<Long, Long>, List<PrAchievementType>> = emptyMap(),
    val workoutAchievementCounts: Map<Long, Map<PrAchievementType, Int>> = emptyMap()
) {
    fun achievementsForSet(setId: Long): List<PrAchievementType> = setAchievements[setId].orEmpty()
    fun achievementsForSession(workoutId: Long, exerciseId: Long): List<PrAchievementType> =
        sessionAchievements[workoutId to exerciseId].orEmpty()
    fun countsForWorkout(workoutId: Long): Map<PrAchievementType, Int> =
        workoutAchievementCounts[workoutId].orEmpty()
    fun totalCountForWorkout(workoutId: Long): Int =
        workoutAchievementCounts[workoutId]?.values?.sum() ?: 0
}

data class ExercisePrRecord(
    val exercise: ExerciseEntity,
    val bestWeightKg: Double,
    val bestWeightReps: Int,
    val bestE1RmKg: Double,
    val bestSetVolumeKg: Double,
    val bestSetVolumeReps: Int = 0,
    val bestSetVolumeLoadKg: Double = 0.0,
    val bestSessionVolumeKg: Double = 0.0,
    val achievedAtMillis: Long
)

data class ExerciseHistorySession(
    val workoutId: Long,
    val workoutTitle: String,
    val gymName: String,
    val dateMillis: Long,
    val sets: List<WorkoutSetEntity>,
    val bestE1RmKg: Double,
    val maxWeightKg: Double,
    val totalVolumeKg: Double,
    val bestSetVolumeKg: Double = 0.0,
    val bestSetVolumeReps: Int = 0,
    val bestSetVolumeLoadKg: Double = 0.0,
    val effectiveBwLoadKg: Double = 0.0,
    val maxAddedWeightKg: Double = 0.0,
    val bestE1RmAddedWeightKg: Double = 0.0,
    val bestSetVolumeAddedWeightKg: Double = 0.0,
    val bodyweightKg: Double = 0.0
)

data class ExercisePrTargets(
    val hasHistory: Boolean = false,
    val bestLoadKg: Double = 0.0,
    val bestE1RmKg: Double = 0.0,
    val bestSetVolumeKg: Double = 0.0,
    val bestSessionVolumeKg: Double = 0.0
)

object AnalyticsEngine {

    const val LIVE_WORKOUT_ID = -1L
    private const val PR_EPSILON = 1e-4

    private val weekLabelFmt = DateTimeFormatter.ofPattern("M/d", Locale.US)

    fun isActivityLog(workout: WorkoutWithDetails): Boolean =
        workout.exercises.isEmpty() &&
            workout.workout.totalSets == 0 &&
            workout.workout.totalVolumeKg <= 0.0

    fun availableGyms(
        workouts: List<WorkoutWithDetails>,
        savedGyms: Collection<String> = emptyList()
    ): List<String> {
        val counts = linkedMapOf<String, Int>()
        val canonicalByLower = linkedMapOf<String, String>()

        for (w in workouts) {
            val g = w.workout.gymName.trim()
            if (g.isNotEmpty()) {
                val lower = g.lowercase(Locale.getDefault())
                val canon = canonicalByLower.getOrPut(lower) { g }
                counts[canon] = (counts[canon] ?: 0) + 1
            }
        }
        for (g in savedGyms) {
            val clean = g.trim()
            if (clean.isNotEmpty()) {
                val lower = clean.lowercase(Locale.getDefault())
                val canon = canonicalByLower.getOrPut(lower) { clean }
                counts.putIfAbsent(canon, 0)
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase(Locale.getDefault()) })
            .map { it.key }
    }

    fun filterWorkoutsByGym(
        workouts: List<WorkoutWithDetails>,
        selectedGym: String?
    ): List<WorkoutWithDetails> {
        if (selectedGym.isNullOrBlank()) return workouts
        return workouts.filter { it.workout.gymName.equals(selectedGym, ignoreCase = true) }
    }

    fun filterWorkoutsByGyms(
        workouts: List<WorkoutWithDetails>,
        selectedGyms: Set<String>
    ): List<WorkoutWithDetails> {
        if (selectedGyms.isEmpty()) return workouts
        return workouts.filter { w ->
            selectedGyms.any { g -> w.workout.gymName.equals(g, ignoreCase = true) }
        }
    }

    fun filterHistoryByGyms(
        history: List<ExerciseHistorySession>,
        selectedGyms: Set<String>
    ): List<ExerciseHistorySession> {
        if (selectedGyms.isEmpty()) return history
        return history.filter { s ->
            selectedGyms.any { g -> s.gymName.equals(g, ignoreCase = true) }
        }
    }

    fun toggleGymSelection(
        current: Set<String>,
        gym: String
    ): Set<String> {
        return if (current.any { it.equals(gym, ignoreCase = true) }) {
            current.filterNot { it.equals(gym, ignoreCase = true) }.toSet()
        } else {
            current + gym
        }
    }

    fun formatSelectedGymsLabel(
        selectedGyms: Set<String>,
        orderedGyms: List<String> = emptyList()
    ): String {
        if (selectedGyms.isEmpty()) return "All Gyms"
        val ordered = orderedGyms.filter { g -> selectedGyms.any { it.equals(g, ignoreCase = true) } }
        val remaining = selectedGyms.filter { g -> ordered.none { it.equals(g, ignoreCase = true) } }
        return (ordered + remaining).joinToString(", ")
    }

    private fun startOfWeek(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun effectiveLoadKg(
        addedWeightKg: Double,
        exercise: ExerciseEntity,
        userBodyweightKg: Double
    ): Double {
        return if (exercise.usesBodyweight) {
            (userBodyweightKg * exercise.bodyweightFactor) + addedWeightKg
        } else {
            addedWeightKg
        }
    }

    fun effectiveTotalReps(set: WorkoutSetEntity, exercise: ExerciseEntity): Int {
        return if (exercise.isUnilateral && set.leftReps != null && set.rightReps != null) {
            set.leftReps + set.rightReps
        } else {
            set.reps
        }
    }

    fun effectivePerSideReps(set: WorkoutSetEntity, exercise: ExerciseEntity): Int {
        return if (exercise.isUnilateral && set.leftReps != null && set.rightReps != null) {
            maxOf(set.leftReps, set.rightReps)
        } else {
            set.reps
        }
    }

    fun computeOverviewStats(workouts: List<WorkoutWithDetails>): OverviewStats {
        if (workouts.isEmpty()) {
            return OverviewStats(0, 0.0, 0, 0, 0, 0)
        }

        val today = LocalDate.now()
        val currentWeekStart = startOfWeek(today)

        var totalVol = 0.0
        var totalSets = 0
        var totalPrs = 0
        val activeWeeks = mutableSetOf<LocalDate>()

        workouts.forEach { detail ->
            val w = detail.workout
            totalVol += w.totalVolumeKg
            totalSets += w.totalSets
            totalPrs += w.prCount

            val workoutDate = Formatters.millisToLocalDate(w.startTimeMillis)
            activeWeeks.add(startOfWeek(workoutDate))
        }

        var currentStreak = 0
        var cursor = if (activeWeeks.contains(currentWeekStart)) {
            currentWeekStart
        } else {
            currentWeekStart.minusWeeks(1)
        }
        while (activeWeeks.contains(cursor)) {
            currentStreak++
            cursor = cursor.minusWeeks(1)
        }

        val sortedWeeks = activeWeeks.sorted()
        var bestStreak = 0
        var running = 0
        var prevWeek: LocalDate? = null
        for (wk in sortedWeeks) {
            if (prevWeek != null && prevWeek.plusWeeks(1) == wk) {
                running++
            } else {
                running = 1
            }
            if (running > bestStreak) bestStreak = running
            prevWeek = wk
        }

        return OverviewStats(
            totalWorkouts = workouts.size,
            totalVolumeKg = totalVol,
            totalSets = totalSets,
            totalPrs = totalPrs,
            currentStreakWeeks = currentStreak,
            bestStreakWeeks = bestStreak
        )
    }

    fun computeWeeklyVolumeSeries(
        workouts: List<WorkoutWithDetails>,
        weeksCount: Int = 8
    ): List<ChartPoint> {
        val currentWeek = startOfWeek(LocalDate.now())
        val weekBuckets = LinkedHashMap<LocalDate, Double>()
        for (i in (weeksCount - 1) downTo 0) {
            weekBuckets[currentWeek.minusWeeks(i.toLong())] = 0.0
        }

        workouts.forEach { detail ->
            val wk = startOfWeek(Formatters.millisToLocalDate(detail.workout.startTimeMillis))
            if (weekBuckets.containsKey(wk)) {
                weekBuckets[wk] = (weekBuckets[wk] ?: 0.0) + detail.workout.totalVolumeKg
            }
        }

        return weekBuckets.map { (wk, vol) ->
            ChartPoint(label = wk.format(weekLabelFmt), value = vol.toFloat())
        }
    }

    private fun resolveRoutineLabel(
        workout: WorkoutWithDetails,
        routineNameById: Map<Long, String>
    ): String {
        val fromId = workout.workout.routineId?.let { routineNameById[it] }?.takeIf { it.isNotBlank() }
        return (fromId ?: workout.workout.title).trim()
    }

    fun availableRoutineNames(
        workouts: List<WorkoutWithDetails>,
        routines: List<RoutineWithExercises> = emptyList()
    ): List<String> {
        val routineNameById = routines.associate { it.routine.id to it.routine.name.trim() }
        val counts = linkedMapOf<String, Int>()
        val canonicalByLower = linkedMapOf<String, String>()

        for (w in workouts) {
            if (isActivityLog(w)) continue
            val label = resolveRoutineLabel(w, routineNameById)
            if (label.isEmpty()) continue
            val lower = label.lowercase(Locale.getDefault())
            val canon = canonicalByLower.getOrPut(lower) { label }
            counts[canon] = (counts[canon] ?: 0) + 1
        }
        return counts.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { it.value }
                    .thenBy { it.key.lowercase(Locale.getDefault()) }
            )
            .map { it.key }
    }

    fun computeRoutineSessionVolumeSeries(
        workouts: List<WorkoutWithDetails>,
        routineName: String?,
        routines: List<RoutineWithExercises> = emptyList()
    ): List<ChartPoint> {
        val routineNameById = routines.associate { it.routine.id to it.routine.name.trim() }
        val target = routineName?.trim().orEmpty()
        return workouts
            .filter { w ->
                !isActivityLog(w) && if (target.isEmpty()) true
                else {
                    val resolved = resolveRoutineLabel(w, routineNameById)
                    resolved.equals(target, ignoreCase = true) ||
                        w.workout.title.trim().equals(target, ignoreCase = true)
                }
            }
            .sortedBy { it.workout.startTimeMillis }
            .map { w ->
                ChartPoint(
                    label = Formatters.formatShortDate(w.workout.startTimeMillis),
                    value = w.workout.totalVolumeKg.toFloat(),
                    timestampMillis = w.workout.startTimeMillis
                )
            }
    }

    fun filterChartIndicesByRange(
        points: List<ChartPoint>,
        range: ChartTimeRange,
        customStartDate: LocalDate? = null,
        customEndDate: LocalDate? = null,
        referenceDate: LocalDate = LocalDate.now()
    ): List<Int> {
        if (points.isEmpty() || range == ChartTimeRange.ALL) return points.indices.toList()
        if (range == ChartTimeRange.CUSTOM) {
            return points.indices.filter { idx ->
                val ts = points[idx].timestampMillis
                if (ts <= 0L) true
                else {
                    val date = Formatters.millisToLocalDate(ts)
                    val afterStart = customStartDate == null || !date.isBefore(customStartDate)
                    val beforeEnd = customEndDate == null || !date.isAfter(customEndDate)
                    afterStart && beforeEnd
                }
            }
        }
        val cutoff = when (range) {
            ChartTimeRange.THREE_MONTHS -> referenceDate.minusMonths(3)
            ChartTimeRange.SIX_MONTHS -> referenceDate.minusMonths(6)
            ChartTimeRange.ONE_YEAR -> referenceDate.minusYears(1)
            else -> return points.indices.toList()
        }
        return points.indices.filter { idx ->
            val ts = points[idx].timestampMillis
            ts <= 0L || !Formatters.millisToLocalDate(ts).isBefore(cutoff)
        }
    }

    fun computeWeeklyWorkoutCountSeries(
        workouts: List<WorkoutWithDetails>,
        weeksCount: Int = 8
    ): List<ChartPoint> {
        val currentWeek = startOfWeek(LocalDate.now())
        val weekBuckets = LinkedHashMap<LocalDate, Int>()
        for (i in (weeksCount - 1) downTo 0) {
            weekBuckets[currentWeek.minusWeeks(i.toLong())] = 0
        }

        workouts.forEach { detail ->
            val wk = startOfWeek(Formatters.millisToLocalDate(detail.workout.startTimeMillis))
            if (weekBuckets.containsKey(wk)) {
                weekBuckets[wk] = (weekBuckets[wk] ?: 0) + 1
            }
        }

        return weekBuckets.map { (wk, count) ->
            ChartPoint(label = wk.format(weekLabelFmt), value = count.toFloat())
        }
    }

    /**
     * Weighted 30-day muscle distribution using each exercise's ranked activation percentages.
     */
    fun computeMuscleDistribution(
        workouts: List<WorkoutWithDetails>,
        daysLookback: Int = 30
    ): List<MuscleDistributionItem> {
        return computeMuscleDistributionForCutoff(workouts, LocalDate.now().minusDays(daysLookback.toLong()))
    }

    fun computeWeeklyMuscleDistribution(
        workouts: List<WorkoutWithDetails>,
        referenceDate: LocalDate = LocalDate.now()
    ): List<MuscleDistributionItem> {
        return computeMuscleDistributionForCutoff(workouts, startOfWeek(referenceDate))
    }

    private fun computeMuscleDistributionForCutoff(
        workouts: List<WorkoutWithDetails>,
        cutoffDate: LocalDate
    ): List<MuscleDistributionItem> {
        val weighted = mutableMapOf<MuscleGroup, Double>()

        workouts.forEach { detail ->
            val date = Formatters.millisToLocalDate(detail.workout.startTimeMillis)
            if (!date.isBefore(cutoffDate)) {
                detail.exercises.forEach { exWithSets ->
                    val workingSets = exWithSets.sets.count { it.isCompleted && it.setType != SetType.WARMUP }
                    if (workingSets > 0) {
                        val ranks = exWithSets.exercise.effectiveMuscleRanks()
                        ranks.forEach { r ->
                            val contribution = workingSets * (r.activationPercent / 100.0)
                            weighted[r.muscleGroup] = (weighted[r.muscleGroup] ?: 0.0) + contribution
                        }
                    }
                }
            }
        }

        val total = weighted.values.sum().coerceAtLeast(1.0)
        return weighted.entries
            .sortedByDescending { it.value }
            .map { (group, score) ->
                MuscleDistributionItem(
                    muscleGroup = group,
                    setCount = score.roundToInt().coerceAtLeast(1),
                    fraction = (score / total).toFloat()
                )
            }
    }

    fun computeExercisePrRecords(
        workouts: List<WorkoutWithDetails>,
        userBodyweightKg: Double = 75.0
    ): List<ExercisePrRecord> {
        data class Accumulator(
            val exercise: ExerciseEntity,
            var bestWeightKg: Double = 0.0,
            var bestWeightReps: Int = 0,
            var bestE1RmKg: Double = 0.0,
            var bestSetVolKg: Double = 0.0,
            var bestSetVolReps: Int = 0,
            var bestSetVolLoadKg: Double = 0.0,
            var bestSessionVolKg: Double = 0.0,
            var achievedAt: Long = 0L
        )

        val map = mutableMapOf<Long, Accumulator>()

        workouts.forEach { detail ->
            val ts = detail.workout.startTimeMillis
            val workoutBw = detail.workout.bodyweightKg ?: userBodyweightKg
            val sessionVolByExercise = HashMap<Long, Double>()
            detail.exercises.forEach { ex ->
                val working = ex.sets.filter { it.isCompleted && it.setType != SetType.WARMUP }
                if (working.isEmpty()) return@forEach

                val acc = map.getOrPut(ex.exercise.id) { Accumulator(ex.exercise) }
                var exSessionVol = 0.0
                working.forEach { s ->
                    val load = effectiveLoadKg(s.weightKg, ex.exercise, workoutBw)
                    val perSideReps = effectivePerSideReps(s, ex.exercise)
                    val totalReps = effectiveTotalReps(s, ex.exercise)
                    if (load <= 0.0 || perSideReps <= 0) return@forEach

                    val e1rm = Formatters.estimateOneRepMax(load, perSideReps)
                    val vol = load * totalReps
                    exSessionVol += vol
                    if (load > acc.bestWeightKg || (load == acc.bestWeightKg && perSideReps > acc.bestWeightReps)) {
                        acc.bestWeightKg = load
                        acc.bestWeightReps = perSideReps
                        acc.achievedAt = ts
                    }
                    if (e1rm > acc.bestE1RmKg) {
                        acc.bestE1RmKg = e1rm
                        if (ts > acc.achievedAt) acc.achievedAt = ts
                    }
                    if (vol > acc.bestSetVolKg) {
                        acc.bestSetVolKg = vol
                        acc.bestSetVolReps = totalReps
                        acc.bestSetVolLoadKg = load
                    }
                }
                sessionVolByExercise[ex.exercise.id] = (sessionVolByExercise[ex.exercise.id] ?: 0.0) + exSessionVol
            }
            sessionVolByExercise.forEach { (exId, totalExSessionVol) ->
                val acc = map[exId] ?: return@forEach
                if (totalExSessionVol > acc.bestSessionVolKg) {
                    acc.bestSessionVolKg = totalExSessionVol
                }
            }
        }

        return map.values
            .filter { it.bestE1RmKg > 0.0 }
            .sortedByDescending { it.bestE1RmKg }
            .map {
                ExercisePrRecord(
                    exercise = it.exercise,
                    bestWeightKg = it.bestWeightKg,
                    bestWeightReps = it.bestWeightReps,
                    bestE1RmKg = it.bestE1RmKg,
                    bestSetVolumeKg = it.bestSetVolKg,
                    bestSetVolumeReps = it.bestSetVolReps,
                    bestSetVolumeLoadKg = it.bestSetVolLoadKg,
                    bestSessionVolumeKg = it.bestSessionVolKg,
                    achievedAtMillis = it.achievedAt
                )
            }
    }

    fun computeExerciseHistory(
        exerciseId: Long,
        workouts: List<WorkoutWithDetails>,
        userBodyweightKg: Double = 75.0
    ): List<ExerciseHistorySession> {
        return workouts.mapNotNull { detail ->
            val matching = detail.exercises.filter { it.workoutExercise.exerciseId == exerciseId }
            if (matching.isEmpty()) return@mapNotNull null

            val exEntity = matching.first().exercise
            val workoutBw = detail.workout.bodyweightKg ?: userBodyweightKg
            val sets = matching.flatMap { it.sets }
                .filter { it.isCompleted }
                .sortedBy { it.setIndex }
            if (sets.isEmpty()) return@mapNotNull null

            val working = sets.filter { it.setType != SetType.WARMUP }
            val evalSets = working.ifEmpty { sets }

            val effectiveBw = if (exEntity.usesBodyweight) workoutBw * exEntity.bodyweightFactor else 0.0
            val bestE1RmSet = evalSets.maxByOrNull { s ->
                Formatters.estimateOneRepMax(
                    effectiveLoadKg(s.weightKg, exEntity, workoutBw),
                    effectivePerSideReps(s, exEntity)
                )
            }
            val bestE1Rm = bestE1RmSet?.let { s ->
                Formatters.estimateOneRepMax(
                    effectiveLoadKg(s.weightKg, exEntity, workoutBw),
                    effectivePerSideReps(s, exEntity)
                )
            } ?: 0.0
            val maxWeightSet = evalSets.maxByOrNull { s ->
                effectiveLoadKg(s.weightKg, exEntity, workoutBw)
            }
            val maxWeight = maxWeightSet?.let { s ->
                effectiveLoadKg(s.weightKg, exEntity, workoutBw)
            } ?: 0.0
            val vol = evalSets.sumOf { s ->
                effectiveLoadKg(s.weightKg, exEntity, workoutBw) * effectiveTotalReps(s, exEntity)
            }
            val bestVolSet = evalSets.maxByOrNull { s ->
                effectiveLoadKg(s.weightKg, exEntity, workoutBw) * effectiveTotalReps(s, exEntity)
            }
            val bestSetLoad = bestVolSet?.let { effectiveLoadKg(it.weightKg, exEntity, workoutBw) } ?: 0.0
            val bestSetReps = bestVolSet?.let { effectiveTotalReps(it, exEntity) } ?: 0
            val bestSetVol = bestSetLoad * bestSetReps

            ExerciseHistorySession(
                workoutId = detail.workout.id,
                workoutTitle = detail.workout.title,
                gymName = detail.workout.gymName,
                dateMillis = detail.workout.startTimeMillis,
                sets = sets,
                bestE1RmKg = bestE1Rm,
                maxWeightKg = maxWeight,
                totalVolumeKg = vol,
                bestSetVolumeKg = bestSetVol,
                bestSetVolumeReps = bestSetReps,
                bestSetVolumeLoadKg = bestSetLoad,
                effectiveBwLoadKg = effectiveBw,
                maxAddedWeightKg = maxWeightSet?.weightKg ?: 0.0,
                bestE1RmAddedWeightKg = bestE1RmSet?.weightKg ?: 0.0,
                bestSetVolumeAddedWeightKg = bestVolSet?.weightKg ?: 0.0,
                bodyweightKg = workoutBw
            )
        }.sortedByDescending { it.dateMillis }
    }

    fun computeAchievements(
        workouts: List<WorkoutWithDetails>,
        userBodyweightKg: Double = 75.0
    ): WorkoutAchievements {
        if (workouts.isEmpty()) return WorkoutAchievements()

        val chronological = workouts.sortedWith(
            compareBy<WorkoutWithDetails> { it.workout.id == LIVE_WORKOUT_ID }
                .thenBy { it.workout.startTimeMillis }
                .thenBy { it.workout.id }
        )

        val setAchievements = HashMap<Long, List<PrAchievementType>>()
        val sessionAchievements = HashMap<Pair<Long, Long>, List<PrAchievementType>>()
        val workoutCounts = HashMap<Long, MutableMap<PrAchievementType, Int>>()

        val hasHistory = HashSet<Long>()
        val bestLoadByEx = HashMap<Long, Double>()
        val bestE1RmByEx = HashMap<Long, Double>()
        val bestSetVolByEx = HashMap<Long, Double>()
        val bestSessionVolByEx = HashMap<Long, Double>()

        for (detail in chronological) {
            val workoutId = detail.workout.id
            val workoutBw = detail.workout.bodyweightKg ?: userBodyweightKg
            val counts = workoutCounts.getOrPut(workoutId) { linkedMapOf() }

            val byExercise = detail.exercises
                .sortedBy { it.workoutExercise.orderIndex }
                .groupBy { it.exercise.id }

            for ((exId, entries) in byExercise) {
                val exEntity = entries.first().exercise
                val workingSets = entries.flatMap { it.sets }
                    .filter { it.isCompleted && it.setType != SetType.WARMUP }
                    .sortedBy { it.setIndex }
                if (workingSets.isEmpty()) continue

                val hadPrior = hasHistory.contains(exId)
                var bestLoad = bestLoadByEx[exId] ?: 0.0
                var bestE1Rm = bestE1RmByEx[exId] ?: 0.0
                var bestSetVol = bestSetVolByEx[exId] ?: 0.0
                val prevBestSessionVol = bestSessionVolByEx[exId] ?: 0.0

                var sessionVol = 0.0

                for (set in workingSets) {
                    val load = effectiveLoadKg(set.weightKg, exEntity, workoutBw)
                    val perSideReps = effectivePerSideReps(set, exEntity)
                    val totalReps = effectiveTotalReps(set, exEntity)
                    if (load <= 0.0 || perSideReps <= 0 || totalReps <= 0) continue

                    val e1rm = Formatters.estimateOneRepMax(load, perSideReps)
                    val setVol = load * totalReps
                    sessionVol += setVol

                    val earned = mutableListOf<PrAchievementType>()
                    if (load > bestLoad + PR_EPSILON) {
                        bestLoad = load
                        if (hadPrior) earned.add(PrAchievementType.MAX_LOAD)
                    }
                    if (e1rm > bestE1Rm + PR_EPSILON) {
                        bestE1Rm = e1rm
                        if (hadPrior) earned.add(PrAchievementType.EST_1RM)
                    }
                    if (setVol > bestSetVol + PR_EPSILON) {
                        bestSetVol = setVol
                        if (hadPrior) earned.add(PrAchievementType.BEST_SET_VOLUME)
                    }

                    if (earned.isNotEmpty()) {
                        setAchievements[set.id] = earned
                        earned.forEach { type ->
                            counts[type] = (counts[type] ?: 0) + 1
                        }
                    }
                }

                if (sessionVol > prevBestSessionVol + PR_EPSILON) {
                    bestSessionVolByEx[exId] = sessionVol
                    if (hadPrior) {
                        sessionAchievements[workoutId to exId] = listOf(PrAchievementType.SESSION_VOLUME)
                        counts[PrAchievementType.SESSION_VOLUME] = (counts[PrAchievementType.SESSION_VOLUME] ?: 0) + 1
                    }
                }

                if (sessionVol > 0.0) {
                    hasHistory.add(exId)
                    bestLoadByEx[exId] = bestLoad
                    bestE1RmByEx[exId] = bestE1Rm
                    bestSetVolByEx[exId] = bestSetVol
                }
            }
        }

        return WorkoutAchievements(
            setAchievements = setAchievements,
            sessionAchievements = sessionAchievements,
            workoutAchievementCounts = workoutCounts.filterValues { it.isNotEmpty() }
        )
    }

    fun computeExercisePrTargets(
        exerciseId: Long,
        workouts: List<WorkoutWithDetails>,
        userBodyweightKg: Double = 75.0
    ): ExercisePrTargets {
        var hasHistory = false
        var bestLoad = 0.0
        var bestE1Rm = 0.0
        var bestSetVol = 0.0
        var bestSessionVol = 0.0

        for (detail in workouts) {
            if (detail.workout.id == LIVE_WORKOUT_ID) continue
            val workoutBw = detail.workout.bodyweightKg ?: userBodyweightKg
            val matching = detail.exercises.filter { it.workoutExercise.exerciseId == exerciseId }
            if (matching.isEmpty()) continue

            val exEntity = matching.first().exercise
            val workingSets = matching.flatMap { it.sets }
                .filter { it.isCompleted && it.setType != SetType.WARMUP }
            if (workingSets.isEmpty()) continue

            hasHistory = true
            var sessionVol = 0.0
            for (set in workingSets) {
                val load = effectiveLoadKg(set.weightKg, exEntity, workoutBw)
                val perSideReps = effectivePerSideReps(set, exEntity)
                val totalReps = effectiveTotalReps(set, exEntity)
                if (load <= 0.0 || perSideReps <= 0 || totalReps <= 0) continue

                val e1rm = Formatters.estimateOneRepMax(load, perSideReps)
                val setVol = load * totalReps
                sessionVol += setVol
                if (load > bestLoad) bestLoad = load
                if (e1rm > bestE1Rm) bestE1Rm = e1rm
                if (setVol > bestSetVol) bestSetVol = setVol
            }
            if (sessionVol > bestSessionVol) bestSessionVol = sessionVol
        }

        return ExercisePrTargets(
            hasHistory = hasHistory,
            bestLoadKg = bestLoad,
            bestE1RmKg = bestE1Rm,
            bestSetVolumeKg = bestSetVol,
            bestSessionVolumeKg = bestSessionVol
        )
    }

    fun repsNeededForE1RmPr(loadKg: Double, bestE1RmKg: Double): Int? {
        if (loadKg <= 0.0 || bestE1RmKg <= 0.0) return null
        if (loadKg > bestE1RmKg + PR_EPSILON) return 1
        val raw = 30.0 * (bestE1RmKg / loadKg - 1.0)
        return (kotlin.math.floor(raw + 1e-6).toInt() + 1).takeIf { it in 1..30 }
    }

    fun repsNeededForSetVolPr(loadKg: Double, bestSetVolKg: Double): Int? {
        if (loadKg <= 0.0 || bestSetVolKg <= 0.0) return null
        val needed = kotlin.math.floor(bestSetVolKg / loadKg + 1e-6).toInt() + 1
        return needed.takeIf { it in 1..50 }
    }

    fun generateWarmupSets(workingWeightDisplay: Double, unit: WeightUnit): List<Pair<Double, Int>> {
        if (!workingWeightDisplay.isFinite() || workingWeightDisplay <= 0.0) return emptyList()
        val increment = when (unit) {
            WeightUnit.LBS -> when {
                workingWeightDisplay >= 90.0 -> 5.0
                workingWeightDisplay >= 30.0 -> 2.5
                else -> 1.0
            }
            WeightUnit.KG -> when {
                workingWeightDisplay >= 40.0 -> 2.5
                workingWeightDisplay >= 15.0 -> 1.25
                else -> 0.5
            }
        }
        val ramps = listOf(0.50 to 8, 0.70 to 5, 0.85 to 2)
        val seenWeights = LinkedHashSet<Double>()
        val result = mutableListOf<Pair<Double, Int>>()
        for ((pct, reps) in ramps) {
            val rounded = kotlin.math.round((workingWeightDisplay * pct) / increment) * increment
            if (rounded > 0.0 && rounded < workingWeightDisplay - 1e-4 && seenWeights.add(rounded)) {
                result.add(rounded to reps)
            }
        }
        return result
    }
}
