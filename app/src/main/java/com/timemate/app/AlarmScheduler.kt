package com.timemate.app

import android.app.Activity
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

internal object AlarmScheduler {
    const val ACTION_FIRE = "com.timemate.app.ALARM_FIRE"
    const val CHANNEL_ID = "timemate_alarms"
    private const val PREFS = "timemate_alarms"
    private const val KEY = "items"
    private const val SNOOZE_OFFSET = 10000

    data class StoredAlarm(
        val hour: Int,
        val minute: Int,
        val enabled: Boolean,
        val label: String,
        val repeatDays: Set<Int>,
        val snoozeMinutes: Int,
        val volume: Int,
        val gradual: Boolean,
        val vibration: Boolean,
        val soundName: String
    )

    fun read(context: Context): MutableList<StoredAlarm> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val result = mutableListOf<StoredAlarm>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val days = o.optJSONArray("repeatDays") ?: JSONArray()
                result.add(StoredAlarm(
                    o.optInt("hour"), o.optInt("minute"), o.optBoolean("enabled", true),
                    o.optString("label", "آلارم"),
                    (0 until days.length()).map { days.optInt(it) }.toSet(),
                    o.optInt("snoozeMinutes", 5), o.optInt("volume", 80),
                    o.optBoolean("gradual", true), o.optBoolean("vibration", true),
                    o.optString("soundName", "پیش‌فرض")
                ))
            }
        } catch (_: Exception) { }
        return result
    }

    private fun pending(context: Context, index: Int, snooze: Boolean = false, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE): PendingIntent {
        val intent = Intent(context, AlarmFireReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra("alarm_index", index)
            putExtra("is_snooze", snooze)
        }
        return PendingIntent.getBroadcast(
            context, if (snooze) SNOOZE_OFFSET + index else index, intent,
            flags
        )
    }

    fun scheduleAll(context: Context, force: Boolean = false, cancelSnoozes: Boolean = false): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return false

        // Rebuild schedules only after an edit; ordinary app resumes must not move an imminent alarm.
        if (force) {
            for (i in 0 until 500) {
                manager.cancel(pending(context, i))
                if (cancelSnoozes) manager.cancel(pending(context, i, true))
            }
        }
        read(context).forEachIndexed { index, alarm ->
            if (alarm.enabled) {
                val existing = if (force) null else pending(
                    context, index, false, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (existing == null) {
                    val at = nextOccurrence(alarm)
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, index))
                }
            } else {
                manager.cancel(pending(context, index))
            }
        }
        return true
    }

    fun scheduleSnooze(context: Context, index: Int, minutes: Int) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, index, true))
    }

    fun cancelSnooze(context: Context, index: Int) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pending(context, index, true))
    }

    fun nextOccurrence(alarm: StoredAlarm, from: Long = System.currentTimeMillis()): Long {
        val base = Calendar.getInstance().apply {
            timeInMillis = from
            set(Calendar.HOUR_OF_DAY, alarm.hour)
            set(Calendar.MINUTE, alarm.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarm.repeatDays.isEmpty()) {
            if (base.timeInMillis <= from) base.add(Calendar.DAY_OF_YEAR, 1)
            return base.timeInMillis
        }
        for (offset in 0..7) {
            val candidate = base.clone() as Calendar
            candidate.add(Calendar.DAY_OF_YEAR, offset)
            if (candidate.get(Calendar.DAY_OF_WEEK) in alarm.repeatDays && candidate.timeInMillis > from) {
                return candidate.timeInMillis
            }
        }
        base.add(Calendar.DAY_OF_YEAR, 7)
        return base.timeInMillis
    }

    fun markOneTimeComplete(context: Context, index: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY, "[]") ?: "[]"
        try {
            val array = JSONArray(raw)
            if (index in 0 until array.length()) {
                array.getJSONObject(index).put("enabled", false)
                prefs.edit().putString(KEY, array.toString()).apply()
            }
        } catch (_: Exception) { }
    }

    fun showAlarmNotification(context: Context, index: Int, alarm: StoredAlarm) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "آلارم‌های TimeMate", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "هشدارهای اصلی برنامه TimeMate"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(false)
            }
            manager.createNotificationChannel(channel)
        }
        val openIntent = Intent(context, AlarmRingingActivity::class.java).apply {
            putExtra("alarm_index", index)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val open = PendingIntent.getActivity(
            context, 20000 + index, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val fullScreen = PendingIntent.getActivity(
            context, 30000 + index, Intent(openIntent),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ ${alarm.label}")
            .setContentText("زمان آلارم فرا رسیده است")
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setFullScreenIntent(fullScreen, true)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        manager.notify(20000 + index, notification)
    }

    fun dismissNotification(context: Context, index: Int) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(20000 + index)
    }
}

class AlarmFireReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != AlarmScheduler.ACTION_FIRE) return
        val index = intent.getIntExtra("alarm_index", -1)
        if (index < 0) return
        val isSnooze = intent.getBooleanExtra("is_snooze", false)
        val alarms = AlarmScheduler.read(context)
        val alarm = alarms.getOrNull(index) ?: return
        if (!isSnooze && !alarm.enabled) return

        AlarmScheduler.showAlarmNotification(context, index, alarm)
        if (!isSnooze) {
            if (alarm.repeatDays.isEmpty()) AlarmScheduler.markOneTimeComplete(context, index)
            AlarmScheduler.scheduleAll(context)
        }
    }
}

class AlarmRingingActivity : Activity() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var volumeStep = 0
    private var alarmIndex = -1
    private var alarm: AlarmScheduler.StoredAlarm? = null

    private val volumeRamp = object : Runnable {
        override fun run() {
            val current = alarm ?: return
            val target = (current.volume.coerceIn(0, 100) / 100f)
            val fraction = if (current.gradual) (volumeStep / 30f).coerceIn(0f, 1f) else 1f
            val value = (0.03f + (target - 0.03f).coerceAtLeast(0f) * fraction).coerceAtMost(1f)
            try { player?.setVolume(value, value) } catch (_: Exception) { }
            if (volumeStep < 30 && current.gradual) {
                volumeStep++
                handler.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        window.statusBarColor = Color.rgb(12, 13, 16)
        window.navigationBarColor = Color.rgb(12, 13, 16)

        alarmIndex = intent.getIntExtra("alarm_index", -1)
        alarm = AlarmScheduler.read(this).getOrNull(alarmIndex)
        val current = alarm
        if (current == null) { finish(); return }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(Color.rgb(12, 13, 16))
        }
        fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                gravity = Gravity.CENTER
                if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
                setPadding(8, 12, 8, 12)
            }
        root.addView(text("TIMEMATE", 16f, Color.rgb(218, 181, 108), true))
        root.addView(text(String.format(Locale.getDefault(), "%02d:%02d", current.hour, current.minute), 64f, Color.WHITE, true))
        root.addView(text(current.label, 22f, Color.rgb(218, 181, 108), true))
        root.addView(text("زمان آلارم فرا رسیده است", 15f, Color.LTGRAY))
        val snooze = TextView(this).apply {
            text = "چرت  ${current.snoozeMinutes} دقیقه‌ای"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.BLACK)
            setPadding(16, 20, 16, 20)
            setBackgroundColor(Color.rgb(218, 181, 108))
            setOnClickListener {
                AlarmScheduler.scheduleSnooze(this@AlarmRingingActivity, alarmIndex, current.snoozeMinutes)
                finishRinging(cancelPendingSnooze = false)
            }
        }
        val dismiss = TextView(this).apply {
            text = "خاموش کردن آلارم"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(16, 20, 16, 20)
            setBackgroundColor(Color.rgb(54, 57, 64))
            setOnClickListener { finishRinging() }
        }
        root.addView(snooze, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 18 })
        root.addView(dismiss, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)
        startAlarmSound(current)
    }

    private fun startAlarmSound(current: AlarmScheduler.StoredAlarm) {
        if (current.soundName == "بی‌صدا") return
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@AlarmRingingActivity, uri)
                isLooping = true
                setVolume(if (current.gradual) 0.03f else current.volume.coerceIn(0, 100) / 100f,
                    if (current.gradual) 0.03f else current.volume.coerceIn(0, 100) / 100f)
                prepare()
                start()
            }
            if (current.gradual) {
                volumeStep = 1
                handler.postDelayed(volumeRamp, 1000)
            }
        } catch (_: Exception) { }
        if (current.vibration) {
            try {
                vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(longArrayOf(0, 500, 500), 0)
                }
            } catch (_: Exception) { }
        }
    }

    private fun finishRinging(cancelPendingSnooze: Boolean = true) {
        AlarmScheduler.dismissNotification(this, alarmIndex)
        if (cancelPendingSnooze) AlarmScheduler.cancelSnooze(this, alarmIndex)
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try { player?.stop() } catch (_: Exception) { }
        try { player?.release() } catch (_: Exception) { }
        player = null
        try { vibrator?.cancel() } catch (_: Exception) { }
        super.onDestroy()
    }
}
