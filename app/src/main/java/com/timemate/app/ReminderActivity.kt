package com.timemate.app

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

internal data class GeneralReminder(
    val id: String,
    val title: String,
    val note: String,
    val at: Long,
    val repeat: Int,
    val enabled: Boolean,
    val volume: Int = 65
)

internal object ReminderStore {
    const val ACTION_FIRE = "com.timemate.app.GENERAL_REMINDER_FIRE"
    private const val PREFS = "timemate_general_reminders"
    private const val KEY = "items"
    private const val SNOOZE_OFFSET = 400000

    fun all(context: Context): MutableList<GeneralReminder> {
        val result = mutableListOf<GeneralReminder>()
        try {
            val a = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                result.add(GeneralReminder(o.optString("id"), o.optString("title"), o.optString("note"),
                    o.optLong("at"), o.optInt("repeat"), o.optBoolean("enabled", true), o.optInt("volume", 65)))
            }
        } catch (_: Exception) { }
        return result
    }

    fun save(context: Context, items: List<GeneralReminder>) {
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title).put("note", it.note)
            .put("at", it.at).put("repeat", it.repeat).put("enabled", it.enabled).put("volume", it.volume)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply()
    }

    private fun pending(context: Context, id: String, snooze: Boolean = false): PendingIntent {
        val i = Intent(context, GeneralReminderReceiver::class.java).setAction(ACTION_FIRE)
            .putExtra("reminder_id", id).putExtra("snooze", snooze)
        return PendingIntent.getBroadcast(context, id.hashCode() + if (snooze) SNOOZE_OFFSET else 0, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun nextAt(item: GeneralReminder, now: Long = System.currentTimeMillis()): Long {
        if (item.repeat == 0) return item.at
        val c = Calendar.getInstance().apply { timeInMillis = item.at }
        val n = Calendar.getInstance().apply { timeInMillis = now }
        if (item.repeat == 1) {
            while (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        } else {
            while (c.timeInMillis <= now) c.add(Calendar.WEEK_OF_YEAR, 1)
        }
        return c.timeInMillis
    }

    fun schedule(context: Context, item: GeneralReminder): Boolean {
        if (!item.enabled) { cancel(context, item.id); return true }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return false
        val at = nextAt(item)
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, item.id))
        return true
    }

    fun scheduleAll(context: Context) { all(context).filter { it.enabled }.forEach { schedule(context, it) } }

    fun cancel(context: Context, id: String) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pending(context, id))
        manager.cancel(pending(context, id, true))
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(id.hashCode())
    }

    fun snooze(context: Context, id: String) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 10 * 60_000L, pending(context, id, true))
    }

    fun showNotification(context: Context, item: GeneralReminder) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = "general_reminders_v1"
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(channel, "یادآورهای TimeMate", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "هشدار یادآورهای عمومی"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null)
                enableVibration(true)
            })
        }
        val openIntent = Intent(context, GeneralReminderRingingActivity::class.java)
            .putExtra("reminder_id", item.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val open = PendingIntent.getActivity(context, item.id.hashCode(), openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, channel) else Notification.Builder(context)
        nm.notify(item.id.hashCode(), builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("یادآور TimeMate • ${item.title}")
            .setContentText(item.note.ifBlank { "زمان انجام این کار رسیده است." })
            .setCategory(Notification.CATEGORY_ALARM).setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setContentIntent(open)
            .setFullScreenIntent(open, true).setAutoCancel(false).setOngoing(true).build())
    }
}

class GeneralReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) { ReminderStore.scheduleAll(context); return }
        if (intent?.action != ReminderStore.ACTION_FIRE) return
        val id = intent.getStringExtra("reminder_id") ?: return
        val snooze = intent.getBooleanExtra("snooze", false)
        val items = ReminderStore.all(context)
        val index = items.indexOfFirst { it.id == id && it.enabled }
        if (index < 0) return
        val item = items[index]
        ReminderStore.showNotification(context, item)
        if (!snooze) {
            if (item.repeat == 0) {
                items[index] = item.copy(enabled = false)
                ReminderStore.save(context, items)
            } else ReminderStore.schedule(context, item)
        }
    }
}

class GeneralReminderRingingActivity : Activity() {
    private var toneGenerator: ToneGenerator? = null
    private val beepHandler = Handler(Looper.getMainLooper())
    private var beepTask: Runnable? = null
    private var vibrator: Vibrator? = null
    private var id = ""
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else { @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        id = intent.getStringExtra("reminder_id") ?: ""
        val item = ReminderStore.all(this).firstOrNull { it.id == id }
        if (item == null) { finish(); return }
        val mint = Color.rgb(119, 225, 201); val gold = Color.rgb(231, 194, 126); val muted = Color.rgb(175, 187, 190)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(26), dp(34), dp(26), dp(34))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(8, 24, 28), Color.rgb(13, 35, 38), Color.rgb(10, 15, 22)))
        }
        root.addView(TextView(this).apply { text = "T I M E M A T E"; textSize = 12f; letterSpacing = .22f; gravity = Gravity.CENTER; setTextColor(mint) })
        root.addView(TextView(this).apply { text = "یادآور شما"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(muted); setPadding(0, dp(36), 0, dp(12)) })
        root.addView(TextView(this).apply { text = "◷"; textSize = 48f; gravity = Gravity.CENTER; setTextColor(mint) })
        root.addView(TextView(this).apply { text = item.title; textSize = 29f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(0, dp(16), 0, dp(8)) })
        if (item.note.isNotBlank()) root.addView(TextView(this).apply { text = item.note; textSize = 16f; gravity = Gravity.CENTER; setTextColor(gold); setPadding(0, 0, 0, dp(20)) })
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        root.addView(button("۱۰ دقیقه بعد یادآوری کن", Color.rgb(43, 43, 47), gold) { ReminderStore.snooze(this, id); finishAlert() },
            LinearLayout.LayoutParams(-1, dp(58)))
        val gap = View(this); root.addView(gap, LinearLayout.LayoutParams(1, dp(12)))
        root.addView(button("انجام شد  ✓", mint, Color.rgb(8, 25, 27)) { finishAlert() }, LinearLayout.LayoutParams(-1, dp(58)))
        setContentView(root)
        startSound(item.volume)
    }
    private fun startSound(volume: Int) {
        try {
            toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, volume.coerceIn(0, 100))
            val task = object : Runnable {
                override fun run() {
                    if (volume > 0) {
                        // Three short stopwatch-style beeps, then repeat the pattern every 15 seconds.
                        toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
                        beepHandler.postDelayed({ toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 180) }, 330L)
                        beepHandler.postDelayed({ toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 180) }, 660L)
                    }
                    beepHandler.postDelayed(this, 15_000L)
                }
            }
            beepTask = task
            task.run()
        } catch (_: Exception) { }
        try {
            vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 500), 0))
            else { @Suppress("DEPRECATION") vibrator?.vibrate(longArrayOf(0, 350, 500), 0) }
        } catch (_: Exception) { }
    }
    private fun finishAlert() {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(id.hashCode())
        moveTaskToBack(true)
        finish()
    }
    private fun button(label: String, color: Int, fg: Int, click: () -> Unit) = TextView(this).apply {
        text = label; textSize = 16f; gravity = Gravity.CENTER; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(18).toFloat() }
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    override fun onDestroy() {
                beepTask?.let { beepHandler.removeCallbacks(it) }; try { toneGenerator?.release() } catch (_: Exception) { }; toneGenerator = null; try { vibrator?.cancel() } catch (_: Exception) { }; super.onDestroy()
    }
}

class ReminderActivity : Activity() {
    private val isLightTheme get() = TimeMateTheme.isLight(this)
    private val gold get() = TimeMateTheme.gold(this)
    private val mint get() = TimeMateTheme.sage(this)
    private val bg get() = TimeMateTheme.background(this)
    private val surface get() = TimeMateTheme.surface(this)
    private val muted get() = TimeMateTheme.muted(this)
    private val fieldSurface get() = TimeMateTheme.field(this)
    private val primaryText get() = TimeMateTheme.ink(this)
    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()
    private fun text(v: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = v; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(2), dp(4), dp(2), dp(4))
    }
    private fun panel(color: Int, radius: Int = 16) = GradientDrawable().apply {
        setColor(if (isLightTheme && color != gold) surface else color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), if (isLightTheme) TimeMateTheme.border(this@ReminderActivity) else Color.rgb(48, 47, 45))
    }
    private fun button(v: String, color: Int, fg: Int, click: () -> Unit) = text(v, 14f, fg, true).apply {
        gravity = Gravity.CENTER; background = panel(color, 12); isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); showList() }

    private fun showList() {
        val scroll = ScrollView(this).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(dp(20), dp(36), dp(20), dp(30)); background = android.graphics.drawable.ColorDrawable(bg) }
        val pageHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(15))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(76, 57, 29), Color.rgb(34, 36, 39))).apply {
                cornerRadius = dp(21).toFloat()
                setStroke(dp(1), Color.rgb(139, 111, 67))
            }
            elevation = dp(5).toFloat()
        }
        pageHeader.addView(text("یادآورها", 25f, Color.WHITE, true))
        pageHeader.addView(text("کارهای مهمت را به موقع به خاطر بسپار.", 12f, Color.rgb(236, 218, 183)))
        root.addView(pageHeader, LinearLayout.LayoutParams(-1, dp(94)))
        gap(root, 16)
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = panel(if (isLightTheme) surface else Color.rgb(28, 54, 55)); TimeMateTheme.applyRaised(this, this@ReminderActivity, 18, surface) }
        info.addView(text("✦  زمانت را هوشمندانه مدیریت کن", 14f, mint, true))
        info.addView(text("برای یادآوری کارها، قرارها و برنامه‌های روزانه؛ حتی وقتی TimeMate بسته است.", 12f, primaryText))
        root.addView(info); gap(root, 20)
        root.addView(text("یادآورهای ثبت‌شده", 17f, primaryText, true)); gap(root, 10)
        val items = ReminderStore.all(this).sortedBy { if (it.enabled) ReminderStore.nextAt(it) else Long.MAX_VALUE }
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(18), dp(28), dp(18), dp(28)); background = panel(surface, 18); TimeMateTheme.applyRaised(this, this@ReminderActivity, 18, surface) }
            empty.addView(text("◷", 38f, gold, true).apply { gravity = Gravity.CENTER })
            empty.addView(text("هنوز یادآوری ثبت نکرده‌ای", 15f, primaryText, true).apply { gravity = Gravity.CENTER })
            empty.addView(text("اولین یادآورت را با دکمه زیر بساز.", 11f, muted).apply { gravity = Gravity.CENTER })
            root.addView(empty)
        } else items.forEach { item ->
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(12), dp(14), dp(12)); background = panel(surface, 17); TimeMateTheme.applyRaised(this, this@ReminderActivity, 17, surface) }
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            titleBox.addView(text(item.title, 16f, primaryText, true))
            if (item.note.isNotBlank()) titleBox.addView(text(item.note, 11f, muted))
            top.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
            val sw = Switch(this).apply { isChecked = item.enabled; buttonTintList = android.content.res.ColorStateList.valueOf(gold)
                setOnCheckedChangeListener { _, checked -> update(item.copy(enabled = checked)); if (checked && !ReminderStore.schedule(this@ReminderActivity, item.copy(enabled = true))) requestExactPermission(); showList() } }
            top.addView(sw); card.addView(top)
            val repeat = when (item.repeat) { 1 -> "هر روز"; 2 -> "هر هفته"; else -> "یک‌بار" }
            val date = SimpleDateFormat("yyyy/MM/dd  •  HH:mm", Locale.getDefault()).format(Date(if (item.enabled) ReminderStore.nextAt(item) else item.at))
            card.addView(text("$date  •  $repeat", 11f, gold))
            val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            actions.addView(button("ویرایش", Color.rgb(43, 43, 47), gold) { showEditor(item) }, LinearLayout.LayoutParams(0, dp(40), 1f))
            val spacer = View(this); actions.addView(spacer, LinearLayout.LayoutParams(dp(8), 1))
            actions.addView(button("حذف", Color.rgb(54, 35, 35), Color.rgb(240, 150, 140)) {
                LuxuryConfirmDialog.show(this@ReminderActivity, "حذف یادآور؟", "یادآور «${item.title}» حذف می‌شود و این کار قابل بازگشت نیست.", "حذف", accentColor = mint) {
                    ReminderStore.cancel(this@ReminderActivity, item.id)
                    ReminderStore.save(this@ReminderActivity, ReminderStore.all(this@ReminderActivity).filterNot { it.id == item.id })
                    showList()
                }
            }, LinearLayout.LayoutParams(0, dp(40), 1f))
            card.addView(actions); root.addView(card); gap(root, 10)
        }
        root.addView(button("＋  افزودن یادآور جدید", gold, Color.BLACK) { showEditor(null) }, LinearLayout.LayoutParams(-1, dp(56)))
        gap(root, 12)
        root.addView(text("برای هشدار دقیق، مجوز اعلان‌ها و آلارم دقیق اندروید را فعال نگه دار.", 10f, muted).apply { gravity = Gravity.CENTER })
        scroll.addView(root); setContentView(scroll)
    }

    private fun update(item: GeneralReminder) {
        val all = ReminderStore.all(this); val i = all.indexOfFirst { it.id == item.id }
        if (i >= 0) all[i] = item else all.add(item)
        ReminderStore.save(this, all)
    }
    private fun gap(parent: LinearLayout, h: Int) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(h))) }

    private fun showEditor(existing: GeneralReminder?) {
        val now = Calendar.getInstance()
        val selected = Calendar.getInstance().apply { timeInMillis = existing?.at ?: now.timeInMillis; if (existing == null) add(Calendar.MINUTE, 10) }
        var repeat = existing?.repeat ?: 0
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_RTL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
        val scroller = ScrollView(this).apply { addView(box); isVerticalScrollBarEnabled = false }
        fun caption(s: String) { box.addView(text(s, 12f, gold, true)); gap(box, 4) }
        fun field(hint: String, value: String = "") = EditText(this).apply {
            this.hint = hint; setText(value); textSize = 14f; setTextColor(primaryText); setHintTextColor(muted)
            setSingleLine(true); setPadding(dp(12), dp(10), dp(12), dp(10)); background = panel(Color.rgb(34, 35, 40), 11)
            TimeMateTheme.applyInset(this, this@ReminderActivity, 11, fieldSurface)
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        caption("عنوان یادآور")
        val title = field("مثلاً جلسه، تماس، پرداخت قبض", existing?.title ?: "")
        box.addView(title, LinearLayout.LayoutParams(-1, dp(48))); gap(box, 10)
        caption("توضیحات (اختیاری)")
        val note = field("جزئیات یا یادداشت کوتاه", existing?.note ?: "")
        box.addView(note, LinearLayout.LayoutParams(-1, dp(48))); gap(box, 12)
        caption(if (TimeMateCalendarUi.isEnglish(this)) "Date" else "تاریخ")
        lateinit var dateButton: TextView
        dateButton = button(TimeMateCalendarUi.formatDate(this, selected.timeInMillis), if (isLightTheme) fieldSurface else Color.rgb(35, 67, 78), if (isLightTheme) primaryText else Color.rgb(157, 229, 220)) {
            TimeMateCalendarUi.show(this, selected.timeInMillis) { chosen ->
                selected.timeInMillis = chosen
                dateButton.text = TimeMateCalendarUi.formatDate(this, selected.timeInMillis)
            }
        }
        dateButton.textSize = 18f
        dateButton.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        TimeMateTheme.applyInset(dateButton, this, 12, fieldSurface)
        box.addView(dateButton, LinearLayout.LayoutParams(-1, dp(58))); gap(box, 10)
        caption("ساعت")
        lateinit var timeButton: TextView
        timeButton = button(String.format(Locale.US, "%02d:%02d", selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE)), if (isLightTheme) fieldSurface else Color.rgb(58, 48, 82), if (isLightTheme) primaryText else Color.rgb(211, 190, 255)) {
            TimePickerDialog(this, { _, h, m -> selected.set(Calendar.HOUR_OF_DAY, h); selected.set(Calendar.MINUTE, m); timeButton.text = String.format(Locale.US, "%02d:%02d", h, m) },
                selected.get(Calendar.HOUR_OF_DAY), selected.get(Calendar.MINUTE), true).show()
        }
        timeButton.textSize = 22f
        timeButton.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        TimeMateTheme.applyInset(timeButton, this, 12, fieldSurface)
        box.addView(timeButton, LinearLayout.LayoutParams(-1, dp(60))); gap(box, 12)
        caption("تکرار")
        val group = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val once = RadioButton(this).apply { text = "فقط یک‌بار"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(mint); id = View.generateViewId() }
        val daily = RadioButton(this).apply { text = "هر روز"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(mint); id = View.generateViewId() }
        val weekly = RadioButton(this).apply { text = "هر هفته"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(mint); id = View.generateViewId() }
        group.addView(once); group.addView(daily); group.addView(weekly); group.check(when (repeat) { 1 -> daily.id; 2 -> weekly.id; else -> once.id })
        group.setOnCheckedChangeListener { _, checked -> repeat = when (checked) { daily.id -> 1; weekly.id -> 2; else -> 0 } }
        box.addView(group)
        var volume = existing?.volume ?: 65
        caption(if (TimeMateCalendarUi.isEnglish(this)) "Alert volume" else "بلندی صدای بیپ")
        val volumeLabel = text("$volume٪", 16f, primaryText, true).apply { gravity = Gravity.CENTER }
        box.addView(volumeLabel, LinearLayout.LayoutParams(-1, dp(28)))
        val volumeSeek = SeekBar(this).apply {
            max = 100
            progress = volume
            progressTintList = android.content.res.ColorStateList.valueOf(gold)
            thumbTintList = android.content.res.ColorStateList.valueOf(gold)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    volume = progress
                    volumeLabel.text = "$progress٪"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        box.addView(volumeSeek, LinearLayout.LayoutParams(-1, dp(42)))
        gap(box, 14)

        lateinit var dialog: AlertDialog
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        fun footerAction(label: String, fill: Int, foreground: Int, outline: Int, click: () -> Unit): TextView =
            TextView(this).apply {
                text = label; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER; setTextColor(foreground)
                background = GradientDrawable().apply {
                    setColor(fill); cornerRadius = dp(14).toFloat()
                    setStroke(dp(1), outline)
                }
                isClickable = true; isFocusable = true; setOnClickListener { click() }
                setPadding(dp(8), dp(12), dp(8), dp(12))
            }
        val cancelAction = footerAction("انصراف", Color.rgb(34, 36, 41), mint, Color.rgb(67, 104, 96)) { dialog.dismiss() }
        val saveAction = footerAction("ثبت یادآور  ✓", gold, Color.rgb(20, 20, 20), gold) {
            val label = title.text.toString().trim()
            if (label.isBlank()) { title.error = "عنوان یادآور را وارد کن"; return@footerAction }
            selected.set(Calendar.SECOND, 0); selected.set(Calendar.MILLISECOND, 0)
            if (repeat == 0 && selected.timeInMillis <= System.currentTimeMillis()) {
                Toast.makeText(this, "زمان یادآور باید در آینده باشد", Toast.LENGTH_LONG).show()
                return@footerAction
            }
            val item = GeneralReminder(existing?.id ?: UUID.randomUUID().toString(), label,
                note.text.toString().trim(), selected.timeInMillis, repeat, true, volume)
            update(item)
            if (!ReminderStore.schedule(this, item)) requestExactPermission()
            Toast.makeText(this, "یادآور ذخیره شد", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            showList()
        }
        actions.addView(cancelAction, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(7) })
        actions.addView(saveAction, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(7) })
        box.addView(actions, LinearLayout.LayoutParams(-1, dp(50)))
        dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "یادآور جدید" else "ویرایش یادآور")
            .setView(scroller).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply {
                setColor(bg); cornerRadius = dp(20).toFloat()
                setStroke(dp(1), Color.rgb(91, 76, 52))
            })
        }
        dialog.show()
        LuxuryConfirmDialog.style(dialog, this)
    }
    private fun requestExactPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) LuxuryConfirmDialog.show(this, "فعال‌سازی هشدار دقیق",
                "برای اجرای یادآور در زمان تعیین‌شده، اجازه هشدار دقیق اندروید را فعال کن.",
                "فعال‌سازی", cancelText = "بعداً", symbol = "⏱") {
                try { startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))) } catch (_: Exception) { }
            }
        }
    }
}
