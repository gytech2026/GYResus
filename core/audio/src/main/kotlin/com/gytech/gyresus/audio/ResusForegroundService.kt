package com.gytech.gyresus.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gytech.gyresus.protocol.SessionKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Media-playback foreground service. Started only from a user's Start/Resume action, it owns
 * nothing clinical itself: the application-scoped SessionCoordinator continues timing/audio when
 * the Activity is destroyed, the screen is locked, Home is pressed or another app is opened.
 *
 * It is intentionally NOT sticky. After process death or reboot, the app recovers the active
 * session explicitly and resumes only after user action; stale prompts are never auto-replayed.
 */
class ResusForegroundService : Service() {
    private lateinit var runtime: ResusRuntime
    private lateinit var coordinator: SessionCoordinator
    private lateinit var audio: ResusAudioEngine
    private lateinit var mediaSession: MediaSession
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val testWakeLock by lazy { SessionWakeLock(applicationContext, "GYResus:lock-screen-test") }

    @Volatile private var startedForeground = false
    @Volatile private var testActive = false
    @Volatile private var testMessage: String = ""
    private var testJob: Job? = null
    private var notificationJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        runtime = ResusRuntime.get(applicationContext)
        coordinator = runtime.coordinator
        audio = runtime.audioEngine
        createChannel()
        mediaSession = MediaSession(this, "GYResus").apply {
            setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = coordinator.resumeGuidanceByUser()
                override fun onPause() = coordinator.pauseGuidanceByUser()
                override fun onStop() = coordinator.pauseGuidanceByUser()
            })
            isActive = true
        }
        notificationJob = serviceScope.launch {
            combine(coordinator.uiState, audio.status) { ui, status -> ui to status }
                .map { (ui, status) ->
                    NotificationFingerprint(
                        sessionId = ui?.session?.id,
                        status = ui?.guidanceStatus,
                        interruption = ui?.interruption,
                        focus = status.focusState,
                        notice = status.notice,
                    )
                }
                .distinctUntilChanged()
                .collect {
                    if (!testActive && startedForeground) {
                        val ui = coordinator.uiState.value
                        updateMediaSession(ui)
                        postNotification(buildSessionNotification(ui))
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_SESSION -> {
                val sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                if (sessionId.isNullOrBlank()) {
                    stopSelfSafely()
                    return START_NOT_STICKY
                }
                val recovery = intent.getBooleanExtra(EXTRA_RECOVERY, false)
                stopLockTest(removeForeground = false)
                startAsForeground(buildSessionNotification(coordinator.uiState.value))
                coordinator.onServiceStarted(sessionId, recovery)
            }
            ACTION_PAUSE_GUIDANCE -> coordinator.pauseGuidanceByUser()
            ACTION_RESUME_GUIDANCE -> coordinator.resumeGuidanceByUser()
            ACTION_START_LOCK_TEST -> {
                if (coordinator.uiState.value != null) {
                    if (!startedForeground) stopSelf()
                    return START_NOT_STICKY
                }
                testMessage = "Lock your screen. The voice prompt plays first, then 10 seconds of metronome."
                startAsForeground(buildTestNotification(testMessage))
                startLockScreenTest()
            }
            ACTION_STOP_TEST -> {
                stopLockTest(removeForeground = coordinator.uiState.value == null)
            }
            else -> {
                // Null intent/system restart: never auto-start stale audio after process death.
                if (!startedForeground) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        notificationJob?.cancel()
        testJob?.cancel()
        testJob = null
        if (testActive) {
            testActive = false
            testWakeLock.release()
            audio.stopSessionAudio()
        }
        try {
            mediaSession.isActive = false
            mediaSession.release()
        } catch (_: Exception) { }
        serviceScope.cancel()
        coordinator.onServiceDestroyed()
        super.onDestroy()
    }

    private fun startAsForeground(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        startedForeground = true
    }

    private fun startLockScreenTest() {
        testJob?.cancel()
        testActive = true
        testJob = serviceScope.launch {
            if (!testWakeLock.acquire(45_000L)) {
                testMessage = "Wake lock unavailable. The lock-screen test cannot run safely on this device."
                postNotification(buildTestNotification(testMessage))
                delay(2_000L)
                stopLockTest(removeForeground = true)
                return@launch
            }
            if (!audio.startSessionAudio()) {
                testMessage = "Audio focus was denied. Close other audio apps, then try the test again."
                postNotification(buildTestNotification(testMessage))
                delay(2_500L)
                stopLockTest(removeForeground = true)
                return@launch
            }
            updateTestMediaSession(playing = true)
            audio.playVoice("lock_test", repetition = 1)
            val voiceWindowEnd = runtime.monotonicClock.elapsedRealtimeMs() + VOICE_WINDOW_MS
            var interrupted = false
            while (isActive && testActive && runtime.monotonicClock.elapsedRealtimeMs() < voiceWindowEnd) {
                if (audio.status.value.interruption != null || !audioStillFocused()) {
                    interrupted = true
                    break
                }
                delay(250L)
            }
            if (!interrupted) {
                val tickAnchor = runtime.monotonicClock.elapsedRealtimeMs()
                val scheduler = MetronomeScheduler(110, anchorMs = tickAnchor)
                val tickEnd = tickAnchor + TICK_WINDOW_MS
                while (isActive && testActive && runtime.monotonicClock.elapsedRealtimeMs() < tickEnd) {
                    if (audio.status.value.interruption != null || !audioStillFocused()) {
                        interrupted = true
                        break
                    }
                    val now = runtime.monotonicClock.elapsedRealtimeMs()
                    scheduler.poll(now).forEach { audio.playTick() }
                    val nextAt = minOf(scheduler.nextBeatAtMs(), tickEnd)
                    val waitMs = (nextAt - runtime.monotonicClock.elapsedRealtimeMs()).coerceAtLeast(20L)
                    delay(waitMs)
                }
            }
            if (testActive) {
                testMessage = if (interrupted) {
                    "Audio was interrupted during the test. Check the output route and media volume, then try again."
                } else {
                    "Test finished: the voice prompt and metronome completed through the foreground service."
                }
                updateTestMediaSession(playing = false)
                postNotification(buildTestNotification(testMessage))
                delay(1_800L)
                stopLockTest(removeForeground = true)
            }
        }
    }

    private fun audioStillFocused(): Boolean {
        return when (audio.status.value.focusState) {
            AudioFocusState.GAINED, AudioFocusState.DUCKED -> true
            else -> false
        }
    }

    private fun stopLockTest(removeForeground: Boolean) {
        val wasActive = testActive
        testActive = false
        testJob?.cancel()
        testJob = null
        if (wasActive) {
            testWakeLock.release()
            audio.stopSessionAudio()
        }
        if (removeForeground && coordinator.uiState.value == null) {
            if (startedForeground) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                startedForeground = false
            }
            stopSelf()
        }
    }

    private fun updateTestMediaSession(playing: Boolean) {
        val state = PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_STOP)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (playing) 1f else 0f)
            .build()
        mediaSession.setPlaybackState(state)
    }

    private fun updateMediaSession(ui: SessionUiState?) {
        if (ui == null) {
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(0)
                    .setState(PlaybackState.STATE_STOPPED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 0f)
                    .build(),
            )
            return
        }
        val playing = ui.guidanceStatus == GuidanceStatus.PLAYING
        val actions = if (ui.definition.intendedUse == com.gytech.gyresus.protocol.ProtocolIntendedUse.DOCUMENTATION_ONLY) 0L
        else PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE
        val stateCode = when (ui.guidanceStatus) {
            GuidanceStatus.PLAYING -> PlaybackState.STATE_PLAYING
            GuidanceStatus.PAUSED_BY_USER, GuidanceStatus.INTERRUPTED -> PlaybackState.STATE_PAUSED
            GuidanceStatus.DOCUMENTATION_ONLY, GuidanceStatus.STOPPED -> PlaybackState.STATE_NONE
        }
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(stateCode, ui.elapsedMs, if (playing) 1f else 0f)
                .build(),
        )
    }

    private fun buildSessionNotification(ui: SessionUiState?): Notification {
        val openIntent = buildOpenAppIntent()
        val contentIntent = PendingIntent.getActivity(this, REQUEST_OPEN, openIntent, immutableUpdateFlags())
        val title: String
        val text: String
        val color: Int
        var actions = 0
        val builder = NotificationCompat.Builder(this, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_gyresus)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (ui == null) {
            title = "GYResus session"
            text = "Starting session audio…"
            color = Color.rgb(8, 100, 110)
        } else if (ui.session.kind == SessionKind.TRAINING) {
            title = "Training simulation active"
            text = "Synthetic session — not a real emergency. Tap to return."
            color = Color.rgb(166, 72, 0)
        } else if (ui.definition.intendedUse == com.gytech.gyresus.protocol.ProtocolIntendedUse.DOCUMENTATION_ONLY) {
            title = "Documentation session active"
            text = "Recording actual events. No clinical guidance is active. Tap to return."
            color = Color.rgb(30, 75, 100)
        } else {
            title = "Resuscitation session active"
            text = "Tap to return to the session."
            color = Color.rgb(145, 20, 20)
        }
        builder.setContentTitle(title).setContentText(text).setColor(color)
        if (ui != null && ui.definition.intendedUse != com.gytech.gyresus.protocol.ProtocolIntendedUse.DOCUMENTATION_ONLY) {
            val actionLabel: String
            val actionCode: String
            val icon: Int
            when (ui.guidanceStatus) {
                GuidanceStatus.PLAYING -> {
                    actionLabel = "Pause audio"; actionCode = ACTION_PAUSE_GUIDANCE; icon = android.R.drawable.ic_media_pause
                }
                GuidanceStatus.PAUSED_BY_USER, GuidanceStatus.INTERRUPTED -> {
                    actionLabel = "Resume audio"; actionCode = ACTION_RESUME_GUIDANCE; icon = android.R.drawable.ic_media_play
                }
                else -> {
                    actionLabel = ""; actionCode = ""; icon = 0
                }
            }
            if (actionCode.isNotEmpty()) {
                val actionIntent = Intent(this, ResusForegroundService::class.java).setAction(actionCode)
                val actionPending = PendingIntent.getService(this, REQUEST_ACTION, actionIntent, immutableUpdateFlags())
                builder.addAction(icon, actionLabel, actionPending)
                actions = 1
            }
        }
        return builder.build()
    }

    private fun buildTestNotification(message: String): Notification {
        val contentIntent = PendingIntent.getActivity(this, REQUEST_OPEN, buildOpenAppIntent(), immutableUpdateFlags())
        val stopIntent = PendingIntent.getService(
            this,
            REQUEST_STOP_TEST,
            Intent(this, ResusForegroundService::class.java).setAction(ACTION_STOP_TEST),
            immutableUpdateFlags(),
        )
        return NotificationCompat.Builder(this, CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_stat_gyresus)
            .setContentTitle("GYResus audio test")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(contentIntent)
            .setColor(Color.rgb(8, 100, 110))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(android.R.drawable.ic_media_pause, "Stop test", stopIntent)
            .build()
    }

    private fun buildOpenAppIntent(): Intent {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName)
        return Intent(launch).apply {
            action = ACTION_OPEN_ACTIVE_SESSION
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }

    private fun immutableUpdateFlags(): Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun postNotification(notification: Notification) {
        try {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // On Android 13+ the user may deny POST_NOTIFICATIONS. The FGS still runs and the
            // in-app status banner tells the user that the notification is hidden.
        } catch (_: Exception) {
            // Notification presentation errors must not stop audio or timing.
        }
    }

    private fun stopSelfSafely() {
        if (coordinator.uiState.value == null) {
            if (startedForeground) {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                startedForeground = false
            }
            stopSelf()
        }
    }

    private fun createChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_SESSION,
            "Active GYResus sessions",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Ongoing session audio and return-to-session control. No patient details are shown."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private data class NotificationFingerprint(
        val sessionId: String?,
        val status: GuidanceStatus?,
        val interruption: AudioInterruptionReason?,
        val focus: AudioFocusState,
        val notice: AudioNotice?,
    )

    companion object {
        const val CHANNEL_SESSION = "gyresus_session"
        const val NOTIFICATION_ID = 4101
        const val ACTION_START_SESSION = "com.gytech.gyresus.action.START_SESSION"
        const val ACTION_PAUSE_GUIDANCE = "com.gytech.gyresus.action.PAUSE_GUIDANCE"
        const val ACTION_RESUME_GUIDANCE = "com.gytech.gyresus.action.RESUME_GUIDANCE"
        const val ACTION_START_LOCK_TEST = "com.gytech.gyresus.action.START_LOCK_TEST"
        const val ACTION_STOP_TEST = "com.gytech.gyresus.action.STOP_TEST"
        const val ACTION_OPEN_ACTIVE_SESSION = "com.gytech.gyresus.action.OPEN_ACTIVE_SESSION"
        const val EXTRA_SESSION_ID = "session_id"
        const val EXTRA_RECOVERY = "recovery"
        private const val REQUEST_OPEN = 11
        private const val REQUEST_ACTION = 12
        private const val REQUEST_STOP_TEST = 13
        private const val VOICE_WINDOW_MS = 7_000L
        private const val TICK_WINDOW_MS = 10_000L

        fun startSession(context: Context, sessionId: String, recovery: Boolean = false) {
            val intent = Intent(context, ResusForegroundService::class.java)
                .setAction(ACTION_START_SESSION)
                .putExtra(EXTRA_SESSION_ID, sessionId)
                .putExtra(EXTRA_RECOVERY, recovery)
            ContextCompat.startForegroundService(context, intent)
        }

        fun startLockScreenTest(context: Context) {
            val intent = Intent(context, ResusForegroundService::class.java).setAction(ACTION_START_LOCK_TEST)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ResusForegroundService::class.java))
            } catch (_: Exception) { }
        }
    }
}
