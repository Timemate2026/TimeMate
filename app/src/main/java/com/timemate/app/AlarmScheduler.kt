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
        val soundName: String,
        val soundUri: String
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
                    o.optString("soundName", "پیش‌فرض"), o.optString("soundUri", "")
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
        return try {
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
            true
        } catch (_: SecurityException) {
            // Exact-alarm access can be revoked between the permission check and scheduling.
            false
        } catch (_: RuntimeException) {
            // A platform scheduling failure must not crash the app during startup/resume.
            false
        }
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
            val target = current.volume.coerceIn(0, 100) / 100f
            val fraction = (volumeStep / 30f).coerceIn(0f, 1f)
            val value = target * fraction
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
        window.statusBarColor = Color.rgb(8, 10, 17)
        window.navigationBarColor = Color.rgb(8, 10, 17)

        alarmIndex = intent.getIntExtra("alarm_index", -1)
        alarm = AlarmScheduler.read(this).getOrNull(alarmIndex)
        val current = alarm
        if (current == null) { finish(); return }

        val gold = Color.rgb(224, 190, 122)
        val muted = Color.rgb(155, 163, 178)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(30), dp(26), dp(54))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(10, 13, 23), Color.rgb(18, 21, 31), Color.rgb(9, 12, 20))
            )
        }

        val brand = TextView(this).apply {
            text = "T I M E M A T E"
            textSize = 13f
            letterSpacing = 0.22f
            setTextColor(gold)
            gravity = Gravity.CENTER
            setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(16))
        }
        root.addView(brand, LinearLayout.LayoutParams(-1, -2))

        val eyebrow = TextView(this).apply {
            text = "ALARM"
            textSize = 11f
            letterSpacing = 0.28f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(2))
        }
        root.addView(eyebrow, LinearLayout.LayoutParams(-1, -2))

        val clock = TextView(this).apply {
            text = String.format(Locale.getDefault(), "%02d:%02d", current.hour, current.minute)
            textSize = 72f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            letterSpacing = -0.035f
            setTypeface(android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL))
            includeFontPadding = false
            setPadding(0, dp(3), 0, dp(4))
        }
        root.addView(clock, LinearLayout.LayoutParams(-1, -2))

        val label = TextView(this).apply {
            text = current.label
            textSize = 21f
            setTextColor(gold)
            gravity = Gravity.CENTER
            setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL))
            setPadding(0, dp(5), 0, dp(2))
        }
        root.addView(label, LinearLayout.LayoutParams(-1, -2))

        val subtitle = TextView(this).apply {
            text = "زمان بیدار شدنه"
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        }
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2))
        root.addView(android.view.View(this), LinearLayout.LayoutParams(1, 0, 0.8f))
        root.addView(android.view.View(this), LinearLayout.LayoutParams(1, dp(12)))

        val snooze = TextView(this).apply {
            text = "☾   چرت " + current.snoozeMinutes + " دقیقه‌ای"
            textSize = 17f
            gravity = Gravity.CENTER
            setTextColor(gold)
            setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(31, 34, 44))
                setCornerRadius(dp(22).toFloat())
                setStroke(dp(1), Color.rgb(132, 108, 69))
            }
            setPadding(dp(18), dp(19), dp(18), dp(19))
            elevation = dp(3).toFloat()
            setOnClickListener {
                AlarmScheduler.scheduleSnooze(this@AlarmRingingActivity, alarmIndex, current.snoozeMinutes)
                finishRinging(cancelPendingSnooze = false)
            }
        }
        root.addView(snooze, LinearLayout.LayoutParams(-1, -2))
        root.addView(android.view.View(this), LinearLayout.LayoutParams(1, 0, 0.55f))

        val slideTitle = TextView(this).apply {
            text = "برای خاموش کردن آلارم، بکشید"
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, 0, 0, dp(9))
        }
        root.addView(slideTitle, LinearLayout.LayoutParams(-1, -2))
        root.addView(AlarmSlideToDismissView(this) { finishRinging() }, LinearLayout.LayoutParams(-1, dp(104)))
        setContentView(root)
        startAlarmSound(current)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun startAlarmSound(current: AlarmScheduler.StoredAlarm) {
        if (current.soundName == "بی‌صدا") return
        try {
            val selectedUri = current.soundUri.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }
            val builtInId = if (selectedUri == null && current.soundName != "پیش‌فرض") {
                resources.getIdentifier(current.soundName, "raw", packageName)
            } else 0
            val defaultUri = if (selectedUri == null && builtInId == 0) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            } else null
            if (selectedUri == null && builtInId == 0 && defaultUri == null) return
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                when {
                    selectedUri != null -> setDataSource(this@AlarmRingingActivity, selectedUri)
                    builtInId != 0 -> {
                        val descriptor = resources.openRawResourceFd(builtInId)
                        try { setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length) }
                        finally { descriptor.close() }
                    }
                    else -> setDataSource(this@AlarmRingingActivity, defaultUri!!)
                }
                isLooping = true
                val initial = if (current.gradual) 0f else current.volume.coerceIn(0, 100) / 100f
                setVolume(initial, initial)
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
                if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 500), 0))
                else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(longArrayOf(0, 500, 500), 0)
                }
            } catch (_: Exception) { }
        }
    }

    private fun finishRinging(cancelPendingSnooze: Boolean = true) {
        AlarmScheduler.dismissNotification(this, alarmIndex)
        if (cancelPendingSnooze) AlarmScheduler.cancelSnooze(this, alarmIndex)
        // Do not reveal TimeMate's main screen after the user dismisses an alarm.
        moveTaskToBack(true)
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

private class AlarmSlideToDismissView(context: Context, private val onDismiss: () -> Unit) : android.view.View(context) {
    private val density = resources.displayMetrics.density
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val rect = android.graphics.RectF()
    private var downX = 0f
    private var offset = 0f
    private var dragging = false
    private var completed = false
    private val radius = 23f * density
    private val handleRadius = 27f * density

    override fun onDraw(canvas: android.graphics.Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        rect.set(2f * density, 2f * density, w - 2f * density, h - 2f * density)
        paint.shader = android.graphics.LinearGradient(0f, 0f, w, h,
            intArrayOf(Color.rgb(38, 40, 48), Color.rgb(25, 28, 38)), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.shader = null
        paint.style = android.graphics.Paint.Style.STROKE
        paint.strokeWidth = 1.2f * density
        paint.color = Color.rgb(139, 113, 70)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.style = android.graphics.Paint.Style.FILL

        val centerY = h / 2f
        val left = 8f * density
        val right = (w - handleRadius * 2f - 10f * density).coerceAtLeast(left)
        val handleX = (left + offset).coerceIn(left, right)
        paint.color = Color.rgb(224, 190, 122)
        paint.textSize = 13f * density
        paint.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        paint.textAlign = android.graphics.Paint.Align.CENTER
        val textX = (handleX + handleRadius * 2f + w) / 2f
        canvas.drawText(if (completed) "در حال خاموش شدن…" else "برای خاموش کردن بکشید", textX, centerY + 5f * density, paint)

        paint.shader = android.graphics.LinearGradient(handleX, centerY - handleRadius, handleX, centerY + handleRadius,
            intArrayOf(Color.rgb(244, 218, 164), Color.rgb(194, 151, 83)), null, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(handleX + handleRadius, centerY, handleRadius, paint)
        paint.shader = null
        paint.color = Color.rgb(25, 27, 34)
        paint.textSize = 26f * density
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        canvas.drawText("›", handleX + handleRadius, centerY + 9f * density, paint)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        val w = width.toFloat()
        val left = 8f * density
        val right = (w - handleRadius * 2f - 10f * density).coerceAtLeast(left)
        when (event.action) {
            android.view.MotionEvent.ACTION_DOWN -> {
                if (completed) return true
                val handleCenter = left + offset + handleRadius
                if (event.x < handleCenter - handleRadius - 12f * density || event.x > handleCenter + handleRadius + 12f * density) return false
                downX = event.x - offset
                dragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false
                offset = (event.x - downX).coerceIn(0f, right - left)
                invalidate()
                return true
            }
            android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                if (!dragging) return false
                dragging = false
                if (offset >= (right - left) * 0.82f) {
                    completed = true
                    offset = right - left
                    invalidate()
                    postDelayed({ onDismiss() }, 140)
                } else {
                    android.animation.ValueAnimator.ofFloat(offset, 0f).apply {
                        duration = 180
                        interpolator = android.view.animation.DecelerateInterpolator()
                        addUpdateListener {
                            offset = it.animatedValue as Float
                            invalidate()
                        }
                        start()
                    }
                }
                return true
            }
        }
        return true
    }
}
