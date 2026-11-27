package com.ironlog.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ironlog.app.data.model.AppThemeMode
import com.ironlog.app.data.model.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "ironlog_prefs")

data class UserPreferences(
    val weightUnit: WeightUnit = WeightUnit.KG,
    val defaultRestSeconds: Int = 90,
    val restTimerSound: Boolean = true,
    val restTimerVibration: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val isAdminMode: Boolean = false,
    val userBodyweightKg: Double = 75.0,
    val hasMigratedUnilateralAndBw: Boolean = false,
    val hasMigratedGymNames: Boolean = false,
    val hasStrippedGymTitles: Boolean = false,
    val hasGeneratedRoutinesFromHistory: Boolean = false,
    val hasFixedQuarterWeights: Boolean = false,
    val savedGyms: List<String> = emptyList(),
    val lastUsedGym: String = "",
    val updateRepoSlug: String = ""
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val DEFAULT_REST_SECONDS = intPreferencesKey("default_rest_seconds")
        val REST_TIMER_SOUND = booleanPreferencesKey("rest_timer_sound")
        val REST_TIMER_VIBRATION = booleanPreferencesKey("rest_timer_vibration")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ADMIN_MODE = booleanPreferencesKey("admin_mode")
        val USER_BODYWEIGHT_KG = doublePreferencesKey("user_bodyweight_kg")
        val MIGRATED_UNILATERAL_BW = booleanPreferencesKey("migrated_unilateral_bw_v1")
        val MIGRATED_GYM_NAMES = booleanPreferencesKey("migrated_gym_names_v1")
        val STRIPPED_GYM_TITLES = booleanPreferencesKey("stripped_gym_titles_v1")
        val GENERATED_ROUTINES = booleanPreferencesKey("generated_routines_v1")
        val FIXED_QUARTER_WEIGHTS = booleanPreferencesKey("fixed_quarter_weights_v1")
        val SAVED_GYMS = stringSetPreferencesKey("saved_gyms")
        val LAST_USED_GYM = stringPreferencesKey("last_used_gym")
        val UPDATE_REPO_SLUG = stringPreferencesKey("update_repo_slug")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            weightUnit = prefs[Keys.WEIGHT_UNIT]
                ?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() }
                ?: WeightUnit.KG,
            defaultRestSeconds = prefs[Keys.DEFAULT_REST_SECONDS] ?: 90,
            restTimerSound = prefs[Keys.REST_TIMER_SOUND] ?: true,
            restTimerVibration = prefs[Keys.REST_TIMER_VIBRATION] ?: true,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.DARK,
            isAdminMode = prefs[Keys.ADMIN_MODE] ?: false,
            userBodyweightKg = prefs[Keys.USER_BODYWEIGHT_KG] ?: 75.0,
            hasMigratedUnilateralAndBw = prefs[Keys.MIGRATED_UNILATERAL_BW] ?: false,
            hasMigratedGymNames = prefs[Keys.MIGRATED_GYM_NAMES] ?: false,
            hasStrippedGymTitles = prefs[Keys.STRIPPED_GYM_TITLES] ?: false,
            hasGeneratedRoutinesFromHistory = prefs[Keys.GENERATED_ROUTINES] ?: false,
            hasFixedQuarterWeights = prefs[Keys.FIXED_QUARTER_WEIGHTS] ?: false,
            savedGyms = prefs[Keys.SAVED_GYMS]?.sorted() ?: emptyList(),
            lastUsedGym = prefs[Keys.LAST_USED_GYM] ?: "",
            updateRepoSlug = prefs[Keys.UPDATE_REPO_SLUG] ?: ""
        )
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.dataStore.edit { it[Keys.WEIGHT_UNIT] = unit.name }
    }

    suspend fun setDefaultRestSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_REST_SECONDS] = seconds.coerceIn(15, 600) }
    }

    suspend fun setRestTimerSound(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REST_TIMER_SOUND] = enabled }
    }

    suspend fun setRestTimerVibration(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REST_TIMER_VIBRATION] = enabled }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAdminMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ADMIN_MODE] = enabled }
    }

    suspend fun setUserBodyweightKg(weightKg: Double) {
        context.dataStore.edit { it[Keys.USER_BODYWEIGHT_KG] = weightKg.coerceIn(25.0, 300.0) }
    }

    suspend fun setMigratedUnilateralAndBw(done: Boolean) {
        context.dataStore.edit { it[Keys.MIGRATED_UNILATERAL_BW] = done }
    }

    suspend fun setMigratedGymNames(done: Boolean) {
        context.dataStore.edit { it[Keys.MIGRATED_GYM_NAMES] = done }
    }

    suspend fun setStrippedGymTitles(done: Boolean) {
        context.dataStore.edit { it[Keys.STRIPPED_GYM_TITLES] = done }
    }

    suspend fun setGeneratedRoutinesFromHistory(done: Boolean) {
        context.dataStore.edit { it[Keys.GENERATED_ROUTINES] = done }
    }

    suspend fun setFixedQuarterWeights(done: Boolean) {
        context.dataStore.edit { it[Keys.FIXED_QUARTER_WEIGHTS] = done }
    }

    suspend fun addSavedGym(gymName: String) {
        val clean = gymName.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_GYMS].orEmpty().toMutableSet()
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                current.add(clean)
            }
            prefs[Keys.SAVED_GYMS] = current
            prefs[Keys.LAST_USED_GYM] = clean
        }
    }

    suspend fun addSavedGyms(gyms: Collection<String>) {
        val cleaned = gyms.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_GYMS].orEmpty().toMutableSet()
            for (g in cleaned) {
                if (current.none { it.equals(g, ignoreCase = true) }) {
                    current.add(g)
                }
            }
            prefs[Keys.SAVED_GYMS] = current
        }
    }

    suspend fun removeSavedGym(gymName: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_GYMS].orEmpty()
                .filterNot { it.equals(gymName, ignoreCase = true) }
                .toSet()
            prefs[Keys.SAVED_GYMS] = current
            if (prefs[Keys.LAST_USED_GYM].equals(gymName, ignoreCase = true)) {
                prefs[Keys.LAST_USED_GYM] = ""
            }
        }
    }

    suspend fun setLastUsedGym(gymName: String) {
        context.dataStore.edit { it[Keys.LAST_USED_GYM] = gymName.trim() }
    }

    suspend fun setUpdateRepoSlug(slug: String) {
        context.dataStore.edit { it[Keys.UPDATE_REPO_SLUG] = slug.trim() }
    }
}
