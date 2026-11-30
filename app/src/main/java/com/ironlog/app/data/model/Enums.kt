package com.ironlog.app.data.model

enum class MuscleGroup(val displayName: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    LEGS("Legs"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    CORE("Core"),
    FULL_BODY("Full Body"),
    CARDIO("Cardio")
}

enum class Equipment(val displayName: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    EZ_BAR("EZ Bar"),
    BANDS("Bands"),
    SMITH_MACHINE("Smith Machine"),
    PLATE("Plate")
}

enum class MovementAnimationType(val displayName: String) {
    BENCH_PRESS("Horizontal Press"),
    OVERHEAD_PRESS("Overhead Press"),
    SQUAT("Squat"),
    HINGE("Deadlift / Hinge"),
    PULL_UP("Vertical Pull"),
    ROW("Horizontal Row"),
    CURL("Bicep Curl"),
    TRICEP_EXT("Tricep Extension"),
    LATERAL_RAISE("Lateral / Delt Raise"),
    FLY("Chest / Rear Fly"),
    LUNGE("Lunge / Split Squat"),
    LEG_EXT_CURL("Leg Extension / Curl"),
    CALF_RAISE("Calf Raise"),
    HIP_THRUST("Hip Thrust / Glute"),
    CORE("Core / Ab Flexion"),
    CARDIO("Cardio / Conditioning"),
    GENERAL("Strength Movement")
}

data class MuscleRank(
    val muscleGroup: MuscleGroup,
    val rank: Int,
    val activationPercent: Int
)

data class RoutinePlannedSet(
    val setType: SetType = SetType.NORMAL,
    val targetWeightKg: Double? = null,
    val targetReps: String = "8-12",
    val targetRpe: Float? = null,
    val clusterMiniSets: Int? = null,
    val clusterRepsPerMini: Int? = null,
    val clusterIntraRestSeconds: Int? = null
)

enum class SetType(val badge: String, val displayName: String) {
    NORMAL("N", "Normal"),
    WARMUP("W", "Warm-up"),
    DROP_SET("D", "Drop Set"),
    FAILURE("F", "Failure"),
    CLUSTER("C", "Cluster");

    fun next(): SetType {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class WeightUnit(val label: String, val lengthLabel: String) {
    KG("kg", "cm"),
    LBS("lbs", "in")
}

enum class AppThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}
