package com.timemate.app

import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.Switch
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import android.text.InputType
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private data class AlarmItem(val hour: Int, val minute: Int, val enabled: Boolean, val label: String, val repeatDays: Set<Int> = emptySet(), val snoozeMinutes: Int = 5, val volume: Int = 80, val gradual: Boolean = true, val vibration: Boolean = true, val soundName: String = "پیش‌فرض", val soundUri: String = "")
    private var editingAlarmSoundUri = ""
    private var alarmSoundButton: TextView? = null
    private val alarmSoundPickerRequest = 7301
    private var musicPreviewPlayer: android.media.MediaPlayer? = null
    private var musicPreviewButton: TextView? = null
    private val alarmItems = mutableListOf<AlarmItem>()
    private val selectedAlarmIndices = mutableSetOf<Int>()
    private var alarmSelectionMode = false
    private var alarmScreenOpen = false
    private var alarmEditorOpen = false
    private var fullScreenPromptShown = false
    private val isLightTheme get() = TimeMateTheme.isLight(this)
    private val gold get() = TimeMateTheme.gold(this)
    private val pageBackground get() = TimeMateTheme.background(this)
    private val surface get() = TimeMateTheme.surface(this)
    private val muted get() = TimeMateTheme.muted(this)
    private val primaryText get() = TimeMateTheme.ink(this)
    private val clockHandler = Handler(Looper.getMainLooper())
    private lateinit var clockView: TextView
    private lateinit var dateView: TextView
    private lateinit var languageToggleView: TextView
    private lateinit var themeToggleView: TextView
    private var isEnglishHome = false
    private var showAlternateCalendar = false
    private lateinit var homeScreen: View
    private lateinit var homePage: View
    private var stopwatchRunning = false
    private var stopwatchBase = 0L
    private var stopwatchElapsed = 0L
    private var stopwatchLapCount = 0
    private var stopwatchScreenOpen = false
    private var countdownMode = false
    private var countdownDuration = 60_000L
    private var countdownStartedAt = 0L
    private var countdownElapsedBeforePause = 0L
    private var countdownRunning = false
    private var countdownAlerted = false
    private lateinit var stopwatchDisplay: TextView
    private lateinit var lapList: LinearLayout
    private lateinit var countdownDisplay: TextView
    private lateinit var countdownStatus: TextView
    private val stopwatchTick = object : Runnable {
        override fun run() {
            if (stopwatchScreenOpen && stopwatchRunning) {
                stopwatchElapsed = SystemClock.elapsedRealtime() - stopwatchBase
                if (::stopwatchDisplay.isInitialized) stopwatchDisplay.text = formatElapsed(stopwatchElapsed)
                clockHandler.postDelayed(this, 30)
            }
        }
    }

    private val countdownTick = object : Runnable {
        override fun run() {
            if (stopwatchScreenOpen && countdownMode && countdownRunning) {
                val elapsed = countdownElapsedBeforePause + (SystemClock.elapsedRealtime() - countdownStartedAt)
                val remaining = countdownDuration - elapsed
                if (remaining <= 0L && !countdownAlerted) {
                    countdownAlerted = true
                    signalCountdownFinished()
                    if (::countdownStatus.isInitialized) countdownStatus.text = "زمان تعیین‌شده تمام شد؛ شمارش اضافه ادامه دارد"
                }
                if (::countdownDisplay.isInitialized) {
                    countdownDisplay.text = if (remaining >= 0L) formatElapsed(remaining) else "-" + formatElapsed(-remaining)
                }
                clockHandler.postDelayed(this, 30)
            }
        }
    }

    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockView.isInitialized) {
                clockView.text = displayDigits(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()))
                if (::dateView.isInitialized) dateView.text = homeDateText()
            }
            clockHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isEnglishHome = TimeMateCalendarUi.isEnglish(this)
        // Draw edge-to-edge in both themes so the header always clears the camera/status bar.
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = pageBackground
        var systemUiFlags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        if (isLightTheme) systemUiFlags = systemUiFlags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        window.decorView.systemUiVisibility = systemUiFlags
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(pageBackground)
        }
        val fixedHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(18), dp(8), dp(18), dp(8))
            setBackgroundColor(pageBackground)
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val appIcon = android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(255, 246, 222), Color.rgb(190, 145, 75))).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), gold)
            }
            clipToOutline = true
            outlineProvider = ViewOutlineProvider.BACKGROUND
            elevation = dp(7).toFloat()
            cameraDistance = dp(1800).toFloat()
            contentDescription = "TimeMate"
        }
        brand.addView(appIcon, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brandText = column().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label("TIMEMATE", 19f, gold, true, Gravity.START))
            addView(label("همراه هوشمند زمان تو", 11f, muted, false, Gravity.START))
        }
        brand.addView(brandText, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = dp(9) })
        fixedHeader.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))

        val menuButton = label("☰", 23f, gold, true, Gravity.CENTER).apply {
            setBackground(rounded(surface, 14))
            applyHomeRaised(this, 14, surface)
            contentDescription = "تنظیمات"
            isClickable = true
            isFocusable = true
            setOnClickListener {
                val popup = android.widget.PopupMenu(this@MainActivity, this)
                popup.menu.add(0, 1, 0, if (isEnglishHome) "Language: فارسی" else "زبان برنامه / Language")
                popup.menu.add(0, 2, 1, if (isLightTheme) "تم تیره" else "تم روشن")
                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        1 -> {
                            isEnglishHome = !isEnglishHome
                            TimeMateCalendarUi.setEnglish(this@MainActivity, isEnglishHome)
                            showAlternateCalendar = false
                            updateHomeDateAndLanguage()
                            true
                        }
                        2 -> {
                            TimeMateTheme.setLight(this@MainActivity, !isLightTheme)
                            recreate()
                            true
                        }
                        else -> false
                    }
                }
                popup.show()
            }
        }
        themeToggleView = menuButton
        languageToggleView = label("FA", 13f, gold, true, Gravity.CENTER)
        fixedHeader.addView(menuButton, LinearLayout.LayoutParams(dp(46), dp(44)))

        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            setBackgroundColor(pageBackground)
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        // The brand header stays outside the scrolling content and below the status bar.
        page.setOnApplyWindowInsetsListener { _, insets ->
            fixedHeader.setPadding(dp(18), dp(8) + insets.systemWindowInsetTop, dp(18), dp(8))
            insets
        }
        page.addView(fixedHeader, LinearLayout.LayoutParams(-1, -2))
        page.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addGap(root, 10)

        // Compact, frameless home clock and calendar
        root.addView(label("سلام، خوش اومدی 👋", 19f, primaryText, true, Gravity.START))
        root.addView(label("امروز رو با آرامش و تمرکز شروع کن.", 12f, muted, false, Gravity.START))
        addGap(root, 8)

        val clockSection = column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = rounded(surface, 26)
            applyHomeInset(this, 26, if (isLightTheme) TimeMateTheme.field(this@MainActivity) else surface)
        }
        clockView = label("--:--", 42f, primaryText, true, Gravity.CENTER).apply {
            letterSpacing = 0.035f
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }
        clockSection.addView(clockView)
        val datePanel = column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(7), dp(12), dp(7))
            cameraDistance = dp(1800).toFloat()
            background = rounded(surface, 16)
            applyHomeRaised(this, 16, surface)
        }
        dateView = label(homeDateText(), 13f, gold, true, Gravity.CENTER)
        datePanel.addView(dateView)
        datePanel.addView(label(if (isEnglishHome) "Swipe to switch calendar" else "برای تغییر تقویم، به چپ یا راست بکش", 9f, muted, false, Gravity.CENTER))
        var datePanelAnimating = false
        val swipeDetector = android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: android.view.MotionEvent): Boolean = true
            override fun onFling(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (e1 != null && !datePanelAnimating &&
                    kotlin.math.abs(e1.x - e2.x) > dp(45) &&
                    kotlin.math.abs(velocityX) > dp(80) &&
                    kotlin.math.abs(e1.x - e2.x) > kotlin.math.abs(e1.y - e2.y)) {
                    datePanelAnimating = true
                    val direction = if (e2.x < e1.x) -1f else 1f
                    val travel = (datePanel.width * 0.72f).coerceAtLeast(dp(120).toFloat())
                    datePanel.animate().translationX(direction * travel).rotationY(direction * 38f)
                        .scaleX(0.94f).alpha(0.65f).setDuration(170).withEndAction {
                            showAlternateCalendar = !showAlternateCalendar
                            dateView.text = homeDateText()
                            datePanel.translationX = -direction * travel
                            datePanel.rotationY = -direction * 38f
                            datePanel.scaleX = 0.94f
                            datePanel.alpha = 0.65f
                            datePanel.animate().translationX(0f).rotationY(0f).scaleX(1f).alpha(1f)
                                .setDuration(260)
                                .setInterpolator(android.view.animation.DecelerateInterpolator())
                                .withEndAction { datePanelAnimating = false }.start()
                        }.start()
                    return true
                }
                return false
            }
        })
        datePanel.setOnTouchListener { _, event -> swipeDetector.onTouchEvent(event); true }
        clockSection.addView(datePanel, matchWrap())
        root.addView(clockSection, matchWrap())
        val clockSeparator = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.TRANSPARENT, gold, Color.TRANSPARENT))
            alpha = 0.55f
        }
        root.addView(clockSeparator, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(7)
            bottomMargin = dp(9)
            leftMargin = dp(4)
            rightMargin = dp(4)
        })

        // Yoozi welcome panel temporarily removed; reserved for a future redesign.

        root.addView(label("دسترسی سریع", 18f, primaryText, true, Gravity.START))
        root.addView(label("ابزارهایی برای نظم دادن به زمانت", 12f, muted, false, Gravity.START))
        addGap(root, 7)

        // Feature tiles with live active-item badges
        val rowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val alarmTile = featureTile("⏰", "بیدارباش", "هشدارهای روزانه")
        alarmTile.isClickable = true
        alarmTile.isFocusable = true
        alarmTile.setOnClickListener { showAlarmScreen() }
        val alarmTileFrame = FrameLayout(this)
        alarmTileFrame.addView(alarmTile, FrameLayout.LayoutParams(-1, -1))
        alarmHomeBadge = createHomeBadge()
        alarmTileFrame.addView(alarmHomeBadge, FrameLayout.LayoutParams(dp(27), dp(27), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(5); marginEnd = dp(6)
        })
        rowOne.addView(alarmTileFrame, LinearLayout.LayoutParams(0, dp(112), 1f))
        rowOne.addView(spaceWidth(10))
        val remindersTile = featureTile("📝", "یادآورها", "کارهای مهم")
        remindersTile.isClickable = true
        remindersTile.isFocusable = true
        remindersTile.setOnClickListener { startActivity(Intent(this, ReminderActivity::class.java)) }
        val remindersTileFrame = FrameLayout(this)
        remindersTileFrame.addView(remindersTile, FrameLayout.LayoutParams(-1, -1))
        reminderHomeBadge = createHomeBadge()
        remindersTileFrame.addView(reminderHomeBadge, FrameLayout.LayoutParams(dp(27), dp(27), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(5); marginEnd = dp(6)
        })
        rowOne.addView(remindersTileFrame, LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowOne)
        addGap(root, 10)

        val rowTwo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stopwatchTile = featureTile("⏱", "کرنومتر", "زمان‌سنج دقیق")
        stopwatchTile.isClickable = true
        stopwatchTile.isFocusable = true
        stopwatchTile.setOnClickListener { showStopwatch() }
        rowTwo.addView(stopwatchTile, LinearLayout.LayoutParams(0, dp(112), 1f))
        rowTwo.addView(spaceWidth(10))
        val medicationTile = featureTile("💊", "یادآور دارو", "زمان‌بندی داروها")
        medicationTile.isClickable = true
        medicationTile.isFocusable = true
        medicationTile.setOnClickListener { startActivity(Intent(this, MedicationReminderActivity::class.java)) }
        val medicationTileFrame = FrameLayout(this)
        medicationTileFrame.addView(medicationTile, FrameLayout.LayoutParams(-1, -1))
        medicationHomeBadge = createHomeBadge()
        medicationTileFrame.addView(medicationHomeBadge, FrameLayout.LayoutParams(dp(27), dp(27), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(5); marginEnd = dp(6)
        })
        rowTwo.addView(medicationTileFrame, LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowTwo)
        addGap(root, 10)

        val rowThree = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val assistant = featureTile("🎙", "دستیار صوتی یوزی", "به‌زودی با فرمان صوتی")
        rowThree.addView(assistant, LinearLayout.LayoutParams(0, dp(112), 1f))
        rowThree.addView(spaceWidth(10))
        val worldClockTile = featureTile("🌍", "ساعت جهانی", "زمان شهرها")
        worldClockTile.isClickable = true
        worldClockTile.isFocusable = true
        worldClockTile.setOnClickListener { startActivity(Intent(this, WorldClockActivity::class.java)) }
        rowThree.addView(worldClockTile, LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowThree)
        addGap(root, 22)

        root.addView(label("هر لحظه، فرصتی تازه است", 11f, muted, false, Gravity.CENTER))
        scroll.addView(root)
        homeScreen = scroll
        homePage = page
        setContentView(page)
        // A theme-matched fade sits behind the status icons and blends into the page.
        val statusBarHeight = resources.getIdentifier("status_bar_height", "dimen", "android")
            .let { if (it > 0) resources.getDimensionPixelSize(it) else dp(24) }
        val statusFade = View(this).apply {
            val fadeColors = if (isLightTheme) {
                intArrayOf(Color.argb(118, 0, 0, 0), Color.argb(0, 0, 0, 0))
            } else {
                intArrayOf(Color.rgb(38, 33, 25), pageBackground)
            }
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, fadeColors)
            isClickable = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        (window.decorView as FrameLayout).addView(
            statusFade,
            FrameLayout.LayoutParams(-1, statusBarHeight + dp(18), Gravity.TOP)
        )
        clockHandler.post(clockTick)
        updateHomeBadges()
        requestNotificationPermissionIfNeeded()
        AlarmScheduler.scheduleAll(this)
    }


    override fun onResume() {
        super.onResume()
        updateHomeBadges()
        requestFullScreenAlarmAccessIfNeeded()
        // Refresh the alarm screen after returning from medication management,
        // so the medication badge reflects newly added, enabled, or deleted reminders.
        val alarmPrefs = getSharedPreferences("timemate_alarms", Context.MODE_PRIVATE)
        val needsForceReschedule = alarmPrefs.getBoolean("pending_alarm_reschedule", false)
        val schedulesReady = if (needsForceReschedule) {
            AlarmScheduler.scheduleAll(this, force = true, cancelSnoozes = true)
        } else {
            AlarmScheduler.scheduleAll(this)
        }
        if (schedulesReady && needsForceReschedule) {
            alarmPrefs.edit().putBoolean("pending_alarm_reschedule", false).apply()
        }
        if (alarmScreenOpen && !alarmEditorOpen) {
            showAlarmScreen()
        }
    }



    private fun requestFullScreenAlarmAccessIfNeeded() {
        if (Build.VERSION.SDK_INT < 34 || fullScreenPromptShown) return
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (notificationManager.canUseFullScreenIntent()) return
        fullScreenPromptShown = true
        LuxuryConfirmDialog.show(
            context = this,
            title = "نمایش کامل آلارم",
            message = "برای نمایش صفحه زنگ روی صفحه قفل، دسترسی تمام‌صفحه را برای TimeMate فعال کن. در غیر این صورت ممکن است فقط اعلان آلارم نمایش داده شود.",
            positiveText = "رفتن به تنظیمات",
            cancelText = "فعلاً نه",
            symbol = "◉"
        ) {
            try {
                startActivity(android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    android.net.Uri.parse("package:$packageName")
                ))
            } catch (_: Exception) { }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        LuxuryConfirmDialog.show(
            context = this,
            title = "اجازه اعلان‌ها",
            message = "برای اینکه بیدارباش و یادآورهای TimeMate به‌موقع به تو خبر بدهند، اجازه نمایش اعلان‌ها لازم است.",
            positiveText = "ادامه",
            cancelText = "نه، فعلاً",
            symbol = "♢"
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 701)
        }
    }

    private fun syncAlarmSchedules() {
        val scheduled = AlarmScheduler.scheduleAll(this, force = true, cancelSnoozes = true)
        getSharedPreferences("timemate_alarms", Context.MODE_PRIVATE).edit()
            .putBoolean("pending_alarm_reschedule", !scheduled).apply()
        if (!scheduled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !(getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms()
        ) {
            LuxuryConfirmDialog.show(
                context = this,
                title = "زمان‌بندی دقیق آلارم",
                message = "برای اجرای آلارم دقیقاً در ساعت تعیین‌شده، اجازه هشدارهای دقیق اندروید را برای TimeMate فعال کن.",
                positiveText = "فعال‌سازی",
                cancelText = "بعداً",
                symbol = "⏱"
            ) {
                try {
                    startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        android.net.Uri.parse("package:$packageName")))
                } catch (_: Exception) { }
            }
        }
    }

    private fun loadAlarmItems() {
        alarmItems.clear()
        val raw = getSharedPreferences("timemate_alarms", Context.MODE_PRIVATE).getString("items", "[]") ?: "[]"
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val daysJson = item.optJSONArray("repeatDays") ?: JSONArray()
                val days = (0 until daysJson.length()).map { daysJson.optInt(it) }.toSet()
                alarmItems.add(AlarmItem(
                    item.optInt("hour"), item.optInt("minute"),
                    item.optBoolean("enabled", true), item.optString("label", "آلارم"),
                    days, item.optInt("snoozeMinutes", 5), item.optInt("volume", 80),
                    item.optBoolean("gradual", true), item.optBoolean("vibration", true),
                    item.optString("soundName", "پیش‌فرض"), item.optString("soundUri", "")
                ))
            }
        } catch (_: Exception) { alarmItems.clear() }
    }

    private fun saveAlarmItems() {
        val array = JSONArray()
        alarmItems.forEach { item ->
            val days = JSONArray()
            item.repeatDays.sorted().forEach { days.put(it) }
            array.put(JSONObject()
                .put("hour", item.hour).put("minute", item.minute)
                .put("enabled", item.enabled).put("label", item.label)
                .put("repeatDays", days).put("snoozeMinutes", item.snoozeMinutes)
                .put("volume", item.volume).put("gradual", item.gradual)
                .put("vibration", item.vibration).put("soundName", item.soundName).put("soundUri", item.soundUri))
        }
        getSharedPreferences("timemate_alarms", Context.MODE_PRIVATE).edit().putString("items", array.toString()).apply()
    }

    private fun stopMusicPreview() {
        try { musicPreviewPlayer?.stop() } catch (_: Exception) { }
        try { musicPreviewPlayer?.release() } catch (_: Exception) { }
        musicPreviewPlayer = null
        musicPreviewButton?.text = "▶  پخش"
        musicPreviewButton = null
    }

    private fun showBuiltInMusicPicker(onSelected: (String) -> Unit) {
        stopMusicPreview()
        val tracks = listOf(
            "alex_productions_epic" to "Alex Productions · Epic",
            "batchbug_sweet_dreams" to "BatchBug · Sweet Dreams",
            "christmas_little_stars" to "Christmas · Little Stars",
            "colorful_flowers" to "Colorful Flowers",
            "evening_improvisation_with_ethera" to "Evening Improvisation",
            "feel_good" to "Feel Good",
            "fluffing_a_duck" to "Fluffing a Duck",
            "future_technology" to "Future Technology",
            "halloween_kids_night" to "Halloween Kids Night",
            "halloween_night" to "Halloween Night",
            "luke_bergs_tropical_soulmp3" to "Luke Bergs · Tropical Soul",
            "powerful_trap" to "Powerful Trap",
            "roa_music_summer_madness" to "ROA · Summer Madness",
            "sakura_girl_sunflower" to "Sakura Girl · Sunflower",
            "sakura_girl_teddy_bear" to "Sakura Girl · Teddy Bear",
            "sunset_landscape" to "Sunset Landscape",
            "welcome_to_christmas" to "Welcome to Christmas"
        )
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setBackgroundColor(pageBackground)
        }
        panel.addView(label("موسیقی دلخواهت را انتخاب کن", 19f, primaryText, true, Gravity.CENTER))
        panel.addView(label("قبل از ذخیره، هر آهنگ را گوش کن", 12f, muted, false, Gravity.CENTER))
        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val dialog = AlertDialog.Builder(this).setView(panel).setNegativeButton("بستن", null).create()
        tracks.forEach { (resourceName, title) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = rounded(surface, 16)
            }
            val name = column()
            name.addView(label("♫", 18f, gold, true, Gravity.START))
            name.addView(label(title, 13f, primaryText, true, Gravity.START))
            row.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            lateinit var play: TextView
            play = actionButton("▶  پخش", Color.rgb(48, 41, 29), gold) {
                if (musicPreviewPlayer != null && musicPreviewButton === play) {
                    stopMusicPreview()
                } else {
                    stopMusicPreview()
                    val id = resources.getIdentifier(resourceName, "raw", packageName)
                    if (id != 0) {
                        try {
                            musicPreviewPlayer = android.media.MediaPlayer.create(this, id)
                            musicPreviewPlayer?.setOnCompletionListener { stopMusicPreview() }
                            musicPreviewPlayer?.start()
                            musicPreviewButton = play
                            play.text = "Ⅱ  توقف"
                        } catch (_: Exception) {
                            android.widget.Toast.makeText(this, "پخش این آهنگ ممکن نشد", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            row.addView(play, LinearLayout.LayoutParams(dp(104), dp(42)))
            val choose = actionButton("انتخاب", Color.rgb(55, 48, 35), gold) {
                stopMusicPreview()
                onSelected(resourceName)
                dialog.dismiss()
            }
            row.addView(spaceWidth(7))
            row.addView(choose, LinearLayout.LayoutParams(dp(78), dp(42)))
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        }
        scroll.addView(list)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, dp(390)))
        dialog.setOnDismissListener { stopMusicPreview() }
        dialog.show()
        LuxuryConfirmDialog.style(dialog, this)
    }

    private fun showAlarmScreen() {
        alarmScreenOpen = true
        alarmEditorOpen = false
        loadAlarmItems()
        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.decorView.systemUiVisibility = 0
        val root = column().apply {
            setPadding(dp(22), dp(22), dp(22), dp(100))
            setBackgroundColor(pageBackground)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val alarmScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(pageBackground)
            addView(root)
        }
        val alarmFrame = FrameLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(pageBackground)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("‹  بازگشت", 15f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { returnToHome() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("TIMEMATE", 14f, muted, true, Gravity.END))
        root.addView(header)
        addGap(root, 28)
        val activeCount = alarmItems.count { it.enabled }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleText = column()
        titleText.addView(label("بیدارباش", 28f, primaryText, true, Gravity.START))
        titleText.addView(label("برای شروع روزت، زمان مناسب را تنظیم کن.", 13f, muted, false, Gravity.START))
        titleRow.addView(titleText, LinearLayout.LayoutParams(0, -2, 1f))

        val activeBadge = column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(9), dp(6), dp(9), dp(6))
            setBackground(roundedGradient(intArrayOf(Color.rgb(48, 41, 29), Color.rgb(29, 28, 27)), 15))
        }
        activeBadge.addView(label("⏰", 23f, gold, true, Gravity.CENTER))
        activeBadge.addView(label("$activeCount", 19f, primaryText, true, Gravity.CENTER))
        activeBadge.addView(label("فعال", 9f, Color.rgb(220, 207, 183), true, Gravity.CENTER))
        titleRow.addView(activeBadge, LinearLayout.LayoutParams(dp(66), dp(90)))
        root.addView(titleRow, matchWrap())
        addGap(root, 20)

        root.addView(label("آلارم‌های من", 18f, primaryText, true, Gravity.START))
        root.addView(label(if (alarmSelectionMode) "آلارم‌های موردنظر را انتخاب کن" else "برای انتخاب چند آلارم، یکی را چند لحظه نگه دار", 12f, muted, false, Gravity.START))
        addGap(root, 10)
        if (alarmSelectionMode) {
            val selectionBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            selectionBar.addView(actionButton(if (selectedAlarmIndices.size == alarmItems.size) "لغو همه" else "انتخاب همه", Color.rgb(48, 41, 29), gold) {
                if (selectedAlarmIndices.size == alarmItems.size) selectedAlarmIndices.clear() else selectedAlarmIndices.addAll(alarmItems.indices)
                showAlarmScreen()
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            selectionBar.addView(spaceWidth(7))
            val deleteButton = actionButton("حذف (" + selectedAlarmIndices.size + ")", Color.rgb(83, 35, 35), Color.rgb(255, 190, 180)) {
                if (selectedAlarmIndices.isNotEmpty()) {
                    val count = selectedAlarmIndices.size
                    LuxuryConfirmDialog.show(context = this, title = "حذف آلارم‌های انتخاب‌شده؟",
                        message = "$count آلارم برای همیشه از فهرست بیدارباش حذف می‌شود.",
                        positiveText = "حذف $count آلارم", accentColor = Color.rgb(255, 170, 160)) {
                        selectedAlarmIndices.sortedDescending().forEach { index ->
                            if (index in alarmItems.indices) alarmItems.removeAt(index)
                        }
                        selectedAlarmIndices.clear()
                        alarmSelectionMode = false
                        saveAlarmItems()
                        syncAlarmSchedules()
                        updateHomeBadges()
                        showAlarmScreen()
                    }
                }
            }
            deleteButton.isEnabled = selectedAlarmIndices.isNotEmpty()
            deleteButton.alpha = if (deleteButton.isEnabled) 1f else 0.45f
            selectionBar.addView(deleteButton, LinearLayout.LayoutParams(0, dp(48), 1f))
            selectionBar.addView(spaceWidth(7))
            selectionBar.addView(actionButton("لغو", Color.rgb(45, 45, 48), primaryText) {
                selectedAlarmIndices.clear(); alarmSelectionMode = false; showAlarmScreen()
            }, LinearLayout.LayoutParams(dp(64), dp(48)))
            root.addView(selectionBar, matchWrap())
        }
        addGap(root, 12)

        if (alarmItems.isEmpty()) {
            val empty = column().apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(34), dp(20), dp(34))
                setBackground(rounded(surface, 20))
            }
            empty.addView(label("◷", 42f, gold, true, Gravity.CENTER))
            empty.addView(label("هنوز آلارمی نساختی", 16f, primaryText, true, Gravity.CENTER))
            empty.addView(label("برای ساخت اولین بیدارباش، دکمه + پایین صفحه را بزن.", 12f, muted, false, Gravity.CENTER))
            root.addView(empty, matchWrap())
        } else {
            alarmItems.forEachIndexed { index, item ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    setBackground(rounded(surface, 18))
                }
                val time = String.format(Locale.US, "%02d:%02d", item.hour, item.minute)
                val isSelected = index in selectedAlarmIndices
                if (isSelected) card.setBackground(roundedGradient(intArrayOf(Color.rgb(65, 52, 31), Color.rgb(39, 34, 27)), 18))
                card.addView(label(if (isSelected) "✓" else if (alarmSelectionMode) "○" else "⋮", 23f, if (isSelected) gold else muted, true, Gravity.CENTER), LinearLayout.LayoutParams(dp(34), dp(48)))
                val details = column()
                details.addView(label(displayDigits(time), 34f, if (item.enabled) primaryText else muted, true, Gravity.START))
                details.addView(label(item.label, 12f, muted, false, Gravity.START))
                val repeatText = if (item.repeatDays.isEmpty()) "یک‌بار" else "تکرار: " + item.repeatDays.sorted().joinToString("، ") { dayName(it) }
                details.addView(label(repeatText, 10f, gold, false, Gravity.START))
                card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                // Keep the enable/disable control visible and independent from multi-select.
                val toggle = actionButton(
                    if (item.enabled) "روشن" else "خاموش",
                    if (item.enabled) Color.rgb(65, 53, 32) else Color.rgb(45, 45, 48),
                    if (item.enabled) gold else muted
                ) {
                    alarmItems[index] = item.copy(enabled = !item.enabled)
                    saveAlarmItems()
                    syncAlarmSchedules()
                    updateHomeBadges()
                    showAlarmScreen()
                }
                toggle.visibility = View.VISIBLE
                toggle.isEnabled = true
                toggle.minWidth = dp(78)
                toggle.minimumWidth = dp(78)
                toggle.textSize = 13f
                toggle.setPadding(dp(8), dp(4), dp(8), dp(4))
                toggle.setOnLongClickListener {
                    alarmSelectionMode = true
                    if (!selectedAlarmIndices.add(index)) selectedAlarmIndices.remove(index)
                    showAlarmScreen()
                    true
                }
                card.addView(toggle, LinearLayout.LayoutParams(dp(82), dp(46)))
                card.isClickable = true
                card.setOnLongClickListener {
                    alarmSelectionMode = true
                    if (!selectedAlarmIndices.add(index)) selectedAlarmIndices.remove(index)
                    showAlarmScreen()
                    true
                }
                card.setOnClickListener {
                    if (alarmSelectionMode) {
                        if (!selectedAlarmIndices.add(index)) selectedAlarmIndices.remove(index)
                        showAlarmScreen()
                    } else showAlarmEditor(index)
                }
                details.setOnClickListener { card.performClick() }
                root.addView(card, matchWrap())
                addGap(root, 10)
            }
        }

        root.addView(label("آلارم‌ها در زمان تعیین‌شده اجرا می‌شوند؛ برای عملکرد دقیق، دسترسی هشدارها را فعال کن.", 11f, muted, false, Gravity.CENTER))
        alarmFrame.addView(alarmScroll, FrameLayout.LayoutParams(-1, -1))
        val addFab = TextView(this).apply {
            text = "+"
            textSize = 40f
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(if (isLightTheme) Color.rgb(91, 67, 31) else Color.rgb(30, 25, 17))
            contentDescription = "افزودن آلارم جدید"
            isClickable = true
            isFocusable = true
            elevation = dp(14).toFloat()
            cameraDistance = dp(1800).toFloat()
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                if (isLightTheme) intArrayOf(Color.rgb(255, 248, 229), Color.rgb(232, 211, 171))
                else intArrayOf(Color.rgb(246, 213, 151), Color.rgb(190, 143, 69))).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(1), if (isLightTheme) Color.rgb(194, 164, 112) else Color.rgb(255, 231, 184))
            }
            setOnClickListener {
                animate().cancel()
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(75).withEndAction {
                    animate().scaleX(1f).scaleY(1f).setDuration(150)
                        .setInterpolator(android.view.animation.OvershootInterpolator(2f)).start()
                }.start()
                showAlarmEditor(null)
            }
        }
        alarmFrame.addView(addFab, FrameLayout.LayoutParams(dp(78), dp(78), Gravity.BOTTOM or Gravity.RIGHT).apply {
            rightMargin = dp(22)
            bottomMargin = dp(22)
        })
        setContentView(alarmFrame)

        // A lively but restrained entrance: a soft pop, followed by a slow breathing pulse.
        addFab.alpha = 0f
        addFab.scaleX = 0.62f
        addFab.scaleY = 0.62f
        addFab.translationY = dp(18).toFloat()
        addFab.post {
            addFab.animate().alpha(1f).translationY(0f).scaleX(1.08f).scaleY(1.08f)
                .setDuration(430)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.8f))
                .withEndAction {
                    addFab.animate().scaleX(1f).scaleY(1f).setDuration(180)
                        .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                }.start()
        }
        val fabBreathing = android.animation.ValueAnimator.ofFloat(1f, 1.045f, 1f).apply {
            duration = 1900
            startDelay = 650
            repeatCount = android.animation.ValueAnimator.INFINITE
            addUpdateListener { animation ->
                val scale = animation.animatedValue as Float
                addFab.scaleX = scale
                addFab.scaleY = scale
            }
        }
        addFab.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                if (!fabBreathing.isStarted) fabBreathing.start()
            }
            override fun onViewDetachedFromWindow(view: View) {
                fabBreathing.cancel()
            }
        })
    }

    private fun dayName(day: Int): String = when (day) {
        Calendar.SATURDAY -> "شنبه"
        Calendar.SUNDAY -> "یکشنبه"
        Calendar.MONDAY -> "دوشنبه"
        Calendar.TUESDAY -> "سه‌شنبه"
        Calendar.WEDNESDAY -> "چهارشنبه"
        Calendar.THURSDAY -> "پنجشنبه"
        else -> "جمعه"
    }

    private fun showAlarmEditor(editIndex: Int?) {
        alarmScreenOpen = true
        alarmEditorOpen = true
        val existing = editIndex?.let { alarmItems.getOrNull(it) }
        val now = Calendar.getInstance()
        val initial = existing ?: AlarmItem(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true, "آلارم")
        val selectedDays = initial.repeatDays.toMutableSet()
        var snooze = initial.snoozeMinutes
        var soundName = initial.soundName
        editingAlarmSoundUri = initial.soundUri
        alarmSoundButton = null
        var volumeValue = initial.volume
        var gradualEnabled = initial.gradual
        var vibrationEnabled = initial.vibration

        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.decorView.systemUiVisibility = 0

        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            setBackgroundColor(pageBackground)
            isVerticalScrollBarEnabled = false
        }
        val root = column().apply {
            setPadding(dp(22), dp(18), dp(22), dp(28))
            setBackgroundColor(pageBackground)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("‹  بازگشت", 15f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { showAlarmScreen() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(label("TIMEMATE", 13f, muted, true, Gravity.END))
        root.addView(header)
        addGap(root, 22)
        root.addView(label(if (existing == null) "آلارم جدید" else "ویرایش آلارم", 27f, primaryText, true, Gravity.START))
        root.addView(label("جزئیات بیدارباش خودت را تنظیم کن", 13f, muted, false, Gravity.START))
        addGap(root, 22)

        fun section(title: String, subtitle: String? = null): LinearLayout {
            val card = column().apply {
                setPadding(dp(16), dp(14), dp(16), dp(14))
                setBackground(rounded(surface, 18))
                TimeMateTheme.applyRaised(this, this@MainActivity, 18, surface)
            }
            card.addView(label(title, 15f, gold, true, Gravity.START))
            if (subtitle != null) card.addView(label(subtitle, 11f, muted, false, Gravity.START))
            addGap(card, 10)
            root.addView(card, matchWrap())
            addGap(root, 12)
            return card
        }

        val timeCard = section("زمان آلارم", "ساعت و دقیقه را انتخاب کن")
        val timeRow = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_LTR }
        fun timePicker(value: Int, max: Int): TimeWheelPicker =
            TimeWheelPicker(this, max, value, gold, Color.rgb(255, 250, 235), Color.rgb(31, 33, 39))
        val hourPicker = timePicker(initial.hour, 23)
        val minutePicker = timePicker(initial.minute, 59)
        timeRow.addView(hourPicker, LinearLayout.LayoutParams(dp(124), dp(174)))
        timeRow.addView(label(":", 30f, gold, true, Gravity.CENTER).apply { setPadding(dp(8), 0, dp(8), 0) })
        timeRow.addView(minutePicker, LinearLayout.LayoutParams(dp(124), dp(174)))
        timeCard.addView(timeRow)

        val nameCard = section("عنوان آلارم")
        val nameInput = EditText(this).apply {
            setText(initial.label)
            hint = "مثلاً بیدار شدن، جلسه، دارو..."
            textSize = 15f
            setTextColor(primaryText)
            setHintTextColor(muted)
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackground(rounded(Color.rgb(38, 39, 43), 12))
        }
        nameCard.addView(nameInput, matchWrap())

        val repeatCard = section("تکرار", "برای تکرار هفتگی، روزهای موردنظر را انتخاب کن")
        val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; }
        val days = listOf(Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY, Calendar.FRIDAY)
        val dayLabels = if (isEnglishHome) TimeMateCalendarUi.weekdayLabels(this) else listOf("ش", "ی", "د", "س", "چ", "پ", "ج")
        val dayViews = mutableMapOf<Int, TextView>()
        fun refreshDays() {
            dayViews.forEach { (day, view) ->
                val selected = day in selectedDays
                view.setTextColor(if (selected) Color.BLACK else primaryText)
                view.setBackground(rounded(if (selected) gold else Color.rgb(43, 43, 47), 12))
            }
        }
        days.forEachIndexed { index, day ->
            val chip = label(dayLabels[index], 14f, primaryText, true, Gravity.CENTER).apply {
                setPadding(0, dp(10), 0, dp(10))
                setBackground(rounded(Color.rgb(43, 43, 47), 12))
                isClickable = true
                setOnClickListener {
                    if (!selectedDays.add(day)) selectedDays.remove(day)
                    refreshDays()
                }
            }
            dayViews[day] = chip
            dayRow.addView(chip, LinearLayout.LayoutParams(0, dp(44), 1f).apply { if (index != 6) marginEnd = dp(5) })
        }
        repeatCard.addView(dayRow, matchWrap())
        refreshDays()

        val snoozeCard = section("مدت چرت (Snooze)", "بعد از زدن دکمه چرت، آلارم دوباره فعال می‌شود")
        val snoozeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val snoozeButtons = mutableMapOf<Int, TextView>()
        fun refreshSnooze() {
            snoozeButtons.forEach { (value, view) ->
                val selected = value == snooze
                view.setTextColor(if (selected) Color.BLACK else primaryText)
                view.setBackground(rounded(if (selected) gold else Color.rgb(43, 43, 47), 11))
            }
        }
        listOf(3, 5, 10, 15).forEach { value ->
            val chip = label("$value", 14f, primaryText, true, Gravity.CENTER).apply {
                setBackground(rounded(Color.rgb(43, 43, 47), 11))
                isClickable = true
                setOnClickListener { snooze = value; refreshSnooze() }
            }
            snoozeButtons[value] = chip
            snoozeRow.addView(chip, LinearLayout.LayoutParams(0, dp(42), 1f).apply { if (value != 15) marginEnd = dp(7) })
        }
        snoozeCard.addView(snoozeRow, matchWrap())
        refreshSnooze()
        snoozeCard.addView(label("زمان دلخواه را هم می‌توانیم در نسخه بعد اضافه کنیم.", 10f, muted, false, Gravity.START))

        val soundCard = section("صدای زنگ", "برای هر آلارم، صدای جداگانه انتخاب کن")
        lateinit var soundButton: TextView
        fun refreshAlarmSoundButton() {
            val display = if (editingAlarmSoundUri.isNotBlank()) "آهنگ انتخابی از گوشی" else soundName
            soundButton.text = "♫   $display     تغییر صدا"
        }
        soundButton = actionButton("♫   $soundName     تغییر صدا", Color.rgb(43, 43, 47), gold) {
            val choices = arrayOf("♪  آهنگ‌های داخلی TimeMate", "▣  انتخاب آهنگ از گوشی", "◉  صدای پیش‌فرض گوشی", "خاموش")
            val dialog = AlertDialog.Builder(this).setTitle("انتخاب موسیقی آلارم")
                .setItems(choices) { dialog, which ->
                    when (which) {
                        0 -> showBuiltInMusicPicker { selected ->
                            soundName = selected
                            editingAlarmSoundUri = ""
                            refreshAlarmSoundButton()
                        }
                        1 -> {
                            val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*"
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                            }
                            try { startActivityForResult(picker, alarmSoundPickerRequest) }
                            catch (_: Exception) { android.widget.Toast.makeText(this, "امکان باز کردن فایل‌های صوتی وجود ندارد", android.widget.Toast.LENGTH_LONG).show() }
                        }
                        2 -> { soundName = "پیش‌فرض"; editingAlarmSoundUri = ""; refreshAlarmSoundButton() }
                        3 -> { soundName = "بی‌صدا"; editingAlarmSoundUri = ""; refreshAlarmSoundButton() }
                    }
                    dialog.dismiss()
                }.create()
            dialog.show()
            LuxuryConfirmDialog.style(dialog, this)
        }
        alarmSoundButton = soundButton
        soundCard.addView(soundButton, LinearLayout.LayoutParams(-1, dp(46)))
        if (editingAlarmSoundUri.isNotBlank()) soundButton.text = "♫   آهنگ انتخابی از گوشی     تغییر صدا"
        soundCard.addView(label("می‌توانی صدای پیش‌فرض را نگه داری یا یک فایل صوتی از گوشی انتخاب کنی.", 10f, muted, false, Gravity.START))

        val volumeCard = section("بلندی صدای نهایی", "آلارم به‌تدریج تا این سطح صدا افزایش پیدا می‌کند")
        val volumeLabel = label("$volumeValue٪", 19f, primaryText, true, Gravity.CENTER)
        volumeCard.addView(volumeLabel, matchWrap())
        val volumeSeek = SeekBar(this).apply {
            max = 100
            progress = volumeValue
            progressTintList = android.content.res.ColorStateList.valueOf(gold)
            thumbTintList = android.content.res.ColorStateList.valueOf(gold)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    volumeValue = progress
                    volumeLabel.text = "$progress٪"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        volumeCard.addView(volumeSeek, matchWrap())

        val optionsCard = section("رفتار آلارم")
        val gradualSwitch = Switch(this).apply {
            text = "افزایش تدریجی صدا طی ۳۰ ثانیه"
            setTextColor(primaryText)
            isChecked = gradualEnabled
            buttonTintList = android.content.res.ColorStateList.valueOf(gold)
            setOnCheckedChangeListener { _, checked -> gradualEnabled = checked }
        }
        optionsCard.addView(gradualSwitch, matchWrap())
        val vibrationSwitch = Switch(this).apply {
            text = "لرزش گوشی"
            setTextColor(primaryText)
            isChecked = vibrationEnabled
            buttonTintList = android.content.res.ColorStateList.valueOf(gold)
            setOnCheckedChangeListener { _, checked -> vibrationEnabled = checked }
        }
        optionsCard.addView(vibrationSwitch, matchWrap())

        val save = actionButton("ذخیره تنظیمات  ✓", gold, Color.BLACK) {
            val name = nameInput.text.toString().trim().ifEmpty { "آلارم" }
            val updated = AlarmItem(hourPicker.value, minutePicker.value, true, name, selectedDays.toSet(), snooze, volumeValue, gradualEnabled, vibrationEnabled, soundName, editingAlarmSoundUri)
            if (editIndex == null) {
                alarmItems.add(updated)
            } else if (editIndex in alarmItems.indices) {
                alarmItems[editIndex] = updated.copy(enabled = alarmItems[editIndex].enabled)
            }
            alarmItems.sortWith(compareBy<AlarmItem> { it.hour }.thenBy { it.minute })
            saveAlarmItems()
            syncAlarmSchedules()
            updateHomeBadges()
            showAlarmScreen()
        }
        root.addView(save, LinearLayout.LayoutParams(-1, dp(56)))
        addGap(root, 10)
        if (existing != null) {
            root.addView(actionButton("حذف این آلارم", Color.rgb(65, 34, 34), Color.rgb(255, 170, 160)) {
                LuxuryConfirmDialog.show(
                    context = this,
                    title = "حذف آلارم؟",
                    message = "این آلارم از فهرست بیدارباش حذف می‌شود و دیگر در زمان تعیین‌شده اجرا نخواهد شد.",
                    positiveText = "حذف آلارم",
                    accentColor = Color.rgb(224, 190, 122)
                ) {
                    if (editIndex != null && editIndex in alarmItems.indices) alarmItems.removeAt(editIndex)
                    saveAlarmItems()
                    syncAlarmSchedules()
                    updateHomeBadges()
                    showAlarmScreen()
                }
            }, LinearLayout.LayoutParams(-1, dp(48)))
        }
        scroll.addView(root)
        setContentView(scroll)
    }

    private var alarmHomeBadge: TextView? = null
    private var reminderHomeBadge: TextView? = null
    private var medicationHomeBadge: TextView? = null

    private fun createHomeBadge(): TextView = TextView(this).apply {
        gravity = Gravity.CENTER
        textSize = 11f
        setTextColor(Color.rgb(20, 18, 14))
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        background = GradientDrawable().apply {
            setColor(Color.rgb(245, 211, 139))
            cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.rgb(255, 239, 199))
        }
        elevation = dp(5).toFloat()
        visibility = View.GONE
    }

    private fun updateHomeBadges() {
        if (alarmHomeBadge == null && reminderHomeBadge == null && medicationHomeBadge == null) return
        loadAlarmItems()
        val activeAlarms = alarmItems.count { it.enabled }
        val activeGeneral = ReminderStore.all(this).count { it.enabled }
        val activeMedication = MedicationReminderStore.all(this).count { it.enabled }
        val activeReminders = activeGeneral
        alarmHomeBadge?.apply {
            text = activeAlarms.toString()
            visibility = if (activeAlarms > 0) View.VISIBLE else View.GONE
            contentDescription = "$activeAlarms آلارم فعال"
        }
        reminderHomeBadge?.apply {
            text = activeReminders.toString()
            visibility = if (activeReminders > 0) View.VISIBLE else View.GONE
            contentDescription = "$activeReminders یادآور فعال"
        }
        medicationHomeBadge?.apply {
            text = activeMedication.toString()
            visibility = if (activeMedication > 0) View.VISIBLE else View.GONE
            contentDescription = "$activeMedication یادآور دارویی فعال"
        }
    }

    private fun homeDateText(): String {
        val now = Date()
        val showPersian = !isEnglishHome.xor(showAlternateCalendar)
        if (!showPersian) {
            return SimpleDateFormat("EEEE, d MMMM yyyy", Locale.US).format(now)
        }

        val gregorian = java.util.Calendar.getInstance().apply { time = now }
        val gy = gregorian.get(java.util.Calendar.YEAR)
        val gm = gregorian.get(java.util.Calendar.MONTH) + 1
        val gd = gregorian.get(java.util.Calendar.DAY_OF_MONTH)
        val (year, monthNumber, day) = gregorianToJalali(gy, gm, gd)

        val weekdays = arrayOf("", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه")
        val months = arrayOf(
            "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
            "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
        )
        val dayName = weekdays[gregorian.get(java.util.Calendar.DAY_OF_WEEK)]
        val month = months[monthNumber - 1]
        return displayDigits("$dayName، $day $month $year")
    }

    // Gregorian-to-Jalali conversion; independent of Android ICU and device locale.
    private fun gregorianToJalali(gy: Int, gm: Int, gd: Int): Triple<Int, Int, Int> {
        val monthDays = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 -
            (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + monthDays[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + days / 31
            jd = 1 + days % 31
        } else {
            jm = 7 + (days - 186) / 30
            jd = 1 + (days - 186) % 30
        }
        return Triple(jy, jm, jd)
    }

    private fun displayDigits(value: String): String {
        if (isEnglishHome) return value
        val persianDigits = charArrayOf('۰','۱','۲','۳','۴','۵','۶','۷','۸','۹')
        return buildString(value.length) {
            value.forEach { ch -> append(if (ch in '0'..'9') persianDigits[ch - '0'] else ch) }
        }
    }

    private fun updateHomeDateAndLanguage() {
        if (::languageToggleView.isInitialized) languageToggleView.text = if (isEnglishHome) "EN" else "FA"
        if (::dateView.isInitialized) dateView.text = homeDateText()
        if (::clockView.isInitialized) clockView.text = displayDigits(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()))
        updateHomeBadges()
    }

    /**
     * Custom time wheel. Drawn by the app itself (no Android NumberPicker internals),
     * so typography and contrast stay consistent across Samsung/Android versions.
     */
    private inner class TimeWheelPicker(
        context: Context,
        private val maximum: Int,
        initialValue: Int,
        private val accentColor: Int,
        private val numberColor: Int,
        private val wheelBackground: Int
    ) : View(context) {
        var value: Int = initialValue.coerceIn(0, maximum)
            set(newValue) {
                val normalized = ((newValue % (maximum + 1)) + maximum + 1) % (maximum + 1)
                if (field != normalized) {
                    val old = field
                    field = normalized
                    invalidate()
                    valueListener?.invoke(old, normalized)
                }
            }

        private var valueListener: ((Int, Int) -> Unit)? = null
        private val mainPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = numberColor
        }
        private val sidePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            color = numberColor
        }
        private val accentPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
        }
        private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            alpha = 24
            style = android.graphics.Paint.Style.FILL
        }
        private var downY = 0f
        private var lastY = 0f
        private var moved = false
        private val stepDistance get() = dp(34).toFloat()

        init {
            isClickable = true
            isFocusable = true
            contentDescription = "انتخاب عدد؛ برای تغییر به بالا یا پایین بکشید"
        }

        fun setOnValueChangedListener(listener: (Int, Int) -> Unit) {
            valueListener = listener
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val cx = w / 2f
            val cy = h / 2f
            val radius = dp(16).toFloat()
            val rect = android.graphics.RectF(dp(3).toFloat(), cy - dp(29), w - dp(3).toFloat(), cy + dp(29))
            val bg = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = wheelBackground
                style = android.graphics.Paint.Style.FILL
            }
            canvas.drawRoundRect(android.graphics.RectF(0f, 0f, w, h), radius, radius, bg)
            canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), fillPaint)
            canvas.drawRoundRect(rect, dp(12).toFloat(), dp(12).toFloat(), accentPaint)

            val selectedSize = 43f * resources.displayMetrics.scaledDensity
            val sideSize = 25f * resources.displayMetrics.scaledDensity
            mainPaint.textSize = selectedSize
            sidePaint.textSize = sideSize

            val top = ((value - 1 + maximum + 1) % (maximum + 1))
            val bottom = ((value + 1) % (maximum + 1))
            val top2 = ((value - 2 + 2 * (maximum + 1)) % (maximum + 1))
            val bottom2 = ((value + 2) % (maximum + 1))

            sidePaint.alpha = 105
            canvas.drawText(String.format(Locale.US, "%02d", top2), cx, cy - dp(88).toFloat(), sidePaint)
            sidePaint.alpha = 175
            canvas.drawText(String.format(Locale.US, "%02d", top), cx, cy - dp(48).toFloat(), sidePaint)
            mainPaint.color = numberColor
            val baseline = cy - (mainPaint.ascent() + mainPaint.descent()) / 2f
            canvas.drawText(String.format(Locale.US, "%02d", value), cx, baseline, mainPaint)
            sidePaint.alpha = 175
            canvas.drawText(String.format(Locale.US, "%02d", bottom), cx, cy + dp(58).toFloat(), sidePaint)
            sidePaint.alpha = 105
            canvas.drawText(String.format(Locale.US, "%02d", bottom2), cx, cy + dp(98).toFloat(), sidePaint)
        }

        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    downY = event.y
                    lastY = event.y
                    moved = false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val delta = event.y - lastY
                    if (kotlin.math.abs(event.y - downY) > dp(5)) moved = true
                    if (kotlin.math.abs(delta) >= stepDistance) {
                        val steps = (delta / stepDistance).toInt()
                        value = value - steps
                        lastY += steps * stepDistance
                    }
                    return true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        if (event.y < height / 2f) value = value - 1 else value = value + 1
                    }
                    performClick()
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun showStopwatch() {
        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.decorView.systemUiVisibility = 0
        stopwatchScreenOpen = true
        clockHandler.removeCallbacks(stopwatchTick)
        clockHandler.removeCallbacks(countdownTick)
        val root = column().apply {
            setPadding(dp(22), dp(24), dp(22), dp(30))
            setBackgroundColor(pageBackground)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val stopwatchScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(pageBackground)
            addView(root)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = label("‹  بازگشت", 16f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { closeStopwatch() }
        }
        top.addView(back, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("TIMEMATE", 14f, muted, true, Gravity.END))
        root.addView(top)
        addGap(root, 34)
        root.addView(label("زمان‌سنج", 24f, primaryText, true, Gravity.CENTER))
        root.addView(label("حالت دلخواهت را انتخاب کن", 13f, muted, false, Gravity.CENTER))
        addGap(root, 20)

        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        modes.addView(actionButton("کرنومتر", if (!countdownMode) gold else surface, if (!countdownMode) Color.BLACK else primaryText) {
            countdownMode = false
            showStopwatch()
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        modes.addView(spaceWidth(10))
        modes.addView(actionButton("شمارش معکوس", if (countdownMode) gold else surface, if (countdownMode) Color.BLACK else primaryText) {
            countdownMode = true
            showStopwatch()
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(modes)
        addGap(root, 26)

        val card = column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
            setBackground(roundedGradient(intArrayOf(Color.rgb(48, 41, 29), Color.rgb(29, 28, 27)), 24))
        }
        if (!countdownMode) {
            stopwatchDisplay = label(formatElapsed(stopwatchElapsed), 42f, primaryText, true, Gravity.CENTER)
            card.addView(stopwatchDisplay)
            card.addView(label("ساعت : دقیقه : ثانیه . صدم", 11f, muted, false, Gravity.CENTER))
        } else {
            val elapsed = countdownElapsedBeforePause + if (countdownRunning) (SystemClock.elapsedRealtime() - countdownStartedAt) else 0L
            val remaining = countdownDuration - elapsed
            countdownDisplay = label(if (remaining >= 0L) formatElapsed(remaining) else "-" + formatElapsed(-remaining), 42f, primaryText, true, Gravity.CENTER)
            card.addView(countdownDisplay)
            card.addView(label("زمان تنظیم‌شده: " + formatElapsed(countdownDuration), 12f, gold, false, Gravity.CENTER))
            countdownStatus = label(if (countdownAlerted) "زمان تمام شده؛ شمارش اضافه فعال است" else "برای تعیین زمان، دکمه تنظیم زمان را بزن", 11f, muted, false, Gravity.CENTER)
            card.addView(countdownStatus)
        }
        root.addView(card, matchWrap())
        addGap(root, 22)

        if (countdownMode) {
            root.addView(actionButton("تنظیم زمان", surface, gold) { showCountdownDurationPicker() }, LinearLayout.LayoutParams(-1, dp(48)))
            addGap(root, 10)
        }
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        if (!countdownMode) {
            controls.addView(actionButton(if (stopwatchRunning) "توقف" else "شروع", gold, Color.BLACK) {
                if (stopwatchRunning) pauseStopwatch() else startStopwatch()
            }, LinearLayout.LayoutParams(0, dp(54), 1f))
            controls.addView(spaceWidth(10))
            controls.addView(actionButton("دور / ثبت", surface, primaryText) { recordLap() }, LinearLayout.LayoutParams(0, dp(54), 1f))
            controls.addView(spaceWidth(10))
            controls.addView(actionButton("بازنشانی", surface, primaryText) { resetStopwatch() }, LinearLayout.LayoutParams(0, dp(54), 1f))
        } else {
            controls.addView(actionButton(if (countdownRunning) "توقف" else "شروع", gold, Color.BLACK) {
                if (countdownRunning) pauseCountdown() else startCountdown()
            }, LinearLayout.LayoutParams(0, dp(54), 1f))
            controls.addView(spaceWidth(10))
            controls.addView(actionButton("بازنشانی", surface, primaryText) { resetCountdown() }, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
        root.addView(controls)
        if (!countdownMode) {
            addGap(root, 24)
            root.addView(label("دورهای ثبت‌شده", 17f, primaryText, true, Gravity.START))
            addGap(root, 8)
            lapList = column()
            val lapsScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(lapList) }
            root.addView(lapsScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            addGap(root, 18)
            root.addView(label("پس از رسیدن به صفر، تایمر متوقف نمی‌شود و زمان اضافه را با علامت منفی نشان می‌دهد.", 12f, muted, false, Gravity.CENTER))
        }
        setContentView(stopwatchScroll)
        if (stopwatchRunning && !countdownMode) clockHandler.post(stopwatchTick)
        if (countdownRunning && countdownMode) clockHandler.post(countdownTick)
    }

    private fun showCountdownDurationPicker() {
        if (countdownRunning) return

        // Keep the existing premium dark-and-gold screen; brighten only the number wheels.
        val ink = Color.rgb(53, 47, 39)
        val secondary = muted
        val goldLight = Color.rgb(245, 224, 177)
        val champagne = Color.rgb(255, 247, 229)
        val champagneEdge = Color.rgb(226, 202, 151)

        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.decorView.systemUiVisibility = 0

        val currentTotalSeconds = countdownDuration / 1000L
        val initialHours = (currentTotalSeconds / 3600L).coerceAtMost(99L).toInt()
        val initialMinutes = ((currentTotalSeconds % 3600L) / 60L).toInt()
        val initialSeconds = (currentTotalSeconds % 60L).toInt()

        val root = column().apply {
            setPadding(dp(22), dp(20), dp(22), dp(30))
            setBackgroundColor(pageBackground)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val durationScroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            setBackgroundColor(pageBackground)
            addView(root)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(label("‹  بازگشت", 15f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { showStopwatch() }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("TIMEMATE", 13f, muted, true, Gravity.END))
        root.addView(top)
        addGap(root, 28)

        root.addView(label("تنظیم زمان", 25f, primaryText, true, Gravity.CENTER))
        root.addView(label("ساعت، دقیقه و ثانیه را انتخاب کن", 13f, muted, false, Gravity.CENTER))
        addGap(root, 26)

        val preview = label("", 34f, if (isLightTheme) TimeMateTheme.ink(this@MainActivity) else goldLight, true, Gravity.CENTER).apply {
            setPadding(dp(12), dp(18), dp(12), dp(18))
            setBackground(if (isLightTheme) roundedGradient(intArrayOf(Color.rgb(255, 255, 252), Color.rgb(245, 242, 234)), 22) else roundedGradient(intArrayOf(Color.rgb(48, 41, 29), Color.rgb(29, 28, 27)), 22))
            TimeMateTheme.applyRaised(this, this@MainActivity, 22, if (isLightTheme) TimeMateTheme.surface(this@MainActivity) else Color.rgb(29, 28, 27))
        }

        val pickersRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(18), dp(8), dp(18))
            setBackground(rounded(surface, 24))
        }

        fun createPicker(max: Int, initial: Int, caption: String): LinearLayout {
            val holder = column().apply { gravity = Gravity.CENTER }
            holder.addView(label(caption, 13f, gold, true, Gravity.CENTER))
            val picker = TimeWheelPicker(this, max, initial, champagneEdge, ink, champagne)
            holder.addView(picker, LinearLayout.LayoutParams(-1, dp(190)))
            holder.tag = picker
            return holder
        }

        val hoursHolder = createPicker(99, initialHours, "ساعت")
        val minutesHolder = createPicker(59, initialMinutes, "دقیقه")
        val secondsHolder = createPicker(59, initialSeconds, "ثانیه")
        val hoursPicker = hoursHolder.tag as TimeWheelPicker
        val minutesPicker = minutesHolder.tag as TimeWheelPicker
        val secondsPicker = secondsHolder.tag as TimeWheelPicker

        fun refreshPreview() {
            preview.text = String.format(Locale.getDefault(), "%02d : %02d : %02d",
                hoursPicker.value, minutesPicker.value, secondsPicker.value)
        }
        val listener: (Int, Int) -> Unit = { _, _ -> refreshPreview() }
        hoursPicker.setOnValueChangedListener(listener)
        minutesPicker.setOnValueChangedListener(listener)
        secondsPicker.setOnValueChangedListener(listener)
        refreshPreview()

        val pickerParams = LinearLayout.LayoutParams(0, -2, 1f)
        pickersRow.addView(hoursHolder, pickerParams)
        pickersRow.addView(spaceWidth(5))
        pickersRow.addView(minutesHolder, pickerParams)
        pickersRow.addView(spaceWidth(5))
        pickersRow.addView(secondsHolder, pickerParams)

        root.addView(preview, matchWrap())
        addGap(root, 18)
        root.addView(pickersRow, matchWrap())
        addGap(root, 12)
        root.addView(label("برای تغییر هر عدد، چرخ مربوط به آن را بالا و پایین بکش.", 12f, muted, false, Gravity.CENTER))
        addGap(root, 24)

        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        buttons.addView(actionButton("انصراف", surface, primaryText) {
            showStopwatch()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        buttons.addView(spaceWidth(12))
        buttons.addView(actionButton("ثبت زمان  ✓", gold, Color.BLACK) {
            val total = (hoursPicker.value * 3600L + minutesPicker.value * 60L + secondsPicker.value) * 1000L
            if (total > 0L) {
                countdownDuration = total
                resetCountdown()
            } else {
                android.widget.Toast.makeText(this, "زمان باید بیشتر از صفر باشد", android.widget.Toast.LENGTH_SHORT).show()
            }
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        root.addView(buttons)
        setContentView(durationScroll)
    }

    private fun startCountdown() {
        if (countdownRunning) return
        countdownStartedAt = SystemClock.elapsedRealtime()
        countdownRunning = true
        showStopwatch()
    }

    private fun pauseCountdown() {
        if (!countdownRunning) return
        countdownElapsedBeforePause += SystemClock.elapsedRealtime() - countdownStartedAt
        countdownRunning = false
        clockHandler.removeCallbacks(countdownTick)
        showStopwatch()
    }

    private fun resetCountdown() {
        countdownRunning = false
        countdownElapsedBeforePause = 0L
        countdownAlerted = false
        clockHandler.removeCallbacks(countdownTick)
        showStopwatch()
    }

    private fun signalCountdownFinished() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900)
            clockHandler.postDelayed({ tone.release() }, 1200)
        } catch (_: Exception) { }
        try {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 180, 350, 180, 600), -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0, 350, 180, 350, 180, 600), -1)
            }
        } catch (_: Exception) { }
    }

    private fun actionButton(title: String, bg: Int, fg: Int, action: () -> Unit): TextView =
        label(title, 14f, fg, true, Gravity.CENTER).apply {
            setBackground(rounded(bg, 16))
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun startStopwatch() {
        if (stopwatchRunning) return
        stopwatchBase = SystemClock.elapsedRealtime() - stopwatchElapsed
        stopwatchRunning = true
        showStopwatch()
    }

    private fun pauseStopwatch() {
        if (!stopwatchRunning) return
        stopwatchElapsed = SystemClock.elapsedRealtime() - stopwatchBase
        stopwatchRunning = false
        clockHandler.removeCallbacks(stopwatchTick)
        showStopwatch()
    }

    private fun resetStopwatch() {
        stopwatchRunning = false
        stopwatchElapsed = 0L
        stopwatchLapCount = 0
        clockHandler.removeCallbacks(stopwatchTick)
        showStopwatch()
    }

    private fun recordLap() {
        if (stopwatchElapsed == 0L && !stopwatchRunning) return
        if (stopwatchRunning) stopwatchElapsed = SystemClock.elapsedRealtime() - stopwatchBase
        stopwatchLapCount++
        val item = label("دور " + stopwatchLapCount + "     " + formatElapsed(stopwatchElapsed), 14f, primaryText, false, Gravity.START).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackground(rounded(surface, 12))
        }
        lapList.addView(item, 0, matchWrap())
        addGap(lapList, 6)
    }

    private fun returnToHome() {
        alarmScreenOpen = false
        alarmEditorOpen = false
        stopwatchScreenOpen = false
        clockHandler.removeCallbacks(stopwatchTick)
        clockHandler.removeCallbacks(countdownTick)
        if (::homePage.isInitialized) setContentView(homePage)
    }

    private fun closeStopwatch() {
        returnToHome()
    }

    private fun formatElapsed(ms: Long): String {
        val centiseconds = (ms / 10) % 100
        val seconds = (ms / 1000) % 60
        val minutes = (ms / 60000) % 60
        val hours = ms / 3600000
        return String.format(Locale.getDefault(), "%02d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == alarmSoundPickerRequest && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                editingAlarmSoundUri = uri.toString()
                alarmSoundButton?.text = "♫   آهنگ انتخابی از گوشی     تغییر صدا"
                alarmSoundButton?.let { it.isSelected = true }
            } catch (_: Exception) {
                android.widget.Toast.makeText(this, "دسترسی به فایل انتخاب‌شده ذخیره نشد؛ دوباره انتخابش کن.", android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        when {
            alarmEditorOpen -> showAlarmScreen()
            alarmScreenOpen -> {
                returnToHome()
            }
            stopwatchScreenOpen -> closeStopwatch()
            else -> super.onBackPressed()
        }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun label(value: String, size: Float, color: Int, bold: Boolean, gravityValue: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = gravityValue
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(2), dp(4), dp(2), dp(4))
            includeFontPadding = true
        }

    private fun featureTile(icon: String, title: String, subtitle: String, wide: Boolean = false): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(surface, 20)
            applyHomeRaised(this, 20, surface)
            isFocusable = true
            val iconView = label(icon, if (wide) 30f else 25f, gold, false, Gravity.CENTER)
            addView(iconView, LinearLayout.LayoutParams(dp(48), -1))
            val texts = column()
            texts.addView(label(title, 14f, primaryText, true, Gravity.START))
            texts.addView(label(subtitle, 11f, muted, false, Gravity.START))
            addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            setOnTouchListener { view, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(90).start()
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(130).start()
                }
                false
            }
        }

    /** Home-only neumorphic surfaces: soft two-sided light shadows and restrained dark relief. */
    private fun applyHomeRaised(view: View, radius: Int, baseColor: Int = surface) {
        if (isLightTheme) {
            TimeMateTheme.applyRaised(view, this, radius, baseColor)
        } else {
            view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            view.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(34, 36, 41), Color.rgb(23, 24, 28))).apply {
                cornerRadius = dp(radius).toFloat()
                setStroke(dp(1), Color.rgb(48, 50, 56))
            }
            view.elevation = dp(2).toFloat()
        }
    }

    private fun applyHomeInset(view: View, radius: Int, baseColor: Int = surface) {
        if (isLightTheme) {
            TimeMateTheme.applyInset(view, this, radius, baseColor)
        } else {
            view.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 9, 12), Color.rgb(25, 27, 32))).apply {
                cornerRadius = dp(radius).toFloat()
                setStroke(dp(1), Color.rgb(42, 44, 50))
            }
            view.elevation = 0f
        }
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        val lightFill = isLightTheme && color != gold
        setColor(if (lightFill) surface else color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), if (isLightTheme) TimeMateTheme.border(this@MainActivity) else Color.rgb(48, 47, 45))
    }

    private fun roundedGradient(colors: IntArray, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        if (isLightTheme) intArrayOf(Color.rgb(255, 255, 252), Color.rgb(245, 242, 234)) else colors
    ).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), if (isLightTheme) TimeMateTheme.border(this@MainActivity) else Color.rgb(91, 75, 49))
    }

    private fun addGap(parent: LinearLayout, height: Int) {
        parent.addView(View(this), LinearLayout.LayoutParams(1, dp(height)))
    }

    private fun spaceWidth(width: Int) = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(width), 1)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        clockHandler.removeCallbacks(clockTick)
        super.onDestroy()
    }
}
