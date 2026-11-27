package com.ironlog.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.backup.ExerciseBackupManager
import com.ironlog.app.data.backup.HevyCsvImporter
import com.ironlog.app.data.backup.HevyMeasurementsImporter
import com.ironlog.app.data.local.ActiveWorkoutPersistence
import com.ironlog.app.data.local.IronLogDatabase
import com.ironlog.app.data.preferences.UserPreferencesRepository
import com.ironlog.app.data.repository.IronLogRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class IronLogApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(SvgDecoder.Factory())
            }
            .build()
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: IronLogDatabase by lazy { IronLogDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val repository: IronLogRepository by lazy { IronLogRepository(database) }
    val backupManager: BackupManager by lazy { BackupManager(database) }
    val exerciseBackupManager: ExerciseBackupManager by lazy { ExerciseBackupManager(this, database) }
    val hevyImporter: HevyCsvImporter by lazy { HevyCsvImporter(database) }
    val measurementsImporter: HevyMeasurementsImporter by lazy { HevyMeasurementsImporter(database) }
    val activeWorkoutPersistence: ActiveWorkoutPersistence by lazy { ActiveWorkoutPersistence(this) }

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            repository.ensureSeeded()
        }
    }
}
