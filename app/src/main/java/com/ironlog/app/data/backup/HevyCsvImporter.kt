package com.ironlog.app.data.backup

import androidx.room.withTransaction
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.local.entity.ExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutEntity
import com.ironlog.app.data.local.entity.WorkoutExerciseEntity
import com.ironlog.app.data.local.entity.WorkoutSetEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.data.model.SetType
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.util.ExerciseNameCleaner
import com.ironlog.app.util.Formatters
import com.ironlog.app.util.GymTitleParser
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

data class HevyImportSummary(
    val importedWorkouts: Int,
    val skippedDuplicates: Int,
    val importedSets: Int,
    val createdExercises: Int
)

data class ParsedHevyRow(
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val workoutNotes: String,
    val exerciseTitle: String,
    val exerciseNotes: String,
    val setType: SetType,
    val weightKg: Double,
    val reps: Int,
    val leftReps: Int? = null,
    val rightReps: Int? = null,
    val rpe: Float?
)

class HevyCsvImporter(private val db: IronLogDatabase) {

    suspend fun importCsv(
        csvText: String,
        userBodyweightKg: Double = 75.0,
        knownGyms: Collection<String> = emptyList(),
        extractGymsFromTitles: Boolean = false,
        defaultGymName: String = ""
    ): Result<HevyImportSummary> {
        return runCatching {
            val rows = parseCsvRows(csvText)
            if (rows.isEmpty()) {
                throw IllegalArgumentException("No workout rows found in CSV file.")
            }

            data class WorkoutKey(val title: String, val startMillis: Long)

            val groupedWorkouts = LinkedHashMap<WorkoutKey, MutableList<ParsedHevyRow>>()
            for (row in rows) {
                val key = WorkoutKey(row.title, row.startTimeMillis)
                groupedWorkouts.getOrPut(key) { mutableListOf() }.add(row)
            }

            val chronologicalWorkouts = groupedWorkouts.entries
                .sortedBy { it.key.startMillis }

            var importedWorkouts = 0
            var skippedDuplicates = 0
            var importedSets = 0
            var createdExercises = 0

            db.withTransaction {
                val exerciseDao = db.exerciseDao()
                val workoutDao = db.workoutDao()
                val allMeasurements = db.bodyMeasurementDao().getAll()

                val existingWorkouts = workoutDao.getAllWorkouts()
                val existingKeys = existingWorkouts.map {
                    WorkoutKey(it.title.trim().lowercase(Locale.US), it.startTimeMillis)
                }.toMutableSet()

                val allExercises = exerciseDao.getAll().toMutableList()
                val nameLookup = HashMap<String, ExerciseEntity>()
                allExercises.forEach { ex ->
                    val norm = normalizeExerciseName(ex.name)
                    nameLookup["$norm|${ex.equipment.name}"] = ex
                    nameLookup.putIfAbsent(norm, ex)
                }

                val bestWeightByEx = HashMap<Long, Double>()
                val bestE1RmByEx = HashMap<Long, Double>()
                val hasHistoryByEx = HashSet<Long>()

                for (ex in allExercises) {
                    val hist = workoutDao.getAllCompletedSetsForExercise(ex.id)
                    if (hist.isNotEmpty()) {
                        val bwAdd = if (ex.usesBodyweight) userBodyweightKg * ex.bodyweightFactor else 0.0
                        hasHistoryByEx.add(ex.id)
                        bestWeightByEx[ex.id] = hist.maxOfOrNull { it.weightKg + bwAdd } ?: 0.0
                        bestE1RmByEx[ex.id] = hist.maxOfOrNull { s ->
                            val perSide = if (ex.isUnilateral && s.leftReps != null && s.rightReps != null) {
                                maxOf(s.leftReps, s.rightReps)
                            } else s.reps
                            Formatters.estimateOneRepMax(s.weightKg + bwAdd, perSide)
                        } ?: 0.0
                    }
                }

                for ((key, workoutRows) in chronologicalWorkouts) {
                    val dedupKey = WorkoutKey(key.title.trim().lowercase(Locale.US), key.startMillis)
                    if (existingKeys.contains(dedupKey)) {
                        skippedDuplicates++
                        continue
                    }

                    val first = workoutRows.first()
                    val workoutBwKg = HevyMeasurementsImporter.resolveBodyweightForTimestamp(
                        first.startTimeMillis,
                        allMeasurements,
                        userBodyweightKg
                    )
                    val endMillis = workoutRows.maxOf { it.endTimeMillis }
                        .coerceAtLeast(first.startTimeMillis)
                    val workoutNotes = workoutRows.firstOrNull { it.workoutNotes.isNotBlank() }?.workoutNotes.orEmpty()

                    val exercisesGrouped = LinkedHashMap<String, MutableList<ParsedHevyRow>>()
                    for (r in workoutRows) {
                        exercisesGrouped.getOrPut(r.exerciseTitle) { mutableListOf() }.add(r)
                    }

                    var totalVolumeKg = 0.0
                    var totalSets = 0
                    var totalPrs = 0

                    data class PreparedEx(
                        val exerciseId: Long,
                        val notes: String,
                        val sets: List<Pair<ParsedHevyRow, Boolean>>
                    )

                    val preparedExercises = mutableListOf<PreparedEx>()

                    for ((exTitle, rawExRows) in exercisesGrouped) {
                        val exercise = resolveOrCreateExercise(exTitle, nameLookup) { newEntity ->
                            val newId = exerciseDao.insert(newEntity)
                            val saved = newEntity.copy(id = newId)
                            val norm = normalizeExerciseName(saved.name)
                            nameLookup["$norm|${saved.equipment.name}"] = saved
                            nameLookup.putIfAbsent(norm, saved)
                            createdExercises++
                            saved
                        }

                        // Apply unilateral pairing (> 4 sets => separate arms paired; <= 4 => both arms equal)
                        val exRows = if (exercise.isUnilateral) {
                            normalizeUnilateralParsedRows(rawExRows)
                        } else {
                            rawExRows
                        }

                        val hadPriorHistory = hasHistoryByEx.contains(exercise.id)
                        var bestW = bestWeightByEx[exercise.id] ?: 0.0
                        var best1Rm = bestE1RmByEx[exercise.id] ?: 0.0
                        val bwAddition = if (exercise.usesBodyweight) {
                            workoutBwKg * exercise.bodyweightFactor
                        } else 0.0

                        val taggedSets = exRows.map { r ->
                            val effectiveLoad = r.weightKg + bwAddition
                            val totalReps = if (exercise.isUnilateral && r.leftReps != null && r.rightReps != null) {
                                r.leftReps + r.rightReps
                            } else r.reps
                            val perSideReps = if (exercise.isUnilateral && r.leftReps != null && r.rightReps != null) {
                                maxOf(r.leftReps, r.rightReps)
                            } else r.reps

                            if (r.setType != SetType.WARMUP) {
                                totalVolumeKg += effectiveLoad * totalReps
                            }
                            totalSets++
                            importedSets++

                            val e1rm = Formatters.estimateOneRepMax(effectiveLoad, perSideReps)
                            val isPr = hadPriorHistory &&
                                r.setType != SetType.WARMUP &&
                                effectiveLoad > 0.0 &&
                                perSideReps > 0 &&
                                (effectiveLoad > bestW || e1rm > best1Rm)

                            if (isPr) totalPrs++
                            if (r.setType != SetType.WARMUP && effectiveLoad > bestW) bestW = effectiveLoad
                            if (r.setType != SetType.WARMUP && e1rm > best1Rm) best1Rm = e1rm
                            r.copy(reps = totalReps) to isPr
                        }

                        hasHistoryByEx.add(exercise.id)
                        bestWeightByEx[exercise.id] = bestW
                        bestE1RmByEx[exercise.id] = best1Rm

                        val exNotes = exRows.firstOrNull { it.exerciseNotes.isNotBlank() }?.exerciseNotes.orEmpty()
                        preparedExercises.add(PreparedEx(exercise.id, exNotes, taggedSets))
                    }

                    val (cleanWorkoutTitle, detectedGym) = resolveWorkoutTitleAndGym(
                        rawTitle = key.title,
                        knownGyms = knownGyms,
                        extractGymsFromTitles = extractGymsFromTitles,
                        defaultGymName = defaultGymName
                    )
                    val workoutId = workoutDao.insertWorkout(
                        WorkoutEntity(
                            title = cleanWorkoutTitle,
                            routineId = null,
                            startTimeMillis = first.startTimeMillis,
                            endTimeMillis = endMillis,
                            notes = workoutNotes,
                            gymName = detectedGym,
                            bodyweightKg = workoutBwKg,
                            totalVolumeKg = totalVolumeKg,
                            totalSets = totalSets,
                            prCount = totalPrs
                        )
                    )

                    preparedExercises.forEachIndexed { exIdx, item ->
                        val weId = workoutDao.insertWorkoutExercise(
                            WorkoutExerciseEntity(
                                workoutId = workoutId,
                                exerciseId = item.exerciseId,
                                orderIndex = exIdx,
                                restSeconds = 90,
                                notes = item.notes
                            )
                        )
                        val setEntities = item.sets.mapIndexed { sIdx, (row, isPr) ->
                            WorkoutSetEntity(
                                workoutExerciseId = weId,
                                setIndex = sIdx + 1,
                                setType = row.setType,
                                weightKg = row.weightKg,
                                reps = row.reps,
                                leftReps = row.leftReps,
                                rightReps = row.rightReps,
                                rpe = row.rpe,
                                isCompleted = true,
                                isPr = isPr
                            )
                        }
                        workoutDao.insertWorkoutSets(setEntities)
                    }

                    existingKeys.add(dedupKey)
                    importedWorkouts++
                }
            }

            HevyImportSummary(
                importedWorkouts = importedWorkouts,
                skippedDuplicates = skippedDuplicates,
                importedSets = importedSets,
                createdExercises = createdExercises
            )
        }
    }

    private suspend fun resolveOrCreateExercise(
        rawTitle: String,
        lookup: Map<String, ExerciseEntity>,
        create: suspend (ExerciseEntity) -> ExerciseEntity
    ): ExerciseEntity {
        val rawClean = rawTitle.trim().ifBlank { "Unknown Exercise" }
        val inferredEquip = inferEquipment(rawClean)
        val strippedTitle = ExerciseNameCleaner.stripEquipmentSuffix(rawClean)
        val normalizedRaw = normalizeExerciseName(rawClean)
        val normalizedStripped = normalizeExerciseName(strippedTitle)

        lookup["$normalizedStripped|${inferredEquip.name}"]?.let { return it }
        lookup[normalizedRaw]?.let { return it }

        val aliasTarget = HEVY_ALIASES[normalizedRaw] ?: HEVY_ALIASES[normalizedStripped]
        if (aliasTarget != null) {
            val aliasStripped = normalizeExerciseName(ExerciseNameCleaner.stripEquipmentSuffix(aliasTarget))
            val aliasEquip = inferEquipment(aliasTarget)
            lookup["$aliasStripped|${aliasEquip.name}"]?.let { return it }
            lookup[aliasStripped]?.let { return it }
            lookup[normalizeExerciseName(aliasTarget)]?.let { return it }
        }

        // Only match by name-alone when the raw title didn't explicitly name a different equipment
        val hasExplicitEquip = strippedTitle != rawClean
        if (!hasExplicitEquip) {
            lookup[normalizedStripped]?.let { return it }
        }

        val muscle = inferMuscleGroup(rawClean)
        val usesBw = inferUsesBodyweight(rawClean, inferredEquip)
        val bwFactor = if (usesBw) inferBodyweightFactor(rawClean) else 0.0
        val unilateral = inferIsUnilateral(rawClean)
        val movement = inferMovementType(rawClean, muscle)

        val entity = ExerciseEntity(
            name = strippedTitle,
            muscleGroup = muscle,
            equipment = inferredEquip,
            instructions = "Imported from Hevy",
            isCustom = true,
            defaultRestSeconds = 90,
            muscleRanks = listOf(MuscleRank(muscle, 1, 100)),
            isUnilateral = unilateral,
            usesBodyweight = usesBw,
            bodyweightFactor = bwFactor,
            movementType = movement
        )
        return create(entity)
    }

    companion object {

        fun resolveWorkoutTitleAndGym(
            rawTitle: String,
            knownGyms: Collection<String>,
            extractGymsFromTitles: Boolean,
            defaultGymName: String
        ): Pair<String, String> {
            val cleanRaw = rawTitle.trim().ifBlank { "Hevy Workout" }
            val cleanDefault = defaultGymName.trim()
            if (extractGymsFromTitles) {
                val detected = GymTitleParser.extractGymFromTitle(cleanRaw, knownGyms)
                if (detected.isNotBlank()) {
                    return GymTitleParser.stripGymFromTitle(cleanRaw, detected) to detected
                }
            }
            return cleanRaw to cleanDefault
        }

        private val HEVY_ALIASES = mapOf(
            "squat barbell" to "Barbell Back Squat",
            "bent over row barbell" to "Bent-Over Barbell Row",
            "pull up" to "Pull-Ups",
            "chin up" to "Chin-Ups",
            "push up" to "Push-Ups",
            "hip thrust barbell" to "Barbell Hip Thrust",
            "skullcrusher ez bar" to "Skull Crushers (EZ Bar)",
            "bicep curl barbell" to "Barbell Curl",
            "bicep curl ez bar" to "EZ-Bar Curl",
            "bicep curl dumbbell" to "Dumbbell Bicep Curl",
            "triceps rope pushdown" to "Tricep Rope Pushdown",
            "triceps pushdown" to "Tricep Straight-Bar Pushdown",
            "shoulder press dumbbell" to "Seated Dumbbell Shoulder Press",
            "bench press dumbbell" to "Bench Press (Dumbbell)",
            "cable fly crossovers" to "Cable Chest Fly",
            "butterfly pec deck" to "Pec Deck Machine",
            "chest dip" to "Chest Dips",
            "triceps dip" to "Tricep Dips",
            "lunge dumbbell" to "Walking Lunges",
            "standing calf raise machine" to "Standing Calf Raise",
            "seated calf raise machine" to "Seated Calf Raise",
            "romanian deadlift dumbbell" to "Dumbbell Romanian Deadlift",
            "shrug barbell" to "Barbell Shrugs",
            "single arm dumbbell row" to "Single-Arm Dumbbell Row",
            "dumbbell row" to "Single-Arm Dumbbell Row",
            "single arm cable row" to "Single-Arm Cable Row",
            "single arm lat pulldown" to "Single-Arm Lat Pulldown",
            "single arm tricep pushdown" to "Single-Arm Cable Tricep Pushdown",
            "single arm cable tricep pushdown" to "Single-Arm Cable Tricep Pushdown",
            "lateral raise cable" to "Cable Lateral Raise"
        )

        private val DATE_FORMATTERS: List<DateTimeFormatter> = listOf(
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy, HH:mm").toFormatter(Locale.ENGLISH),
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd MMM yyyy, HH:mm").toFormatter(Locale.ENGLISH),
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy, h:mm a").toFormatter(Locale.ENGLISH),
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("MMM d, yyyy, HH:mm").toFormatter(Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm", Locale.US)
        )

        /**
         * Rule: For unilateral/single-arm exercises:
         * - > 4 sets: each arm was logged separately -> merge consecutive pairs (0+1, 2+3, ...) into L/R sets.
         * - <= 4 sets: same reps performed on both arms -> duplicate reps into L and R (total reps = 2 * reps).
         */
        fun normalizeUnilateralSets(sets: List<WorkoutSetEntity>): List<WorkoutSetEntity> {
            if (sets.isEmpty()) return sets
            // Idempotency guard: if already migrated with L/R reps, leave untouched
            if (sets.all { it.leftReps != null && it.rightReps != null }) return sets

            return if (sets.size > 4) {
                val merged = mutableListOf<WorkoutSetEntity>()
                var i = 0
                while (i < sets.size) {
                    val first = sets[i]
                    if (i + 1 < sets.size) {
                        val second = sets[i + 1]
                        val l = first.reps
                        val r = second.reps
                        val avgRpe = listOfNotNull(first.rpe, second.rpe)
                            .takeIf { it.isNotEmpty() }
                            ?.average()
                            ?.toFloat()
                        val mergedType = when {
                            first.setType == SetType.WARMUP && second.setType == SetType.WARMUP -> SetType.WARMUP
                            first.setType != SetType.NORMAL -> first.setType
                            second.setType != SetType.NORMAL -> second.setType
                            else -> SetType.NORMAL
                        }
                        merged.add(
                            first.copy(
                                id = 0,
                                setIndex = merged.size + 1,
                                setType = mergedType,
                                weightKg = maxOf(first.weightKg, second.weightKg),
                                reps = l + r,
                                leftReps = l,
                                rightReps = r,
                                rpe = avgRpe,
                                isCompleted = first.isCompleted || second.isCompleted
                            )
                        )
                        i += 2
                    } else {
                        merged.add(
                            first.copy(
                                id = 0,
                                setIndex = merged.size + 1,
                                reps = first.reps * 2,
                                leftReps = first.reps,
                                rightReps = first.reps
                            )
                        )
                        i += 1
                    }
                }
                merged
            } else {
                sets.mapIndexed { idx, s ->
                    s.copy(
                        id = 0,
                        setIndex = idx + 1,
                        reps = s.reps * 2,
                        leftReps = s.reps,
                        rightReps = s.reps
                    )
                }
            }
        }

        fun normalizeUnilateralParsedRows(rows: List<ParsedHevyRow>): List<ParsedHevyRow> {
            if (rows.isEmpty()) return rows
            return if (rows.size > 4) {
                val merged = mutableListOf<ParsedHevyRow>()
                var i = 0
                while (i < rows.size) {
                    val first = rows[i]
                    if (i + 1 < rows.size) {
                        val second = rows[i + 1]
                        val avgRpe = listOfNotNull(first.rpe, second.rpe)
                            .takeIf { it.isNotEmpty() }
                            ?.average()
                            ?.toFloat()
                        merged.add(
                            first.copy(
                                weightKg = maxOf(first.weightKg, second.weightKg),
                                reps = first.reps + second.reps,
                                leftReps = first.reps,
                                rightReps = second.reps,
                                rpe = avgRpe
                            )
                        )
                        i += 2
                    } else {
                        merged.add(
                            first.copy(
                                reps = first.reps * 2,
                                leftReps = first.reps,
                                rightReps = first.reps
                            )
                        )
                        i += 1
                    }
                }
                merged
            } else {
                rows.map { r ->
                    r.copy(
                        reps = r.reps * 2,
                        leftReps = r.reps,
                        rightReps = r.reps
                    )
                }
            }
        }

        fun parseCsvRows(csvText: String): List<ParsedHevyRow> {
            val cleaned = csvText.removePrefix("\uFEFF")
            val records = parseRfc4180Csv(cleaned)
            if (records.size < 2) return emptyList()

            val headers = records.first().map { it.trim().lowercase(Locale.US) }
            fun idx(vararg candidates: String): Int {
                for (c in candidates) {
                    val i = headers.indexOf(c)
                    if (i >= 0) return i
                }
                return -1
            }

            val titleIdx = idx("title", "workout_title", "workout")
            val startIdx = idx("start_time", "start", "date")
            val endIdx = idx("end_time", "end")
            val notesIdx = idx("description", "workout_notes", "notes")
            val exerciseIdx = idx("exercise_title", "exercise_name", "exercise")
            val exNotesIdx = idx("exercise_notes")
            val setTypeIdx = idx("set_type", "type")
            val weightKgIdx = idx("weight_kg")
            val weightLbsIdx = idx("weight_lbs", "weight_lb")
            val repsIdx = idx("reps")
            val durationIdx = idx("duration_seconds", "seconds")
            val rpeIdx = idx("rpe")

            if (exerciseIdx < 0 || startIdx < 0) {
                throw IllegalArgumentException("Unrecognized CSV format. Expected Hevy export columns (title, start_time, exercise_title...).")
            }

            val result = mutableListOf<ParsedHevyRow>()

            for (i in 1 until records.size) {
                val cols = records[i]
                if (cols.all { it.isBlank() }) continue

                fun col(index: Int): String = if (index in cols.indices) cols[index].trim() else ""

                val exTitle = col(exerciseIdx)
                if (exTitle.isBlank()) continue

                val startMillis = parseTimestampMillis(col(startIdx)) ?: continue
                val endMillis = parseTimestampMillis(col(endIdx)) ?: (startMillis + 45 * 60_000L)

                val weightKg = when {
                    weightKgIdx >= 0 -> col(weightKgIdx).toDoubleOrNull() ?: 0.0
                    weightLbsIdx >= 0 -> {
                        val lbs = col(weightLbsIdx).toDoubleOrNull() ?: 0.0
                        Formatters.displayToKg(lbs, WeightUnit.LBS)
                    }
                    else -> 0.0
                }.coerceAtLeast(0.0)

                val rawReps = col(repsIdx).toDoubleOrNull()?.toInt() ?: 0
                val durationSec = col(durationIdx).toDoubleOrNull()?.toInt() ?: 0
                val reps = if (rawReps > 0) rawReps else durationSec

                val rpe = col(rpeIdx).toFloatOrNull()?.coerceIn(1f, 10f)

                val setType = when (col(setTypeIdx).lowercase(Locale.US)) {
                    "warmup", "warm-up", "warm_up", "w" -> SetType.WARMUP
                    "dropset", "drop set", "drop_set", "drop", "d" -> SetType.DROP_SET
                    "failure", "f" -> SetType.FAILURE
                    "cluster", "cluster set", "cluster_set", "c" -> SetType.CLUSTER
                    else -> SetType.NORMAL
                }

                result.add(
                    ParsedHevyRow(
                        title = col(titleIdx).ifBlank { "Workout" },
                        startTimeMillis = startMillis,
                        endTimeMillis = endMillis,
                        workoutNotes = col(notesIdx),
                        exerciseTitle = exTitle,
                        exerciseNotes = col(exNotesIdx),
                        setType = setType,
                        weightKg = weightKg,
                        reps = reps.coerceAtLeast(0),
                        rpe = rpe
                    )
                )
            }
            return result
        }

        fun parseTimestampMillis(raw: String): Long? {
            val s = raw.trim()
            if (s.isEmpty()) return null

            runCatching { return Instant.parse(s).toEpochMilli() }
            runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }

            for (fmt in DATE_FORMATTERS) {
                runCatching {
                    val ldt = LocalDateTime.parse(s, fmt)
                    return ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
            return null
        }

        fun parseRfc4180Csv(input: String): List<List<String>> {
            val rows = mutableListOf<List<String>>()
            var currentRow = mutableListOf<String>()
            val field = StringBuilder()
            var inQuotes = false
            var i = 0
            val n = input.length

            while (i < n) {
                val c = input[i]
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < n && input[i + 1] == '"') {
                            field.append('"')
                            i += 2
                            continue
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                } else {
                    when (c) {
                        '"' -> inQuotes = true
                        ',' -> {
                            currentRow.add(field.toString())
                            field.setLength(0)
                        }
                        '\r' -> {
                            if (i + 1 < n && input[i + 1] == '\n') i++
                            currentRow.add(field.toString())
                            field.setLength(0)
                            rows.add(currentRow)
                            currentRow = mutableListOf()
                        }
                        '\n' -> {
                            currentRow.add(field.toString())
                            field.setLength(0)
                            rows.add(currentRow)
                            currentRow = mutableListOf()
                        }
                        else -> field.append(c)
                    }
                }
                i++
            }

            if (field.isNotEmpty() || currentRow.isNotEmpty()) {
                currentRow.add(field.toString())
                rows.add(currentRow)
            }
            return rows
        }

        fun normalizeExerciseName(name: String): String {
            return name
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9 ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun inferIsUnilateral(name: String): Boolean {
            val n = name.lowercase(Locale.US)
            return n.contains("single arm") ||
                n.contains("single-arm") ||
                n.contains("one arm") ||
                n.contains("one-arm") ||
                n.contains("single leg") ||
                n.contains("single-leg") ||
                n.contains("one leg") ||
                n.contains("one-leg") ||
                n.contains("unilateral") ||
                n.contains("concentration curl") ||
                n.contains("bulgarian split") ||
                n.contains("split squat") ||
                n.contains("pistol squat") ||
                n.contains("kickback") ||
                n.contains("meadows row") ||
                n.contains("bayesian") ||
                n.contains("suitcase") ||
                n.contains("pallof") ||
                n.contains("woodchop") ||
                n.contains("side plank") ||
                n.contains("lunge") ||
                n.contains("step up") ||
                n.contains("step-up") ||
                n.contains("cross-body") ||
                n.contains("cross body") ||
                n.contains("alternating") ||
                n.contains("turkish get") ||
                (n.contains("cable") && n.contains("lateral raise"))
        }

        fun inferUsesBodyweight(name: String, equipment: Equipment): Boolean {
            if (equipment == Equipment.BODYWEIGHT) return true
            val n = name.lowercase(Locale.US)
            return n.contains("pull up") || n.contains("pull-up") ||
                n.contains("chin up") || n.contains("chin-up") ||
                n.contains("push up") || n.contains("push-up") ||
                n.contains("muscle up") || n.contains("muscle-up") ||
                (n.contains("dip") && !n.contains("machine")) ||
                n.contains("inverted row") ||
                n.contains("bodyweight") ||
                n.contains("pistol squat") ||
                n.contains("nordic") ||
                n.contains("hanging leg") ||
                n.contains("hanging knee") ||
                n.contains("dead hang") ||
                n.contains("plank") ||
                n.contains("burpee") ||
                n.contains("box jump")
        }

        fun inferBodyweightFactor(name: String): Double {
            val n = name.lowercase(Locale.US)
            return when {
                n.contains("pull up") || n.contains("pull-up") ||
                    n.contains("chin up") || n.contains("chin-up") ||
                    n.contains("dip") && !n.contains("bench dip") ||
                    n.contains("muscle up") || n.contains("muscle-up") ||
                    n.contains("pistol") || n.contains("dead hang") ||
                    n.contains("box jump") || n.contains("l-sit") -> 1.0
                n.contains("decline push") -> 0.75
                n.contains("incline push") -> 0.45
                n.contains("push up") || n.contains("push-up") -> 0.65
                n.contains("bench dip") || n.contains("inverted row") -> 0.6
                n.contains("squat") || n.contains("lunge") -> 0.7
                n.contains("nordic") || n.contains("dragon flag") || n.contains("glute-ham") -> 0.8
                n.contains("plank") || n.contains("ab wheel") || n.contains("sit-up") || n.contains("sit up") -> 0.5
                n.contains("leg raise") || n.contains("knee raise") || n.contains("crunch") -> 0.35
                else -> 0.75
            }
        }

        fun inferEquipment(name: String): Equipment {
            val n = name.lowercase(Locale.US)
            return when {
                n.contains("smith") -> Equipment.SMITH_MACHINE
                n.contains("ez bar") || n.contains("ez-bar") -> Equipment.EZ_BAR
                n.contains("barbell") -> Equipment.BARBELL
                n.contains("dumbbell") -> Equipment.DUMBBELL
                n.contains("cable") || n.contains("rope") || n.contains("pulley") -> Equipment.CABLE
                n.contains("kettlebell") -> Equipment.KETTLEBELL
                n.contains("band") -> Equipment.BANDS
                n.contains("plate") -> Equipment.PLATE
                n.contains("machine") || n.contains("pec deck") || n.contains("leg press") ||
                    n.contains("leg extension") || n.contains("leg curl") || n.contains("hack squat") -> Equipment.MACHINE
                n.contains("bodyweight") || n.contains("pull up") || n.contains("pull-up") ||
                    n.contains("chin up") || n.contains("push up") || n.contains("push-up") ||
                    n.contains("plank") || n.contains("dip") -> Equipment.BODYWEIGHT
                else -> Equipment.BARBELL
            }
        }

        fun inferMuscleGroup(name: String): MuscleGroup {
            val n = name.lowercase(Locale.US)
            return when {
                n.contains("bench") || n.contains("chest") || n.contains("pec") ||
                    n.contains("push up") || n.contains("push-up") -> MuscleGroup.CHEST
                n.contains("tricep") || n.contains("pushdown") || n.contains("skull") ||
                    n.contains("overhead extension") -> MuscleGroup.TRICEPS
                n.contains("forearm") || n.contains("wrist") || n.contains("dead hang") || n.contains("farmer") -> MuscleGroup.FOREARMS
                n.contains("bicep") || (n.contains("curl") && !n.contains("leg curl") && !n.contains("hamstring")) -> MuscleGroup.BICEPS
                n.contains("lateral raise") || n.contains("shoulder") || n.contains("overhead press") ||
                    n.contains("arnold") || n.contains("rear delt") || n.contains("military press") ||
                    n.contains("front raise") || n.contains("face pull") -> MuscleGroup.SHOULDERS
                n.contains("calf") || n.contains("calves") -> MuscleGroup.CALVES
                n.contains("glute") || n.contains("hip thrust") || n.contains("abduction") ||
                    n.contains("kickback") -> MuscleGroup.GLUTES
                n.contains("romanian") || n.contains("rdl") || n.contains("hamstring") ||
                    n.contains("leg curl") || n.contains("nordic") -> MuscleGroup.HAMSTRINGS
                n.contains("squat") || n.contains("leg press") || n.contains("leg extension") ||
                    n.contains("lunge") || n.contains("quad") || n.contains("step up") || n.contains("step-up") -> MuscleGroup.QUADS
                n.contains("row") || n.contains("pull up") || n.contains("pull-up") ||
                    n.contains("chin up") || n.contains("lat ") || n.contains("pulldown") ||
                    n.contains("deadlift") || n.contains("shrug") || n.contains("back") -> MuscleGroup.BACK
                n.contains("ab ") || n.contains("abs") || n.contains("crunch") ||
                    n.contains("plank") || n.contains("core") || n.contains("leg raise") ||
                    n.contains("knee raise") || n.contains("russian twist") || n.contains("pallof") -> MuscleGroup.CORE
                n.contains("run") || n.contains("treadmill") || n.contains("bike") || n.contains("stair") || n.contains("burpee") -> MuscleGroup.CARDIO
                else -> MuscleGroup.FULL_BODY
            }
        }

        fun inferMovementType(name: String, muscle: MuscleGroup): MovementAnimationType {
            val n = name.lowercase(Locale.US)
            return when {
                n.contains("bench") || n.contains("push up") || n.contains("push-up") || n.contains("chest press") || n.contains("dip") -> MovementAnimationType.BENCH_PRESS
                n.contains("overhead press") || n.contains("shoulder press") || n.contains("arnold") || n.contains("military") || n.contains("handstand") -> MovementAnimationType.OVERHEAD_PRESS
                n.contains("lunge") || n.contains("split squat") || n.contains("step up") || n.contains("step-up") -> MovementAnimationType.LUNGE
                n.contains("squat") || n.contains("leg press") -> MovementAnimationType.SQUAT
                n.contains("deadlift") || n.contains("rdl") || n.contains("good morning") || n.contains("swing") || n.contains("hyperextension") -> MovementAnimationType.HINGE
                n.contains("pull up") || n.contains("pull-up") || n.contains("chin up") || n.contains("pulldown") || n.contains("dead hang") -> MovementAnimationType.PULL_UP
                n.contains("row") || n.contains("face pull") -> MovementAnimationType.ROW
                n.contains("calf") -> MovementAnimationType.CALF_RAISE
                n.contains("hip thrust") || n.contains("glute bridge") || n.contains("abduction") || n.contains("kickback") -> MovementAnimationType.HIP_THRUST
                n.contains("leg extension") || n.contains("leg curl") || n.contains("nordic") -> MovementAnimationType.LEG_EXT_CURL
                n.contains("tricep") || n.contains("pushdown") || n.contains("skull") -> MovementAnimationType.TRICEP_EXT
                n.contains("curl") -> MovementAnimationType.CURL
                n.contains("lateral raise") || n.contains("front raise") || n.contains("shrug") || n.contains("upright row") -> MovementAnimationType.LATERAL_RAISE
                n.contains("fly") || n.contains("pec deck") || n.contains("pullover") || n.contains("pull-apart") -> MovementAnimationType.FLY
                muscle == MuscleGroup.CORE -> MovementAnimationType.CORE
                muscle == MuscleGroup.CARDIO -> MovementAnimationType.CARDIO
                else -> MovementAnimationType.GENERAL
            }
        }
    }
}
