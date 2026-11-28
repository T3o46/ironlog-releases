package com.ironlog.app

import com.ironlog.app.data.backup.HevyCsvImporter
import com.ironlog.app.data.local.Converters
import com.ironlog.app.data.local.SeedData
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseWithSets
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.local.entity.WorkoutWithDetails
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.preferences.UserPreferences
import com.ironlog.app.domain.AnalyticsEngine
import com.ironlog.app.domain.ChartPoint
import com.ironlog.app.domain.ChartTimeRange
import com.ironlog.app.domain.PrAchievementType
import com.ironlog.app.util.ChartExporter
import com.ironlog.app.ui.viewmodel.ActiveExerciseUi
import com.ironlog.app.ui.viewmodel.ActiveSetUi
import com.ironlog.app.ui.viewmodel.ActiveWorkoutUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleRankAndVolumeTest {

    @Test
    fun muscleRankConverter_roundTrip() {
        val conv = Converters()
        val input = listOf(
            MuscleRank(MuscleGroup.CHEST, 1, 100),
            MuscleRank(MuscleGroup.TRICEPS, 2, 60),
            MuscleRank(MuscleGroup.SHOULDERS, 3, 45)
        )
        val encoded = conv.fromMuscleRanks(input)
        val decoded = conv.toMuscleRanks(encoded)
        assertEquals(input, decoded)
    }

    @Test
    fun bodyweightExercise_addsUserBodyweightToLoad() {
        val pullUp = ExerciseEntity(
            name = "Pull-Ups",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.BODYWEIGHT,
            usesBodyweight = true,
            bodyweightFactor = 1.0
        )
        val pushUp = ExerciseEntity(
            name = "Push-Ups",
            muscleGroup = MuscleGroup.CHEST,
            equipment = Equipment.BODYWEIGHT,
            usesBodyweight = true,
            bodyweightFactor = 0.65
        )
        assertEquals(80.0, AnalyticsEngine.effectiveLoadKg(0.0, pullUp, 80.0), 0.01)
        assertEquals(95.0, AnalyticsEngine.effectiveLoadKg(15.0, pullUp, 80.0), 0.01)
        assertEquals(52.0, AnalyticsEngine.effectiveLoadKg(0.0, pushUp, 80.0), 0.01)
    }

    @Test
    fun unilateralExercise_tracksTotalAndPerSideReps() {
        val row = ExerciseEntity(
            name = "Single-Arm Dumbbell Row",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.DUMBBELL,
            isUnilateral = true
        )
        val set = WorkoutSetEntity(
            workoutExerciseId = 1,
            setIndex = 1,
            weightKg = 30.0,
            reps = 20,
            leftReps = 10,
            rightReps = 12
        )
        assertEquals(22, AnalyticsEngine.effectiveTotalReps(set, row))
        assertEquals(12, AnalyticsEngine.effectivePerSideReps(set, row))
    }

    @Test
    fun seedLibrary_hasExpandedHevyCatalogWithMuscleRanks() {
        assertTrue(SeedData.defaultExercises.size >= 150)
        assertTrue(SeedData.defaultExercises.all { it.muscleRanks.isNotEmpty() })
        assertTrue(SeedData.defaultExercises.any { it.isUnilateral })
        assertTrue(SeedData.defaultExercises.any { it.usesBodyweight })
    }

    @Test
    fun unilateralMigration_moreThan4SetsPairsConsecutiveArms() {
        val raw8 = listOf(12, 11, 10, 10, 9, 8, 8, 7).mapIndexed { idx, reps ->
            WorkoutSetEntity(
                workoutExerciseId = 1,
                setIndex = idx + 1,
                weightKg = 20.0,
                reps = reps
            )
        }
        val migrated = HevyCsvImporter.normalizeUnilateralSets(raw8)
        assertEquals(4, migrated.size)
        assertEquals(12, migrated[0].leftReps)
        assertEquals(11, migrated[0].rightReps)
        assertEquals(23, migrated[0].reps)
        assertEquals(8, migrated[3].leftReps)
        assertEquals(7, migrated[3].rightReps)
        assertEquals(15, migrated[3].reps)
        // Idempotent when re-run
        assertEquals(migrated, HevyCsvImporter.normalizeUnilateralSets(migrated))
    }

    @Test
    fun unilateralMigration_4OrFewerSetsDuplicatesRepsToBothArms() {
        val raw4 = listOf(12, 10, 10, 8).mapIndexed { idx, reps ->
            WorkoutSetEntity(
                workoutExerciseId = 1,
                setIndex = idx + 1,
                weightKg = 15.0,
                reps = reps
            )
        }
        val migrated = HevyCsvImporter.normalizeUnilateralSets(raw4)
        assertEquals(4, migrated.size)
        assertEquals(12, migrated[0].leftReps)
        assertEquals(12, migrated[0].rightReps)
        assertEquals(24, migrated[0].reps)
        assertEquals(8, migrated[3].leftReps)
        assertEquals(8, migrated[3].rightReps)
        assertEquals(16, migrated[3].reps)
        // Idempotent when re-run
        assertEquals(migrated, HevyCsvImporter.normalizeUnilateralSets(migrated))
    }

    @Test
    fun backupExerciseIdsConverter_roundTrip() {
        val conv = Converters()
        val ids = listOf(12L, 45L, 7L)
        assertEquals(ids, conv.toLongList(conv.fromLongList(ids)))
        assertEquals(emptyList<Long>(), conv.toLongList(""))
    }

    @Test
    fun computeExerciseHistory_preservesPerWorkoutBodyweightWithFallback() {
        val pullUp = ExerciseEntity(
            id = 10L,
            name = "Pull-Ups",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.BODYWEIGHT,
            usesBodyweight = true,
            bodyweightFactor = 1.0
        )
        val w1 = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 1L,
                title = "Pull Day",
                startTimeMillis = 1_000_000L,
                endTimeMillis = 2_000_000L,
                bodyweightKg = 82.5
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 1L, workoutId = 1L, exerciseId = 10L, orderIndex = 0),
                    exercise = pullUp,
                    sets = listOf(WorkoutSetEntity(id = 1L, workoutExerciseId = 1L, setIndex = 1, weightKg = 0.0, reps = 10, isCompleted = true))
                )
            )
        )
        val w2 = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 2L,
                title = "Pull Day",
                startTimeMillis = 2_000_000L,
                endTimeMillis = 3_000_000L,
                bodyweightKg = null
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 2L, workoutId = 2L, exerciseId = 10L, orderIndex = 0),
                    exercise = pullUp,
                    sets = listOf(WorkoutSetEntity(id = 2L, workoutExerciseId = 2L, setIndex = 1, weightKg = 5.0, reps = 8, isCompleted = true))
                )
            )
        )

        val history = AnalyticsEngine.computeExerciseHistory(10L, listOf(w1, w2), userBodyweightKg = 78.0)
        assertEquals(2, history.size)
        // Sorted newest first
        assertEquals(78.0, history[0].bodyweightKg, 0.01)
        assertEquals(78.0, history[0].effectiveBwLoadKg, 0.01)
        assertEquals(5.0, history[0].maxAddedWeightKg, 0.01)
        assertEquals(83.0, history[0].maxWeightKg, 0.01)
        assertEquals(5.0, history[0].bestE1RmAddedWeightKg, 0.01)
        assertEquals(5.0, history[0].bestSetVolumeAddedWeightKg, 0.01)
        assertEquals(82.5, history[1].bodyweightKg, 0.01)
        assertEquals(0.0, history[1].maxAddedWeightKg, 0.01)
    }

    @Test
    fun activeWorkout_toLiveWorkoutWithDetails_includesCompletedSetsOnly() {
        val dbRow = ExerciseEntity(
            id = 25L,
            name = "Single-Arm Dumbbell Row",
            muscleGroup = MuscleGroup.BACK,
            equipment = Equipment.DUMBBELL,
            isUnilateral = true
        )
        val emptyState = ActiveWorkoutUiState(
            isActive = true,
            title = "Pull Day",
            gymName = "FitInn",
            bodyweightKg = 81.0,
            exercises = listOf(
                ActiveExerciseUi(
                    exercise = dbRow,
                    sets = listOf(ActiveSetUi(weightText = "50", leftRepsText = "10", rightRepsText = "10", isCompleted = false))
                )
            )
        )
        assertNull(emptyState.toLiveWorkoutWithDetails(WeightUnit.KG, 75.0))

        val liveState = emptyState.copy(
            exercises = listOf(
                ActiveExerciseUi(
                    exercise = dbRow,
                    sets = listOf(
                        ActiveSetUi(weightText = "50", leftRepsText = "10", rightRepsText = "12", isCompleted = true),
                        ActiveSetUi(weightText = "55", leftRepsText = "8", rightRepsText = "8", isCompleted = false)
                    )
                )
            )
        )
        val liveWorkout = liveState.toLiveWorkoutWithDetails(WeightUnit.LBS, 75.0)
        assertNotNull(liveWorkout)
        assertEquals(AnalyticsEngine.LIVE_WORKOUT_ID, liveWorkout!!.workout.id)
        assertEquals("FitInn", liveWorkout.workout.gymName)
        assertEquals(81.0, liveWorkout.workout.bodyweightKg!!, 0.01)
        assertEquals(1, liveWorkout.exercises.single().sets.size)
        val loggedSet = liveWorkout.exercises.single().sets.single()
        assertEquals(22.68, loggedSet.weightKg, 0.05)
        assertEquals(22, loggedSet.reps)
        assertEquals(10, loggedSet.leftReps)
        assertEquals(12, loggedSet.rightReps)

        val history = AnalyticsEngine.computeExerciseHistory(25L, listOf(liveWorkout), 75.0)
        assertEquals(1, history.size)
        assertEquals(AnalyticsEngine.LIVE_WORKOUT_ID, history[0].workoutId)
    }

    @Test
    fun computeExerciseHistory_tracksBestSetVolumeSeparatelyFromSessionVolume() {
        val bench = ExerciseEntity(
            id = 30L,
            name = "Bench Press",
            muscleGroup = MuscleGroup.CHEST,
            equipment = Equipment.BARBELL
        )
        val workout = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 5L,
                title = "Push Day",
                startTimeMillis = 5_000_000L,
                endTimeMillis = 6_000_000L
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 5L, workoutId = 5L, exerciseId = 30L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(
                            id = 1L,
                            workoutExerciseId = 5L,
                            setIndex = 1,
                            setType = com.ironlog.app.data.model.SetType.WARMUP,
                            weightKg = 40.0,
                            reps = 15,
                            isCompleted = true
                        ),
                        WorkoutSetEntity(id = 2L, workoutExerciseId = 5L, setIndex = 2, weightKg = 80.0, reps = 10, isCompleted = true),
                        WorkoutSetEntity(id = 3L, workoutExerciseId = 5L, setIndex = 3, weightKg = 85.0, reps = 8, isCompleted = true),
                        WorkoutSetEntity(id = 4L, workoutExerciseId = 5L, setIndex = 4, weightKg = 75.0, reps = 12, isCompleted = true)
                    )
                )
            )
        )

        val history = AnalyticsEngine.computeExerciseHistory(30L, listOf(workout), 75.0)
        assertEquals(1, history.size)
        assertEquals(900.0, history.single().bestSetVolumeKg, 0.01)
        assertEquals(12, history.single().bestSetVolumeReps)
        assertEquals(75.0, history.single().bestSetVolumeLoadKg, 0.01)
        assertEquals(2380.0, history.single().totalVolumeKg, 0.01)
    }

    @Test
    fun computeAchievements_awardsAllFourGraphPrTypes() {
        val bench = ExerciseEntity(
            id = 40L,
            name = "Bench Press",
            muscleGroup = MuscleGroup.CHEST,
            equipment = Equipment.BARBELL
        )
        val w1 = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 10L,
                title = "Baseline Push",
                startTimeMillis = 1_000_000L,
                endTimeMillis = 2_000_000L
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 10L, workoutId = 10L, exerciseId = 40L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(id = 101L, workoutExerciseId = 10L, setIndex = 1, weightKg = 80.0, reps = 10, isCompleted = true)
                    )
                )
            )
        )
        val w2 = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 11L,
                title = "PR Push",
                startTimeMillis = 2_000_000L,
                endTimeMillis = 3_000_000L
            ),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 11L, workoutId = 11L, exerciseId = 40L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        // Max Load PR: 90 > 80 (e1RM 105 < 106.67, setVol 450 < 800)
                        WorkoutSetEntity(id = 201L, workoutExerciseId = 11L, setIndex = 1, weightKg = 90.0, reps = 5, isCompleted = true),
                        // Est. 1RM + Best Set Vol PR: 85 * 10 (e1RM 113.33 > 106.67, setVol 850 > 800, load 85 < 90)
                        WorkoutSetEntity(id = 202L, workoutExerciseId = 11L, setIndex = 2, weightKg = 85.0, reps = 10, isCompleted = true)
                    )
                )
            )
        )

        val achievements = AnalyticsEngine.computeAchievements(listOf(w2, w1), 75.0)
        assertEquals(emptyMap<PrAchievementType, Int>(), achievements.countsForWorkout(10L))
        assertEquals(listOf(PrAchievementType.MAX_LOAD), achievements.achievementsForSet(201L))
        assertEquals(
            listOf(PrAchievementType.EST_1RM, PrAchievementType.BEST_SET_VOLUME),
            achievements.achievementsForSet(202L)
        )
        assertEquals(listOf(PrAchievementType.SESSION_VOLUME), achievements.achievementsForSession(11L, 40L))
        assertEquals(
            mapOf(
                PrAchievementType.MAX_LOAD to 1,
                PrAchievementType.EST_1RM to 1,
                PrAchievementType.BEST_SET_VOLUME to 1,
                PrAchievementType.SESSION_VOLUME to 1
            ),
            achievements.countsForWorkout(11L)
        )

        val prs = AnalyticsEngine.computeExercisePrRecords(listOf(w1, w2), 75.0)
        assertEquals(1300.0, prs.single().bestSessionVolumeKg, 0.01)
        assertEquals(10, prs.single().bestSetVolumeReps)
        assertEquals(85.0, prs.single().bestSetVolumeLoadKg, 0.01)
    }

    @Test
    fun computeRoutineSessionVolumeSeries_filtersByRoutineAndOrdersChronologically() {
        val pushNew = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 1L,
                title = "Push",
                startTimeMillis = 3_000_000L,
                endTimeMillis = 4_000_000L,
                totalVolumeKg = 6200.0
            ),
            exercises = emptyList()
        )
        val pull = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 2L,
                title = "Pull",
                startTimeMillis = 2_000_000L,
                endTimeMillis = 3_000_000L,
                totalVolumeKg = 4800.0
            ),
            exercises = emptyList()
        )
        val pushOld = WorkoutWithDetails(
            workout = WorkoutEntity(
                id = 3L,
                title = "Push",
                startTimeMillis = 1_000_000L,
                endTimeMillis = 2_000_000L,
                totalVolumeKg = 5000.0
            ),
            exercises = emptyList()
        )

        val workouts = listOf(pushNew, pull, pushOld)
        assertEquals(listOf("Push", "Pull"), AnalyticsEngine.availableRoutineNames(workouts))

        val pushSeries = AnalyticsEngine.computeRoutineSessionVolumeSeries(workouts, "Push")
        assertEquals(listOf(5000f, 6200f), pushSeries.map { it.value })

        val pullSeries = AnalyticsEngine.computeRoutineSessionVolumeSeries(workouts, "Pull")
        assertEquals(listOf(4800f), pullSeries.map { it.value })
    }

    @Test
    fun generateWarmupSets_rampsAndDeduplicates() {
        val warmups100 = AnalyticsEngine.generateWarmupSets(100.0, WeightUnit.KG)
        assertEquals(listOf(50.0 to 8, 70.0 to 5, 85.0 to 2), warmups100)

        val warmups10 = AnalyticsEngine.generateWarmupSets(10.0, WeightUnit.KG)
        assertTrue(warmups10.all { (w, _) -> w > 0.0 && w < 10.0 })
        assertEquals(warmups10.map { it.first }.distinct().size, warmups10.size)

        assertTrue(AnalyticsEngine.generateWarmupSets(0.0, WeightUnit.KG).isEmpty())
    }

    @Test
    fun prTargetsAndRepsNeeded_computesExactTargets() {
        val bench = ExerciseEntity(id = 50L, name = "Bench Press", muscleGroup = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
        val w = WorkoutWithDetails(
            workout = WorkoutEntity(id = 20L, title = "Push", startTimeMillis = 1_000_000L, endTimeMillis = 2_000_000L),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 20L, workoutId = 20L, exerciseId = 50L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(id = 1L, workoutExerciseId = 20L, setIndex = 1, weightKg = 80.0, reps = 10, isCompleted = true)
                    )
                )
            )
        )
        val targets = AnalyticsEngine.computeExercisePrTargets(50L, listOf(w), 75.0)
        assertTrue(targets.hasHistory)
        assertEquals(80.0, targets.bestLoadKg, 0.01)
        assertEquals(800.0, targets.bestSetVolumeKg, 0.01)
        assertEquals(800.0, targets.bestSessionVolumeKg, 0.01)
        // At 80 kg, e1RM PR (> 80 * 1.3333) needs 11 reps; Set Vol PR (> 800) needs 11 reps
        assertEquals(11, AnalyticsEngine.repsNeededForE1RmPr(80.0, targets.bestE1RmKg))
        assertEquals(11, AnalyticsEngine.repsNeededForSetVolPr(80.0, targets.bestSetVolumeKg))
    }

    @Test
    fun computeWeeklyMuscleDistribution_excludesOlderWeeks() {
        val bench = ExerciseEntity(id = 60L, name = "Bench Press", muscleGroup = MuscleGroup.CHEST, equipment = Equipment.BARBELL)
        val now = System.currentTimeMillis()
        val fourteenDaysAgo = now - 14L * 24L * 60L * 60L * 1000L

        val recent = WorkoutWithDetails(
            workout = WorkoutEntity(id = 30L, title = "Push", startTimeMillis = now, endTimeMillis = now + 1000),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 30L, workoutId = 30L, exerciseId = 60L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(id = 1L, workoutExerciseId = 30L, setIndex = 1, weightKg = 80.0, reps = 8, isCompleted = true),
                        WorkoutSetEntity(id = 2L, workoutExerciseId = 30L, setIndex = 2, weightKg = 80.0, reps = 8, isCompleted = true)
                    )
                )
            )
        )
        val old = WorkoutWithDetails(
            workout = WorkoutEntity(id = 31L, title = "Old Push", startTimeMillis = fourteenDaysAgo, endTimeMillis = fourteenDaysAgo + 1000),
            exercises = listOf(
                WorkoutExerciseWithSets(
                    workoutExercise = WorkoutExerciseEntity(id = 31L, workoutId = 31L, exerciseId = 60L, orderIndex = 0),
                    exercise = bench,
                    sets = listOf(
                        WorkoutSetEntity(id = 3L, workoutExerciseId = 31L, setIndex = 1, weightKg = 80.0, reps = 8, isCompleted = true),
                        WorkoutSetEntity(id = 4L, workoutExerciseId = 31L, setIndex = 2, weightKg = 80.0, reps = 8, isCompleted = true),
                        WorkoutSetEntity(id = 5L, workoutExerciseId = 31L, setIndex = 3, weightKg = 80.0, reps = 8, isCompleted = true)
                    )
                )
            )
        )

        val dist = AnalyticsEngine.computeWeeklyMuscleDistribution(listOf(recent, old))
        assertEquals(1, dist.size)
        assertEquals(MuscleGroup.CHEST, dist.single().muscleGroup)
        assertEquals(2, dist.single().setCount)
    }

    @Test
    fun pinnedNotes_supportsGymSpecificAndFallback() {
        val prefs = UserPreferences(
            pinnedExerciseNotes = mapOf(
                UserPreferences.pinnedNoteKey(7L, "") to "General cue",
                UserPreferences.pinnedNoteKey(7L, "FitInn") to "Seat 4, pin 2"
            )
        )
        assertEquals("Seat 4, pin 2", prefs.pinnedNoteFor(7L, "fitinn"))
        assertEquals("General cue", prefs.pinnedNoteFor(7L, "Home Gym"))
        assertEquals("", prefs.exactPinnedNoteFor(7L, "Home Gym"))
    }

    @Test
    fun filterChartIndicesByRange_filtersPresetsAndCustomDates() {
        val zone = java.time.ZoneId.systemDefault()
        fun ts(date: java.time.LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

        val ref = java.time.LocalDate.of(2026, 11, 28)
        val points = listOf(
            ChartPoint("1y+ ago", 50f, timestampMillis = ts(ref.minusMonths(15))),
            ChartPoint("8m ago", 60f, timestampMillis = ts(ref.minusMonths(8))),
            ChartPoint("4m ago", 70f, timestampMillis = ts(ref.minusMonths(4))),
            ChartPoint("1m ago", 80f, timestampMillis = ts(ref.minusMonths(1)))
        )

        assertEquals(
            listOf(0, 1, 2, 3),
            AnalyticsEngine.filterChartIndicesByRange(points, ChartTimeRange.ALL, referenceDate = ref)
        )
        assertEquals(
            listOf(3),
            AnalyticsEngine.filterChartIndicesByRange(points, ChartTimeRange.THREE_MONTHS, referenceDate = ref)
        )
        assertEquals(
            listOf(2, 3),
            AnalyticsEngine.filterChartIndicesByRange(points, ChartTimeRange.SIX_MONTHS, referenceDate = ref)
        )
        assertEquals(
            listOf(1, 2, 3),
            AnalyticsEngine.filterChartIndicesByRange(points, ChartTimeRange.ONE_YEAR, referenceDate = ref)
        )
        assertEquals(
            listOf(1, 2),
            AnalyticsEngine.filterChartIndicesByRange(
                points,
                ChartTimeRange.CUSTOM,
                customStartDate = ref.minusMonths(9),
                customEndDate = ref.minusMonths(3),
                referenceDate = ref
            )
        )
    }

    @Test
    fun chartExporter_sanitizeFileNameRemovesUnsafeChars() {
        assertEquals(
            "Pull-Ups_Max_Load",
            ChartExporter.sanitizeFileName("Pull-Ups • Max Load")
        )
    }
}
