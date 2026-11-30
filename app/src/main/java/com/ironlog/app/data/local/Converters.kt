package com.ironlog.app.data.local

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.MovementAnimationType
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleRank
import com.ironlog.app.data.model.RoutinePlannedSet
import com.ironlog.app.data.model.SetType

class Converters {

    private val gson = Gson()
    private val plannedSetListType = object : TypeToken<List<RoutinePlannedSet>>() {}.type

    @TypeConverter
    fun fromMuscleGroup(value: MuscleGroup?): String? = value?.name

    @TypeConverter
    fun toMuscleGroup(value: String?): MuscleGroup? =
        value?.let { runCatching { MuscleGroup.valueOf(it) }.getOrNull() }

    @TypeConverter
    fun fromEquipment(value: Equipment): String = value.name

    @TypeConverter
    fun toEquipment(value: String): Equipment =
        runCatching { Equipment.valueOf(value) }.getOrDefault(Equipment.BARBELL)

    @TypeConverter
    fun fromSetType(value: SetType): String = value.name

    @TypeConverter
    fun toSetType(value: String): SetType =
        runCatching { SetType.valueOf(value) }.getOrDefault(SetType.NORMAL)

    @TypeConverter
    fun fromMovementType(value: MovementAnimationType): String = value.name

    @TypeConverter
    fun toMovementType(value: String): MovementAnimationType =
        runCatching { MovementAnimationType.valueOf(value) }.getOrDefault(MovementAnimationType.GENERAL)

    @TypeConverter
    fun fromMuscleRanks(value: List<MuscleRank>): String {
        if (value.isEmpty()) return ""
        return value.sortedBy { it.rank }
            .joinToString(";") { "${it.muscleGroup.name}:${it.rank}:${it.activationPercent}" }
    }

    @TypeConverter
    fun toMuscleRanks(raw: String?): List<MuscleRank> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size < 3) return@mapNotNull null
            val group = runCatching { MuscleGroup.valueOf(parts[0]) }.getOrNull() ?: return@mapNotNull null
            val rank = parts[1].toIntOrNull() ?: return@mapNotNull null
            val pct = parts[2].toIntOrNull() ?: return@mapNotNull null
            MuscleRank(group, rank, pct.coerceIn(5, 100))
        }.sortedBy { it.rank }
    }

    @TypeConverter
    fun fromLongList(value: List<Long>): String {
        if (value.isEmpty()) return ""
        return value.distinct().joinToString(",")
    }

    @TypeConverter
    fun toLongList(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",").mapNotNull { it.trim().toLongOrNull() }.distinct()
    }

    @TypeConverter
    fun fromRoutinePlannedSets(value: List<RoutinePlannedSet>): String {
        if (value.isEmpty()) return ""
        return gson.toJson(value)
    }

    @TypeConverter
    fun toRoutinePlannedSets(raw: String?): List<RoutinePlannedSet> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val parsed: List<RoutinePlannedSet> = gson.fromJson(raw, plannedSetListType) ?: emptyList()
            parsed.map { item ->
                @Suppress("USELESS_ELVIS")
                item.copy(setType = item.setType ?: SetType.NORMAL)
            }
        }.getOrDefault(emptyList())
    }
}
