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
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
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
    val enabled: Boolean = true,
    val gradual: Boolean = true,
    val soundUri: String = "",
    val soundName: String = "پیش‌فرض"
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
                    o.optInt("occurrenceIndex", 0), o.optBoolean("enabled", true),
                    o.optBoolean("gradual", true), o.optString("soundUri", ""), o.optString("soundName", "پیش‌فرض")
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
                .put("enabled", item.enabled).put("gradual", item.gradual)
                .put("soundUri", item.soundUri).put("soundName", item.soundName))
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
    private var editorSoundUri: String = ""
    private var editorSoundName: String = "پیش‌فرض"
    private var editorSoundButton: TextView? = null
    private val soundPickerRequest = 7301
    private val isLightTheme get() = TimeMateTheme.isLight(this)
    private val bg get() = TimeMateTheme.background(this)
    private val surface get() = TimeMateTheme.surface(this)
    private val gold get() = TimeMateTheme.gold(this)
    private val muted get() = TimeMateTheme.muted(this)
    private val fieldSurface get() = TimeMateTheme.field(this)
    private val accentMint get() = TimeMateTheme.sage(this)
    private val primaryText get() = TimeMateTheme.ink(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = if (isLightTheme)
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        showList()
        requestNotificationPermissionIfNeeded()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == soundPickerRequest && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
            editorSoundUri = uri.toString()
            editorSoundName = try { RingtoneManager.getRingtone(this, uri)?.getTitle(this) ?: "آهنگ انتخاب‌شده" } catch (_: Exception) { "آهنگ انتخاب‌شده" }
            editorSoundButton?.text = "♫  $editorSoundName"
        }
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
            setPadding(dp(20), dp(36), dp(20), dp(28))
        }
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
        pageHeader.addView(text("یادآور دارو", 25f, Color.WHITE, true, Gravity.START))
        pageHeader.addView(text("نام دارو و فاصله مصرف را ثبت کن؛ زمان‌های بعدی خودکار تنظیم می‌شوند.", 12f, Color.rgb(236, 218, 183), false, Gravity.START))
        root.addView(pageHeader, LinearLayout.LayoutParams(-1, dp(94)))
        gap(root, 18)

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(13), dp(15), dp(13))
            background = rounded(if (isLightTheme) surface else Color.rgb(28, 54, 55), 16)
            TimeMateTheme.applyRaised(this, this@MedicationReminderActivity, 16, surface)
        }
        info.addView(text("✦  یادآوری هوشمند", 14f, accentMint, true, Gravity.START))
        info.addView(text("فاصله و زمان را دقیقاً مطابق دستور پزشک یا داروساز وارد کن. TimeMate برنامه درمانی یا مقدار مصرف را پیشنهاد نمی‌کند.", 12f, if (isLightTheme) primaryText else Color.rgb(225, 241, 238), false, Gravity.START))
        root.addView(info, match())
        gap(root, 22)

        root.addView(text("یادآورهای ثبت‌شده", 17f, primaryText, true, Gravity.START))
        gap(root, 10)
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(30), dp(18), dp(30))
                background = rounded(surface, 18)
                TimeMateTheme.applyRaised(this, this@MedicationReminderActivity, 18, surface)
            }
            empty.addView(text("💊", 38f, gold, true, Gravity.CENTER))
            empty.addView(text("هنوز یادآور دارویی نداری", 15f, primaryText, true, Gravity.CENTER))
            empty.addView(text("با دکمه زیر اولین یادآور را بساز.", 11f, muted, false, Gravity.CENTER))
            root.addView(empty, match())
        } else {
            items.forEach { item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(15), dp(13), dp(15), dp(13))
                    background = rounded(surface, 17)
                    TimeMateTheme.applyRaised(this, this@MedicationReminderActivity, 17, surface)
                }
                val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                titleBox.addView(text(item.name, 16f, primaryText, true, Gravity.START))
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
                    LuxuryConfirmDialog.show(
                        context = this,
                        title = "حذف یادآور دارو؟",
                        message = "یادآور «${item.name}» و زمان‌بندی تکرارشونده آن حذف می‌شود. این کار قابل بازگشت نیست.",
                        positiveText = "حذف یادآور",
                        accentColor = accentMint
                    ) {
                        MedicationReminderStore.cancel(this, item.id)
                        val current = MedicationReminderStore.all(this).filterNot { it.id == item.id }
                        MedicationReminderStore.save(this, current)
                        showList()
                    }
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
        editorSoundUri = existing?.soundUri ?: ""
        editorSoundName = existing?.soundName ?: "پیش‌فرض"
        if (editorSoundUri.isNotBlank()) editorSoundName = try { RingtoneManager.getRingtone(this, Uri.parse(editorSoundUri))?.getTitle(this) ?: "آهنگ گوشی" } catch (_: Exception) { "آهنگ گوشی" }
        var startHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        var startMinute = Calendar.getInstance().get(Calendar.MINUTE)
        var endAt = existing?.endAt ?: Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 7); set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 0) }.timeInMillis
        var endMode = existing?.endMode ?: 0
        var selectedEndDate = Calendar.getInstance().apply { timeInMillis = existing?.endAt ?: endAt }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val scroller = ScrollView(this).apply { addView(box); isVerticalScrollBarEnabled = false }
        fun field(hintText: String, value: String = "", numeric: Boolean = false): EditText {
            return EditText(this).apply {
                hint = hintText
                setText(value)
                textSize = 18f
                minHeight = dp(58)
                setTextColor(primaryText)
                setHintTextColor(muted)
                setSingleLine(true)
                inputType = if (numeric) InputType.TYPE_CLASS_NUMBER else InputType.TYPE_CLASS_TEXT
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = rounded(fieldSurface, 11)
                TimeMateTheme.applyInset(this, this@MedicationReminderActivity, 11, fieldSurface)
            }
        }
        fun caption(value: String) { box.addView(text(value, 16f, gold, true, Gravity.START)); gap(box, 7) }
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
        val minuteRadio = RadioButton(this).apply { text = "دقیقه"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val hourRadio = RadioButton(this).apply { text = "ساعت"; setTextColor(primaryText); id = View.generateViewId() }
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
        startButton.textSize = 21f
        box.addView(startButton, LinearLayout.LayoutParams(-1, dp(62))); gap(box, 16)

        caption("صدای آلارم")
        editorSoundButton = action("♫  $editorSoundName   تغییر صدا", if (isLightTheme) Color.rgb(43, 43, 47) else Color.rgb(70, 77, 88), if (isLightTheme) gold else Color.rgb(255, 224, 160)) {
            val choices = arrayOf("♪  آهنگ‌های داخلی TimeMate", "▣  انتخاب آهنگ از گوشی", "◉  صدای پیش‌فرض گوشی", "خاموش")
            val choiceAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, choices) {
                override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
                    val row = super.getView(position, convertView, parent) as TextView
                    row.setTextColor(if (isLightTheme) Color.rgb(45, 42, 36) else Color.WHITE)
                    row.setBackgroundColor(if (isLightTheme) Color.WHITE else Color.rgb(38, 40, 47))
                    row.setPadding(dp(20), dp(14), dp(20), dp(14))
                    row.textSize = 15f
                    return row
                }
            }
            val dialog = AlertDialog.Builder(this).setTitle("انتخاب موسیقی آلارم")
                .setAdapter(choiceAdapter) { dialog, which ->
                    when (which) {
                        0 -> showMedicationBuiltInMusicPicker { selectedName ->
                            editorSoundName = selectedName
                            editorSoundUri = ""
                            editorSoundButton?.text = "♫  $editorSoundName   تغییر صدا"
                        }
                        1 -> {
                            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*"
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            }
                            try { startActivityForResult(picker, soundPickerRequest) }
                            catch (_: Exception) { Toast.makeText(this, "امکان باز کردن انتخاب‌گر فایل صوتی وجود ندارد", Toast.LENGTH_LONG).show() }
                        }
                        2 -> { editorSoundName = "پیش‌فرض"; editorSoundUri = ""; editorSoundButton?.text = "♫  پیش‌فرض گوشی   تغییر صدا" }
                        3 -> { editorSoundName = "بی‌صدا"; editorSoundUri = ""; editorSoundButton?.text = "♫  بی‌صدا   تغییر صدا" }
                    }
                    dialog.dismiss()
                }.create()
            dialog.show()
            LuxuryConfirmDialog.style(dialog, this)
        }
        editorSoundButton?.text = "♫  $editorSoundName   تغییر صدا"
        editorSoundButton?.textSize = 17f
        box.addView(editorSoundButton, LinearLayout.LayoutParams(-1, dp(60)))
        box.addView(text("از آهنگ‌های داخلی، فایل‌های گوشی یا صدای پیش‌فرض انتخاب کن.", 12f, muted, false, Gravity.START))
        gap(box, 10)
        val gradualCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = rounded(surface, 15)
            TimeMateTheme.applyRaised(this, this@MedicationReminderActivity, 15, surface)
        }
        gradualCard.addView(text("افزایش تدریجی صدای آلارم", 15f, gold, true, Gravity.START))
        val gradualSwitch = Switch(this).apply {
            text = "صدا طی ۳۰ ثانیه به‌تدریج زیاد شود"
            setTextColor(primaryText)
            buttonTintList = android.content.res.ColorStateList.valueOf(accentMint)
            isChecked = existing?.gradual ?: true
            textSize = 15f
        }
        gradualCard.addView(gradualSwitch, LinearLayout.LayoutParams(-1, dp(54)))
        box.addView(gradualCard, match())
        gap(box, 16)

        caption("شرط پایان یادآور")
        val endOptions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val forever = RadioButton(this).apply { text = "تا وقتی خودم غیرفعالش کنم"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val countOption = RadioButton(this).apply { text = "پس از تعداد مشخصی نوبت"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }
        val dateOption = RadioButton(this).apply { text = "در تاریخ مشخص"; setTextColor(primaryText); buttonTintList = android.content.res.ColorStateList.valueOf(accentMint); id = View.generateViewId() }

        fun optionCard(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(10), dp(13), dp(10))
            background = rounded(surface, 14)
            TimeMateTheme.applyRaised(this, this@MedicationReminderActivity, 14, surface)
        }

        val countInput = field("تعداد کل نوبت‌ها", (existing?.endCount?.takeIf { it > 0 } ?: 10).toString(), true)
        val countCard = optionCard().apply {
            addView(text("تعداد کل نوبت‌ها", 13f, muted, true, Gravity.START))
            addView(countInput, match())
        }
        lateinit var dateButton: TextView
        dateButton = action(if (TimeMateCalendarUi.isEnglish(this)) "Choose end date" else "انتخاب تاریخ پایان", Color.rgb(43, 43, 47), gold) {
            TimeMateCalendarUi.show(this, selectedEndDate.timeInMillis) { chosen ->
                selectedEndDate.timeInMillis = chosen
                selectedEndDate.set(Calendar.HOUR_OF_DAY, 23)
                selectedEndDate.set(Calendar.MINUTE, 59)
                selectedEndDate.set(Calendar.SECOND, 0)
                endAt = selectedEndDate.timeInMillis
                dateButton.text = TimeMateCalendarUi.formatDate(this, endAt)
            }
        }
        dateButton.text = TimeMateCalendarUi.formatDate(this, endAt)
        dateButton.textSize = 19f
        val dateCard = optionCard().apply {
            addView(text("تاریخ پایان", 13f, muted, true, Gravity.START))
            addView(dateButton, LinearLayout.LayoutParams(-1, dp(58)))
        }

        endOptions.addView(forever)
        endOptions.addView(countOption)
        endOptions.addView(countCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(7) })
        endOptions.addView(dateOption)
        endOptions.addView(dateCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        box.addView(endOptions, match())

        fun updateEndOptionCards() {
            // These controls are deliberately kept mutually exclusive, just like a single radio group.
            forever.isChecked = endMode == 0
            countOption.isChecked = endMode == 1
            dateOption.isChecked = endMode == 2
            countCard.visibility = if (endMode == 1) View.VISIBLE else View.GONE
            dateCard.visibility = if (endMode == 2) View.VISIBLE else View.GONE
        }
        forever.setOnClickListener {
            endMode = 0
            updateEndOptionCards()
        }
        countOption.setOnClickListener {
            endMode = 1
            updateEndOptionCards()
        }
        dateOption.setOnClickListener {
            endMode = 2
            updateEndOptionCards()
        }
        updateEndOptionCards()
        gap(box, 10)
        box.addView(text("زمان‌بندی فقط یادآور است و جایگزین دستور پزشک یا داروساز نیست.", 10f, muted, false, Gravity.START))

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "یادآور جدید" else "ویرایش یادآور")
            .setView(scroller)
            .create()
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val saveButton = TextView(this).apply {
            text = "ذخیره"
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-bold", android.graphics.Typeface.NORMAL)
            setTextColor(Color.rgb(34, 31, 25))
            background = GradientDrawable().apply {
                setColor(TimeMateTheme.gold(this@MedicationReminderActivity))
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), TimeMateTheme.gold(this@MedicationReminderActivity))
            }
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
        }
        val cancelButton = TextView(this).apply {
            text = "انصراف"
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setTextColor(primaryText)
            background = GradientDrawable().apply {
                setColor(surface)
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), TimeMateTheme.border(this@MedicationReminderActivity))
            }
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
        }
        footer.addView(cancelButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        footer.addView(View(this), LinearLayout.LayoutParams(dp(10), 1))
        footer.addView(saveButton, LinearLayout.LayoutParams(0, dp(48), 1f))
        box.addView(footer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        saveButton.setOnClickListener {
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
            val reminder = MedicationReminder(id, name, doseInput.text.toString().trim(), start, minutes, endMode, count, endAt, 0, true, gradualSwitch.isChecked, editorSoundUri, editorSoundName)
            val current = MedicationReminderStore.all(this)
            val index = current.indexOfFirst { it.id == id }
            if (index >= 0) current[index] = reminder else current.add(reminder)
            MedicationReminderStore.save(this, current)
            if (!MedicationReminderStore.schedule(this, reminder)) requestExactAlarmPermission()
            Toast.makeText(this, "یادآور ذخیره شد", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
            showList()
        }
        cancelButton.setOnClickListener { dialog.dismiss() }
        dialog.show()
        LuxuryConfirmDialog.style(dialog, this)
    }

    private fun showMedicationBuiltInMusicPicker(onSelected: (String) -> Unit) {
        // Match the exact current nine-track catalog used by the wake-up alarm picker.
        val tracks = listOf(
            "batchbug_sweet_dreams" to "BatchBug · Sweet Dreams",
            "colorful_flowers" to "Colorful Flowers",
            "evening_improvisation_with_ethera" to "Evening Improvisation",
            "feel_good" to "Feel Good",
            "future_technology" to "Future Technology",
            "halloween_night" to "Halloween Night",
            "luke_bergs_tropical_soulmp3" to "Luke Bergs · Tropical Soul",
            "powerful_trap" to "Powerful Trap",
            "sakura_girl_teddy_bear" to "Sakura Girl · Teddy Bear"
        )
        val pickerBackground = if (isLightTheme) bg else Color.rgb(20, 22, 27)
        val pickerText = if (isLightTheme) primaryText else Color.rgb(248, 248, 246)
        val pickerRow = if (isLightTheme) surface else Color.rgb(31, 33, 39)
        val pickerGold = if (isLightTheme) gold else Color.rgb(255, 220, 150)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); setBackgroundColor(pickerBackground) }
        panel.addView(text("موسیقی دلخواهت را انتخاب کن", 19f, pickerText, true, Gravity.CENTER))
        panel.addView(text("قبل از انتخاب، هر آهنگ را گوش کن", 14f, muted, false, Gravity.CENTER))
        val scroll = ScrollView(this).apply { setBackgroundColor(pickerBackground) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(pickerBackground) }
        var preview: MediaPlayer? = null
        var playingButton: TextView? = null
        fun stopPreview() { try { preview?.stop() } catch (_: Exception) { }; try { preview?.release() } catch (_: Exception) { }; preview = null; playingButton?.text = "▶  پخش"; playingButton = null }
        val dialog = AlertDialog.Builder(this).setView(panel).setNegativeButton("بستن", null).create()
        tracks.forEach { (resourceName, title) ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(8)); background = rounded(pickerRow, 14) }
            row.addView(text(title, 13f, pickerText, true, Gravity.START), LinearLayout.LayoutParams(0, -2, 1f))
            lateinit var play: TextView
            play = action("▶  پخش", if (isLightTheme) Color.rgb(48, 41, 29) else Color.rgb(55, 48, 36), pickerGold) {
                if (playingButton === play) stopPreview() else {
                    stopPreview()
                    val id = resources.getIdentifier(resourceName, "raw", packageName)
                    if (id != 0) try {
                        preview = MediaPlayer.create(this, id)
                        preview?.setOnCompletionListener { stopPreview() }
                        preview?.start(); playingButton = play; play.text = "Ⅱ  توقف"
                    } catch (_: Exception) { Toast.makeText(this, "پخش این آهنگ ممکن نشد", Toast.LENGTH_SHORT).show() }
                }
            }
            row.addView(play, LinearLayout.LayoutParams(dp(96), dp(44)))
            row.addView(space(6))
            row.addView(action("انتخاب", if (isLightTheme) Color.rgb(55, 48, 35) else Color.rgb(65, 55, 39), pickerGold) {
                stopPreview(); onSelected(resourceName); dialog.dismiss()
            }, LinearLayout.LayoutParams(dp(78), dp(44)))
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
        }
        scroll.addView(list)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, dp(390)))
        dialog.setOnDismissListener { stopPreview() }
        dialog.show()
        LuxuryConfirmDialog.style(dialog, this)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) return
        LuxuryConfirmDialog.show(
            context = this,
            title = "اجازه اعلان‌ها",
            message = "برای نمایش به‌موقع یادآورهای دارو و هشدارهای TimeMate، اجازه اعلان‌ها لازم است.",
            positiveText = "ادامه",
            cancelText = "فعلاً نه",
            symbol = "♢"
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 71)
        }
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!manager.canScheduleExactAlarms()) {
                LuxuryConfirmDialog.show(
                    context = this,
                    title = "زمان‌بندی دقیق دارو",
                    message = "برای اینکه یادآور دارو در فاصله‌های زمانی ثبت‌شده اجرا شود، اجازه هشدار دقیق اندروید را فعال کن.",
                    positiveText = "فعال‌سازی",
                    cancelText = "بعداً",
                    symbol = "⏱"
                ) {
                    try {
                        startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
                    } catch (_: Exception) { }
                }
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

class MedicationRingingActivity : Activity() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var reminderId: String = ""
    private var volumeStep = 0
    private val volumeRamp = object : Runnable {
        override fun run() {
            val fraction = (volumeStep / 30f).coerceIn(0f, 1f)
            val level = 0.85f * fraction
            try { player?.setVolume(level, level) } catch (_: Exception) { }
            if (volumeStep < 30) { volumeStep++; handler.postDelayed(this, 1000) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else { window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON) }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        val bgTop = Color.rgb(8, 24, 28); val bgBottom = Color.rgb(10, 15, 22)
        val mint = Color.rgb(119, 225, 201); val gold = Color.rgb(231, 194, 126); val muted = Color.rgb(171, 190, 194)
        reminderId = intent.getStringExtra("reminder_id") ?: ""
        val item = MedicationReminderStore.all(this).firstOrNull { it.id == reminderId }
        if (item == null) { finish(); return }
        window.statusBarColor = bgTop; window.navigationBarColor = bgBottom
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(25), dp(42), dp(25), dp(34))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(bgTop, Color.rgb(13, 35, 38), bgBottom))
        }
        root.addView(TextView(this).apply { text = "T I M E M A T E"; textSize = 12f; letterSpacing = 0.22f; gravity = Gravity.CENTER; setTextColor(mint); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(this).apply { text = "MEDICATION REMINDER"; textSize = 10f; letterSpacing = 0.18f; gravity = Gravity.CENTER; setTextColor(muted); setPadding(0, dp(38), 0, dp(8)) }, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(this).apply { text = "✚"; textSize = 38f; gravity = Gravity.CENTER; setTextColor(mint); background = GradientDrawable().apply { setColor(Color.rgb(23, 58, 59)); cornerRadius = dp(32).toFloat(); setStroke(dp(1), Color.rgb(69, 132, 119)) } }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { topMargin = dp(8); bottomMargin = dp(25) })
        root.addView(TextView(this).apply { text = "زمان یادآوری دارو"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(muted) }, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(this).apply { text = item.name; textSize = 30f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL); setPadding(0, dp(12), 0, dp(8)) }, LinearLayout.LayoutParams(-1, -2))
        if (item.dose.isNotBlank()) root.addView(TextView(this).apply { text = item.dose; textSize = 17f; gravity = Gravity.CENTER; setTextColor(gold); setPadding(0, 0, 0, dp(8)) }, LinearLayout.LayoutParams(-1, -2))
        val intervalLabel = if (item.intervalMinutes % 60 == 0) "تکرار هر " + (item.intervalMinutes / 60) + " ساعت" else "تکرار هر " + item.intervalMinutes + " دقیقه"
        root.addView(TextView(this).apply { text = intervalLabel; textSize = 13f; gravity = Gravity.CENTER; setTextColor(muted); setPadding(0, dp(4), 0, dp(22)) }, LinearLayout.LayoutParams(-1, -2))
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        root.addView(TextView(this).apply { text = "طبق برنامه‌ای که ثبت کرده‌ای، زمان یادآوری فرا رسیده است."; textSize = 13f; gravity = Gravity.CENTER; setTextColor(muted); setPadding(dp(14), dp(16), dp(14), dp(16)); background = GradientDrawable().apply { setColor(Color.rgb(22, 43, 47)); cornerRadius = dp(18).toFloat(); setStroke(dp(1), Color.rgb(57, 91, 87)) } }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })
        root.addView(TextView(this).apply { text = "متوجه شدم  ✓"; textSize = 17f; gravity = Gravity.CENTER; setTextColor(Color.rgb(8, 25, 27)); typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL); background = GradientDrawable().apply { setColor(mint); cornerRadius = dp(20).toFloat() }; setPadding(dp(16), dp(20), dp(16), dp(20)); isClickable = true; isFocusable = true; setOnClickListener { closeReminderAlert() } }, LinearLayout.LayoutParams(-1, -2))
        setContentView(root); startReminderAlert()
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
    private fun startReminderAlert() {
        val item = MedicationReminderStore.all(this).firstOrNull { it.id == reminderId } ?: return
        if (item.soundName != "بی‌صدا") {
            try {
                val selectedUri = item.soundUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                val builtInId = item.soundName.takeIf { it.isNotBlank() && it != "پیش‌فرض" }?.let {
                    resources.getIdentifier(it, "raw", packageName)
                } ?: 0
                val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

                player = MediaPlayer().apply {
                    // Every sound source uses the alarm audio stream so Android does not
                    // silently route built-in tracks through the lower media volume.
                    setAudioAttributes(AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                    when {
                        selectedUri != null -> setDataSource(this@MedicationRingingActivity, selectedUri)
                        builtInId != 0 -> {
                            val descriptor = resources.openRawResourceFd(builtInId)
                            try { setDataSource(descriptor.fileDescriptor, descriptor.startOffset, descriptor.length) }
                            finally { descriptor.close() }
                        }
                        defaultUri != null -> setDataSource(this@MedicationRingingActivity, defaultUri)
                        else -> throw IllegalStateException("No alarm sound is available")
                    }
                    isLooping = true
                    val initial = if (item.gradual) 0f else 0.85f
                    setVolume(initial, initial)
                    prepare()
                    start()
                }
                if (item.gradual) {
                    volumeStep = 1
                    handler.removeCallbacks(volumeRamp)
                    handler.postDelayed(volumeRamp, 1000)
                }
            } catch (_: Exception) {
                // A failed custom sound falls back to the system alarm sound and keeps
                // the same gradual-volume behavior.
                try {
                    val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    if (fallback != null) {
                        player = MediaPlayer().apply {
                            setAudioAttributes(AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ALARM)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                            setDataSource(this@MedicationRingingActivity, fallback)
                            isLooping = true
                            val initial = if (item.gradual) 0f else 0.85f
                            setVolume(initial, initial)
                            prepare()
                            start()
                        }
                        if (item.gradual) {
                            volumeStep = 1
                            handler.removeCallbacks(volumeRamp)
                            handler.postDelayed(volumeRamp, 1000)
                        }
                    }
                } catch (_: Exception) { }
            }
        }
        try {
            vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 450, 450), 0))
            else { @Suppress("DEPRECATION") vibrator?.vibrate(longArrayOf(0, 450, 450), 0) }
        } catch (_: Exception) { }
    }
    private fun closeReminderAlert() {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(reminderId.hashCode())
        moveTaskToBack(true)
        finish()
    }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); try { player?.stop() } catch (_: Exception) { }; try { player?.release() } catch (_: Exception) { }; player = null; try { vibrator?.cancel() } catch (_: Exception) { }; super.onDestroy() }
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
        val channelId = "medication_reminders_fullscreen_v2"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "هشدار تمام‌صفحه دارو", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "نمایش فوری هشدار دارو روی صفحه قفل"
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
        val alertIntent = Intent(context, MedicationRingingActivity::class.java).apply { putExtra("reminder_id", item.id); flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
        val open = PendingIntent.getActivity(context, item.id.hashCode(), alertIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) android.app.Notification.Builder(context, channelId) else { android.app.Notification.Builder(context) }
        val built = notification.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("زمان یادآوری دارو 💊")
            .setContentText(if (item.dose.isBlank()) item.name else item.name + " • " + item.dose)
            .setStyle(android.app.Notification.BigTextStyle().bigText("یادآوری ثبت‌شده برای " + item.name + ". طبق دستور پزشک یا داروساز عمل کن."))
            .setContentIntent(open).setFullScreenIntent(open, true).setOngoing(true).setAutoCancel(false)
            .setCategory(android.app.Notification.CATEGORY_ALARM).setPriority(android.app.Notification.PRIORITY_MAX)
            .setVisibility(android.app.Notification.VISIBILITY_PUBLIC).build()
        manager.notify(item.id.hashCode(), built)
    }
}
