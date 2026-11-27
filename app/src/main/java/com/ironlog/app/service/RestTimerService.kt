package com.ironlog.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ironlog.app.MainActivity
import com.ironlog.app.R
import com.ironlog.app.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class RestTimerSnapshot(
    val isRunning: Boolean = false,
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 90,
    val endTimeMillis: Long = 0L,
    val label: String = ""
)

object RestTimerBus {
    private val _state = MutableStateFlow(RestTimerSnapshot())
    val state: StateFlow<RestTimerSnapshot> = _state.asStateFlow()

    internal fun update(snapshot: RestTimerSnapshot) {
        _state.value = snapshot
    }
}

class RestTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    private var endTimeMillis: Long = 0L
    private var totalSeconds: Int = 90
    private var label: String = "Rest"
    private var soundEnabled: Boolean = true
    private var vibrationEnabled: Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val duration = intent.getIntExtra(EXTRA_DURATION_SECONDS, 90).coerceIn(5, 900)
                val explicitEnd = intent.getLongExtra(EXTRA_END_TIME_MILLIS, 0L)
                label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Rest" }
                soundEnabled = intent.getBooleanExtra(EXTRA_SOUND, true)
                vibrationEnabled = intent.getBooleanExtra(EXTRA_VIBRATION, true)

                val now = System.currentTimeMillis()
                endTimeMillis = if (explicitEnd > now) explicitEnd else now + duration * 1000L
                val remaining = ((endTimeMillis - now + 999L) / 1000L).toInt().coerceAtLeast(1)
                totalSeconds = maxOf(duration, remaining)

                cancelDoneNotification()
                startForegroundCompat(buildOngoingNotification(remaining))
                startTicker()
            }

            ACTION_ADJUST -> {
                val delta = intent.getIntExtra(EXTRA_DELTA_SECONDS, 0)
                val now = System.currentTimeMillis()
                if (endTimeMillis > now) {
                    val currentRem = ((endTimeMillis - now + 999L) / 1000L).toInt()
                    val newRem = (currentRem + delta).coerceIn(5, 900)
                    endTimeMillis = now + newRem * 1000L
                    totalSeconds = maxOf(totalSeconds, newRem)
                    publishState(newRem)
                    updateOngoingNotification(newRem)
                }
            }

            ACTION_SKIP -> {
                stopTimerAndService()
            }
        }
        return START_NOT_STICKY
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val remMillis = endTimeMillis - now
                if (remMillis <= 0L) {
                    RestTimerBus.update(RestTimerSnapshot())
                    onRestCompleted()
                    stopSelfCompat()
                    break
                }
                val remSec = ((remMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
                publishState(remSec)
                updateOngoingNotification(remSec)
                delay(500L)
            }
        }
    }

    private fun publishState(remainingSeconds: Int) {
        RestTimerBus.update(
            RestTimerSnapshot(
                isRunning = true,
                remainingSeconds = remainingSeconds,
                totalSeconds = totalSeconds,
                endTimeMillis = endTimeMillis,
                label = label
            )
        )
    }

    private fun stopTimerAndService() {
        tickJob?.cancel()
        endTimeMillis = 0L
        RestTimerBus.update(RestTimerSnapshot())
        cancelDoneNotification()
        stopSelfCompat()
    }

    private fun stopSelfCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID_ONGOING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID_ONGOING, notification)
        }
    }

    private fun buildOngoingNotification(remainingSeconds: Int): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val minusIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA_SECONDS, -15)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val plusIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA_SECONDS, 15)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val skipIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, RestTimerService::class.java).apply {
                action = ACTION_SKIP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val elapsed = (totalSeconds - remainingSeconds).coerceIn(0, totalSeconds)

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Rest: ${Formatters.formatRestSeconds(remainingSeconds)} left")
            .setContentText(label)
            .setWhen(endTimeMillis)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setShowWhen(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(totalSeconds.coerceAtLeast(1), elapsed, false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .addAction(0, "-15s", minusIntent)
            .addAction(0, "+15s", plusIntent)
            .addAction(0, "Skip Rest", skipIntent)
            .build()
    }

    private fun updateOngoingNotification(remainingSeconds: Int) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID_ONGOING, buildOngoingNotification(remainingSeconds))
    }

    private fun onRestCompleted() {
        if (soundEnabled) {
            playCompletionSound()
        }
        if (vibrationEnabled) {
            vibrateCompletion()
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneNotification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Rest Complete!")
            .setContentText("Time for your next set • $label")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID_DONE, doneNotification)
    }

    private fun playCompletionSound() {
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri != null) {
                val ringtone = RingtoneManager.getRingtone(applicationContext, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ringtone.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                ringtone.play()
            }
        }
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            tone.startTone(ToneGenerator.TONE_PROP_ACK, 300)
        }
    }

    private fun vibrateCompletion() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            val timings = longArrayOf(0L, 220L, 120L, 260L)
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        }
    }

    private fun cancelDoneNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_DONE)
    }

    private fun ensureChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val ongoingChannel = NotificationChannel(
            CHANNEL_ONGOING,
            "Rest Timer Countdown",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live countdown showing remaining rest time during workouts"
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val doneSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val completeChannel = NotificationChannel(
            CHANNEL_COMPLETE,
            "Rest Timer Complete",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Sound and alert when your rest period finishes"
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 220L, 120L, 260L)
            setSound(
                doneSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }

        nm.createNotificationChannel(ongoingChannel)
        nm.createNotificationChannel(completeChannel)
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ONGOING = "ironlog_rest_ongoing"
        private const val CHANNEL_COMPLETE = "ironlog_rest_complete"
        private const val NOTIFICATION_ID_ONGOING = 4001
        private const val NOTIFICATION_ID_DONE = 4002

        const val ACTION_START = "com.ironlog.app.action.REST_START"
        const val ACTION_ADJUST = "com.ironlog.app.action.REST_ADJUST"
        const val ACTION_SKIP = "com.ironlog.app.action.REST_SKIP"

        const val EXTRA_DURATION_SECONDS = "extra_duration_seconds"
        const val EXTRA_END_TIME_MILLIS = "extra_end_time_millis"
        const val EXTRA_DELTA_SECONDS = "extra_delta_seconds"
        const val EXTRA_LABEL = "extra_label"
        const val EXTRA_SOUND = "extra_sound"
        const val EXTRA_VIBRATION = "extra_vibration"

        fun start(
            context: Context,
            durationSeconds: Int,
            label: String,
            soundEnabled: Boolean,
            vibrationEnabled: Boolean,
            explicitEndTimeMillis: Long = 0L
        ) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
                putExtra(EXTRA_END_TIME_MILLIS, explicitEndTimeMillis)
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_SOUND, soundEnabled)
                putExtra(EXTRA_VIBRATION, vibrationEnabled)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun adjust(context: Context, deltaSeconds: Int) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_ADJUST
                putExtra(EXTRA_DELTA_SECONDS, deltaSeconds)
            }
            runCatching { context.startService(intent) }
        }

        fun skip(context: Context) {
            val intent = Intent(context, RestTimerService::class.java).apply {
                action = ACTION_SKIP
            }
            runCatching { context.startService(intent) }
        }
    }
}
