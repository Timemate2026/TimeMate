package com.timemate.app

import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal data class MedicationReminder(
    val id: String,
    val name: String,
    val dose: String,
    val startAt: Long,
    val intervalMinutes: Int,
    val endMode: Int,
    val endCount: Int,
    val endAt: Long,
    val occurrenceIndex: Int = 0,
    val enabled: Boolean = true
)

internal object MedicationReminderStore {
    private const val PREFS = "timemate_medication_reminders"
    private const val KEY = "items"
    const val ACTION_FIRE = "com.timemate.app.MEDICATION_REMINDER"

    fun all(context: Context): MutableList<MedicationReminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val result = mutableListOf<MedicationReminder>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                result.add(MedicationReminder(
                    o.optString("id"), o.optString("name"), o.optString("dose"),
                    o.optLong("startAt"), o.optInt("intervalMinutes", 480),
                    o.optInt("endMode", 0), o.optInt("endCount", 0), o.optLong("endAt"),
                    o.optInt("occurrenceIndex", 0), o.optBoolean("enabled", true)
                ))
            }
        } catch (_: Exception) { }
        return result
    }

    fun save(context: Context, items: List<MedicationReminder>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject()
                .put("id", item.id).put("name", item.name).put("dose", item.dose)
                .put("startAt", item.startAt).put("intervalMinutes", item.intervalMinutes)
                .put("endMode", item.endMode).put("endCount", item.endCount)
                .put("endAt", item.endAt).put("occurrenceIndex", item.occurrenceIndex)
                .put("enabled", item.enabled))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, array.toString()).apply()
    }

    fun schedule(context: Context, item: MedicationReminder): Boolean {
        if (!item.enabled) {
            cancel(context, item.id)
            return true
        }
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !manager.canScheduleExactAlarms()) return false
        val pending = pendingIntent(context, item.id)
        val nextAt = item.startAt + item.intervalMinutes.toLong() * 60_000L * item.occurrenceIndex
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAt, pending)
        return true
    }

    fun cancel(context: Context, id: String) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(pendingIntent(context, id))
    }

    private fun pendingIntent(context: Context, id: String): PendingIntent {
        val intent = Intent(context, MedicationAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra("reminder_id", id)
        }
        return PendingIntent.getBroadcast(
            context, id.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun scheduleAll(context: Context) {
        all(context).filter { it.enabled }.forEach { schedule(context, it) }
    }
}

class MedicationReminderActivity : Activity() {
    private val bg = Color.rgb(12, 13, 16)
    private val surface = Color.rgb(29, 34, 42)
    private val gold = Color.rgb(244, 194, 92)
    private val muted = Color.rgb(190, 199, 211)
    private val fieldSurface = Color.rgb(43, 51, 62)
    private val accentMint = Color.rgb(111, 218, 199)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 71)
        }
        showList()
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()) {
            MedicationReminderStore.scheduleAll(this)
        }
    }

    private fun showList() {
        val items = MedicationReminderStore.all(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("‹  بازگشت", 15f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(text("TIMEMATE", 13f, muted, true, Gravity.END))
        root.addView(header)
        gap(root, 25)
        root.addView(text("یادآور دارو", 27f, Color.WHITE, true, Gravity.START))
        root.addView(text("نام دارو و فاصله مصرف را ثبت کن؛ زمان‌های بعدی خودکار تنظیم می‌شوند.", 12f, muted, false, Gravity.START))
        gap(root, 18)

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(Color.rgb(28, 54, 55), 16)
        }
        info.addView(text("✦  یادآوری هوشمند", 14f, accentMint, true, Gravity.START))
        info.addView(text("فاصله و زمان را دقیقاً مطابق دستور پزشک یا داروساز وارد کن. TimeMate برنامه درمانی یا مقدار مصرف را پیشنهاد نمی‌کند.", 12f, Color.rgb(225, 241, 238), false, Gravity.START))
        root.addView(info, match())
        gap(root, 22)

        root.addView(text("یادآورهای ثبت‌شده", 17f, Color.WHITE, true, Gravity.START))
        gap(root, 10)
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(30), dp(18), dp(30))
                background = rounded(surface, 18)
            }
            empty.addView(text("💊", 38f, gold, true, Gravity.CENTER))
            empty.addView(text("هنوز یادآور دارویی نداری", 15f, Color.WHITE, true, Gravity.CENTER))
            empty.addView(text("با دکمه زیر اولین یادآور را بساز.", 11f, muted, false, Gravity.CENTER))
            root.addView(empty, match())
        } else {
            items.forEach { item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(15), dp(13), dp(15), dp(13))
                    background = rounded(surface, 17)
                }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                titleBox.addView(text(item.name, 16f, Color.WHITE, true, Gravity.START))
                if (item.dose.isNotBlank()) titleBox.addView(text("مقدار ثبت‌شده: ${item.dose}", 11f, muted, false, Gravity.START))
                top.addView(titleBox, LinearLayout.LayoutParams(0, -2, 1f))
                val toggle = Switch(this).apply {
                    isChecked = item.enabled
                    buttonTintList = android.content.res.ColorStateList.valueOf(gold)
                    setOnCheckedChangeListener { _, checked ->
                        val current = MedicationReminderStore.all(this@MedicationReminderActivity)
                        val index = current.indexOfFirst { it.id == item.id }
                        if (index >= 0) {
                            current[index] = current[index].copy(enabled = checked)
                            MedicationReminderStore.save(this@MedicationReminderActivity, current)
                            if (checked) {
                                if (!MedicationReminderStore.schedule(this@MedicationReminderActivity, current[index])) requestExactAlarmPermission()
                            } else MedicationReminderStore.cancel(this@MedicationReminderActivity, item.id)
                        }
                        showList()
                    }
                }
                top.addView(toggle)
                card.addView(top)
                val intervalText = if (item.intervalMinutes % 60 == 0) "هر ${item.intervalMinutes / 60} ساعت" else "هر ${item.intervalMinutes} دقیقه"
                val nextAt = item.startAt + item.intervalMinutes.toLong() * 60_000L * item.occurrenceIndex
                card.addView(text("$intervalText  •  نوبت بعد: ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nextAt))}", 11f, gold, false, Gravity.START))
                val endText = when (item.endMode) {
                    1 -> "پایان پس از ${item.endCount} نوبت"
                    2 -> "پایان در ${SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(item.endAt))}"
                    else -> "تا زمان غیرفعال‌سازی دستی"
                }
                card.addView(text(endText, 10f, muted, false, Gravity.START))
                gap(card, 9)
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                actions.addView(action("ویرایش", Color.rgb(43, 43, 47), gold) { showEditor(item) }, LinearLayout.LayoutParams(0, dp(40), 1f))
                actions.addView(space(8))
                actions.addView(action("حذف", Color.rgb(54, 35, 35), Color.rgb(240, 150, 140)) {
                    AlertDialog.Builder(this).setMessage("یادآور «${item.name}» حذف شود؟")
                        .setNegativeButton("انصراف", null)
                        .setPositiveButton("حذف") { _, _ ->
                            MedicationReminderStore.cancel(this, item.id)
                            val current = MedicationReminderStore.all(this).filterNot { it.id == item.id }
                            MedicationReminderStore.save(this, current)
                            showList()
                        }.show()
                }, LinearLayout.LayoutParams(0, dp(40), 1f))
                card.addView(actions)
                root.addView(card, match())
                gap(root, 10)
            }
        }

        root.addView(action("＋  افزودن یادآور دارو", gold, Color.BLACK) { showEditor(null) }, LinearLayout.LayoutParams(-1, dp(56)))
        gap(root, 12)
        root.addView(text("هشدارها با زمان‌بندی دقیق اندروید ثبت می‌شوند؛ برای تحویل دقیق، مجوز آلارم و اعلان باید فعال باشد.", 10f, muted, false, Gravity.CENTER))
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun showEditor(existing: MedicationReminder?) {
        var startHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        var startMinute = Calendar.getInstance().get(Calendar.MINUTE)
        var endAt = existing?.endAt ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 0) }.timeInMillis
        var endMode = existing?.endMode ?: 0
        var selectedEndDate = Calendar.getInstance().apply { timeInMillis = existing?.endAt ?: endAt }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val scroller = ScrollView(this).apply { addView(box); isVerticalScrollBarEnabled = false }
        fun field(hintText: String, value: String = "", numeric: Boolean = false): EditText {
            return EditText(this).apply {
                hint = hintText
                setText(value)
                textSize = 14f
                setTextColor(Color.WHITE)
                setHintTextColor(muted)
                setSingleLine(true)
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(fieldSurface, 11)
            }
        }
        fun caption(value: String) { box.addView(text(value, 12f, gold, true, Gravity.START)); gap(box, 5) }
        caption("نام دارو")
        val nameInput = field("مثلاً نام دارو", existing?.name ?: "")
        box.addView(nameInput, match()); gap(box, 12)
        caption("مقدار یا دوز (اختیاری)")
        val doseInput = field("مثلاً یک قرص؛ مطابق نسخه", existing?.dose ?: "")
        box.addView(doseInput, match()); gap(box, 12)
        caption("فاصله بین نوبت‌ها")
        val intervalInput = field("عدد فاصله", (existing?.intervalMinutes?.let { if (it % 60 == 0) (it / 60).toString() else it.toString() } ?: "8"), true)
        box.addView(intervalInput, match())
        val unitGroup = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        val minuteRadio = RadioButton(this).apply { text = "دقیقه"; setTextColor(Color.WHITE); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val hourRadio = RadioButton(this).apply { text = "ساعت"; setTextColor(Color.WHITE); id = View.generateViewId() }
        unitGroup.addView(minuteRadio); unitGroup.addView(hourRadio)
        val initiallyHours = existing == null || existing.intervalMinutes % 60 == 0
        unitGroup.check(if (initiallyHours) hourRadio.id else minuteRadio.id)
        box.addView(unitGroup); gap(box, 12)

        caption("ساعت اولین یادآوری")
        lateinit var startButton: TextView
        startButton = action("◷  ${String.format(Locale.US, "%02d:%02d", existing?.let { Calendar.getInstance().apply { timeInMillis = it.startAt }.get(Calendar.HOUR_OF_DAY) } ?: startHour, existing?.let { Calendar.getInstance().apply { timeInMillis = it.startAt }.get(Calendar.MINUTE) } ?: startMinute)}", Color.rgb(43, 43, 47), gold) {
            TimePickerDialog(this, { _, h, m ->
                startHour = h; startMinute = m
                startButton.text = String.format(Locale.US, "◷  %02d:%02d", h, m)
            }, startHour, startMinute, true).show()
        }
        if (existing != null) {
            val c = Calendar.getInstance().apply { timeInMillis = existing.startAt }
            startHour = c.get(Calendar.HOUR_OF_DAY); startMinute = c.get(Calendar.MINUTE)
            startButton.text = String.format(Locale.US, "◷  %02d:%02d", startHour, startMinute)
        }
        box.addView(startButton, LinearLayout.LayoutParams(-1, dp(44))); gap(box, 14)

        caption("شرط پایان یادآور")
        val endGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val forever = RadioButton(this).apply { text = "تا وقتی خودم غیرفعالش کنم"; setTextColor(Color.WHITE); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val countOption = RadioButton(this).apply { text = "پس از تعداد مشخصی نوبت"; setTextColor(Color.WHITE); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val dateOption = RadioButton(this).apply { text = "در تاریخ مشخص"; setTextColor(Color.WHITE); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        endGroup.addView(forever); endGroup.addView(countOption); endGroup.addView(dateOption)
        endGroup.check(when (endMode) { 1 -> countOption.id; 2 -> dateOption.id; else -> forever.id })
        endGroup.setOnCheckedChangeListener { _, checked ->
            endMode = when (checked) { countOption.id -> 1; dateOption.id -> 2; else -> 0 }
        }
        box.addView(endGroup)
        val countInput = field("تعداد کل نوبت‌ها", (existing?.endCount?.takeIf { it > 0 } ?: 10).toString(), true)
        box.addView(countInput, match()); gap(box, 8)
        lateinit var dateButton: TextView
        dateButton = action("انتخاب تاریخ پایان", Color.rgb(43, 43, 47), gold) {
            DatePickerDialog(this, { _, y, m, d ->
                selectedEndDate.set(y, m, d, 23, 59, 0)
                endAt = selectedEndDate.timeInMillis
                dateButton.text = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(endAt))
            }, selectedEndDate.get(Calendar.YEAR), selectedEndDate.get(Calendar.MONTH), selectedEndDate.get(Calendar.DAY_OF_MONTH)).show()
        }
        dateButton.text = SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(endAt))
        box.addView(dateButton, LinearLayout.LayoutParams(-1, dp(42)))
        gap(box, 10)
        box.addView(text("زمان‌بندی فقط یادآور است و جایگزین دستور پزشک یا داروساز نیست.", 10f, muted, false, Gravity.START))

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "یادآور جدید" else "ویرایش یادآور")
            .setView(scroller)
            .setNegativeButton("انصراف", null)
            .setPositiveButton("ذخیره", null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.decorView?.setBackgroundColor(bg)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(gold)
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(accentMint)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = nameInput.text.toString().trim()
                val amount = intervalInput.text.toString().toIntOrNull()
                val count = countInput.text.toString().toIntOrNull() ?: 0
                val minutes = if (unitGroup.checkedRadioButtonId == hourRadio.id) (amount ?: 0) * 60 else (amount ?: 0)
                if (name.isBlank()) { nameInput.error = "نام دارو را وارد کن"; return@setOnClickListener }
                if (amount == null || minutes !in 1..10080) { intervalInput.error = "فاصله باید بین ۱ دقیقه تا ۷ روز باشد"; return@setOnClickListener }
                if (endMode == 1 && count !in 1..10000) { countInput.error = "تعداد نوبت معتبر وارد کن"; return@setOnClickListener }
                val start = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, startHour); set(Calendar.MINUTE, startMinute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                    if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
                }.timeInMillis
                if (endMode == 2 && endAt < start) { Toast.makeText(this, "تاریخ پایان باید بعد از اولین یادآوری باشد", Toast.LENGTH_LONG).show(); return@setOnClickListener }
                val id = existing?.id ?: java.util.UUID.randomUUID().toString()
                val reminder = MedicationReminder(id, name, doseInput.text.toString().trim(), start, minutes, endMode, count, endAt, 0, true)
                val current = MedicationReminderStore.all(this)
                val index = current.indexOfFirst { it.id == id }
                if (index >= 0) current[index] = reminder else current.add(reminder)
                MedicationReminderStore.save(this, current)
                if (!MedicationReminderStore.schedule(this, reminder)) requestExactAlarmPermission()
                Toast.makeText(this, "یادآور ذخیره شد", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
                showList()
            }
        }
        dialog.show()
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!manager.canScheduleExactAlarms()) {
                Toast.makeText(this, "برای هشدار دقیق، مجوز آلارم را فعال کن.", Toast.LENGTH_LONG).show()
                try {
                    startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                } catch (_: Exception) { }
            }
        }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean, gravityValue: Int): TextView =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color); gravity = gravityValue
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }

    private fun action(value: String, color: Int, foreground: Int, onClick: () -> Unit): TextView =
        text(value, 13f, foreground, true, Gravity.CENTER).apply {
            background = rounded(color, 12); isClickable = true; isFocusable = true; setOnClickListener { onClick() }
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), Color.rgb(48, 47, 45))
    }
    private fun gap(parent: LinearLayout, height: Int) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height))) }
    private fun space(width: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(width), 1) }
    private fun match() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

class MedicationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            MedicationReminderStore.scheduleAll(context)
            val alarmSchedulesReady = AlarmScheduler.scheduleAll(context, force = true, cancelSnoozes = true)
            context.getSharedPreferences("timemate_alarms", Context.MODE_PRIVATE).edit()
                .putBoolean("pending_alarm_reschedule", !alarmSchedulesReady).apply()
            return
        }
        if (intent?.action != MedicationReminderStore.ACTION_FIRE) return
        val id = intent.getStringExtra("reminder_id") ?: return
        val items = MedicationReminderStore.all(context)
        val index = items.indexOfFirst { it.id == id && it.enabled }
        if (index < 0) return
        val item = items[index]
        showNotification(context, item)
        val completed = item.occurrenceIndex + 1
        val nextAt = item.startAt + item.intervalMinutes.toLong() * 60_000L * completed
        val shouldStop = (item.endMode == 1 && completed >= item.endCount) ||
            (item.endMode == 2 && nextAt > item.endAt)
        val updated = if (shouldStop) item.copy(occurrenceIndex = completed, enabled = false)
            else item.copy(occurrenceIndex = completed)
        items[index] = updated
        MedicationReminderStore.save(context, items)
        if (updated.enabled) MedicationReminderStore.schedule(context, updated)
    }

    private fun showNotification(context: Context, item: MedicationReminder) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "medication_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "یادآور دارو", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "هشدار زمان یادآوری دارو"
                enableVibration(true)
                setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI,
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
            }
            manager.createNotificationChannel(channel)
        }
        val open = PendingIntent.getActivity(
            context, item.id.hashCode(),
            Intent(context, MedicationReminderActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            android.app.Notification.Builder(context)
        }.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("زمان یادآوری دارو 💊")
            .setContentText(if (item.dose.isBlank()) item.name else "${item.name} • ${item.dose}")
            .setStyle(android.app.Notification.BigTextStyle().bigText("یادآوری ثبت‌شده برای ${item.name}. طبق دستور پزشک یا داروساز عمل کن."))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(android.app.Notification.CATEGORY_ALARM)
            .setPriority(android.app.Notification.PRIORITY_MAX)
            .setDefaults(android.app.Notification.DEFAULT_SOUND or android.app.Notification.DEFAULT_VIBRATE)
            .build()
        manager.notify(item.id.hashCode(), notification)
    }
}
