package com.timemate.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val gold = Color.rgb(218, 181, 108)
    private val pageBackground = Color.rgb(12, 13, 16)
    private val surface = Color.rgb(25, 26, 30)
    private val muted = Color.rgb(157, 158, 164)
    private val clockHandler = Handler(Looper.getMainLooper())
    private lateinit var clockView: TextView
    private lateinit var homeScreen: View
    private var stopwatchRunning = false
    private var stopwatchBase = 0L
    private var stopwatchElapsed = 0L
    private var stopwatchLapCount = 0
    private var stopwatchScreenOpen = false
    private lateinit var stopwatchDisplay: TextView
    private lateinit var lapList: LinearLayout
    private val stopwatchTick = object : Runnable {
        override fun run() {
            if (stopwatchScreenOpen && stopwatchRunning) {
                stopwatchElapsed = SystemClock.elapsedRealtime() - stopwatchBase
                if (::stopwatchDisplay.isInitialized) stopwatchDisplay.text = formatElapsed(stopwatchElapsed)
                clockHandler.postDelayed(this, 30)
            }
        }
    }

    private val clockTick = object : Runnable {
        override fun run() {
            if (::clockView.isInitialized) {
                clockView.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            }
            clockHandler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = pageBackground
        window.navigationBarColor = pageBackground
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val scroll = ScrollView(this).apply {
            setFillViewport(true)
            setBackgroundColor(pageBackground)
            isVerticalScrollBarEnabled = false
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(24))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // Header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = column().apply {
            addView(label("TIMEMATE", 20f, gold, true, Gravity.START))
            addView(label("همراه هوشمند زمان تو", 12f, muted, false, Gravity.START))
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val profile = label("✦", 22f, gold, true, Gravity.CENTER).apply {
            setBackground(rounded(Color.rgb(38, 34, 27), 16))
        }
        header.addView(profile, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(header)
        addGap(root, 26)

        // Greeting
        root.addView(label("سلام، خوش اومدی 👋", 21f, Color.WHITE, true, Gravity.START))
        root.addView(label("امروز رو با آرامش و تمرکز شروع کن.", 13f, muted, false, Gravity.START))
        addGap(root, 18)

        // Clock hero card
        val clockCard = column().apply {
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackground(roundedGradient(intArrayOf(Color.rgb(48, 41, 29), Color.rgb(29, 28, 27)), 24))
        }
        clockCard.addView(label("زمانِ تو", 13f, gold, true, Gravity.CENTER))
        clockView = label("--:--", 54f, Color.WHITE, true, Gravity.CENTER)
        clockCard.addView(clockView)
        clockCard.addView(label("هر لحظه، فرصتی تازه است", 12f, Color.rgb(205, 198, 185), false, Gravity.CENTER))
        root.addView(clockCard, matchWrap())
        addGap(root, 18)

        // Yuzzi welcome panel
        val yuzzi = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setBackground(rounded(surface, 20))
        }
        val yuzziText = column()
        yuzziText.addView(label("یوزی اینجاست! 💚", 17f, Color.WHITE, true, Gravity.START))
        yuzziText.addView(label("برای مدیریت روزت روی من حساب کن.", 12f, muted, false, Gravity.START))
        yuzzi.addView(yuzziText, LinearLayout.LayoutParams(0, -2, 1f))
        yuzzi.addView(label("🐆", 46f, Color.WHITE, true, Gravity.CENTER))
        root.addView(yuzzi, matchWrap())
        addGap(root, 24)

        root.addView(label("دسترسی سریع", 18f, Color.WHITE, true, Gravity.START))
        root.addView(label("ابزارهایی برای نظم دادن به زمانت", 12f, muted, false, Gravity.START))
        addGap(root, 12)

        // Feature tiles - visual layout only; actions will be wired in the next development step.
        val rowOne = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rowOne.addView(featureTile("⏰", "بیدارباش", "هشدارهای روزانه"), LinearLayout.LayoutParams(0, dp(112), 1f))
        rowOne.addView(spaceWidth(10))
        rowOne.addView(featureTile("📝", "یادآورها", "کارهای مهم"), LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowOne)
        addGap(root, 10)

        val rowTwo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val stopwatchTile = featureTile("⏱", "کرنومتر", "زمان‌سنج دقیق")
        stopwatchTile.isClickable = true
        stopwatchTile.isFocusable = true
        stopwatchTile.setOnClickListener { showStopwatch() }
        rowTwo.addView(stopwatchTile, LinearLayout.LayoutParams(0, dp(112), 1f))
        rowTwo.addView(spaceWidth(10))
        rowTwo.addView(featureTile("🌍", "ساعت جهانی", "زمان شهرها"), LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowTwo)
        addGap(root, 10)

        val assistant = featureTile("🎙", "دستیار صوتی یوزی", "به‌زودی با فرمان صوتی", true)
        root.addView(assistant, LinearLayout.LayoutParams(-1, dp(94)))
        addGap(root, 22)

        root.addView(label("طراحی اولیه • نسخه در حال توسعه", 11f, muted, false, Gravity.CENTER))
        scroll.addView(root)
        homeScreen = scroll
        setContentView(scroll)
        clockHandler.post(clockTick)
    }


    private fun showStopwatch() {
        stopwatchScreenOpen = true
        clockHandler.removeCallbacks(stopwatchTick)
        val root = column().apply {
            setPadding(dp(22), dp(24), dp(22), dp(24))
            setBackgroundColor(pageBackground)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = label("‹  بازگشت", 16f, gold, true, Gravity.START).apply {
            isClickable = true
            setOnClickListener { closeStopwatch() }
        }
        top.addView(back, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("TIMEMATE", 14f, muted, true, Gravity.END))
        root.addView(top)
        addGap(root, 46)
        root.addView(label("کرنومتر", 24f, Color.WHITE, true, Gravity.CENTER))
        root.addView(label("زمان را با دقت اندازه بگیر", 13f, muted, false, Gravity.CENTER))
        addGap(root, 42)
        val card = column().apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(28), dp(16), dp(28))
            setBackground(roundedGradient(intArrayOf(Color.rgb(48, 41, 29), Color.rgb(29, 28, 27)), 24))
        }
        stopwatchDisplay = label(formatElapsed(stopwatchElapsed), 42f, Color.WHITE, true, Gravity.CENTER)
        card.addView(stopwatchDisplay)
        card.addView(label("ساعت : دقیقه : ثانیه . صدم", 11f, muted, false, Gravity.CENTER))
        root.addView(card, matchWrap())
        addGap(root, 28)
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        controls.addView(actionButton(if (stopwatchRunning) "توقف" else "شروع", gold, Color.BLACK) {
            if (stopwatchRunning) pauseStopwatch() else startStopwatch()
        }, LinearLayout.LayoutParams(0, dp(54), 1f))
        controls.addView(spaceWidth(12))
        controls.addView(actionButton("دور / ثبت", surface, Color.WHITE) { recordLap() }, LinearLayout.LayoutParams(0, dp(54), 1f))
        controls.addView(spaceWidth(12))
        controls.addView(actionButton("بازنشانی", surface, Color.WHITE) { resetStopwatch() }, LinearLayout.LayoutParams(0, dp(54), 1f))
        root.addView(controls)
        addGap(root, 28)
        root.addView(label("دورهای ثبت‌شده", 17f, Color.WHITE, true, Gravity.START))
        addGap(root, 8)
        lapList = column()
        val lapsScroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; addView(lapList) }
        root.addView(lapsScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (stopwatchRunning) clockHandler.post(stopwatchTick)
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
        val item = label("دور " + stopwatchLapCount + "     " + formatElapsed(stopwatchElapsed), 14f, Color.WHITE, false, Gravity.START).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackground(rounded(surface, 12))
        }
        lapList.addView(item, 0, matchWrap())
        addGap(lapList, 6)
    }

    private fun closeStopwatch() {
        stopwatchScreenOpen = false
        clockHandler.removeCallbacks(stopwatchTick)
        setContentView(homeScreen)
    }

    private fun formatElapsed(ms: Long): String {
        val centiseconds = (ms / 10) % 100
        val seconds = (ms / 1000) % 60
        val minutes = (ms / 60000) % 60
        val hours = ms / 3600000
        return String.format(Locale.getDefault(), "%02d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (stopwatchScreenOpen) closeStopwatch() else super.onBackPressed()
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
            setBackground(rounded(surface, 18))
            val iconView = label(icon, if (wide) 30f else 25f, gold, false, Gravity.CENTER)
            addView(iconView, LinearLayout.LayoutParams(dp(48), -1))
            val texts = column()
            texts.addView(label(title, 14f, Color.WHITE, true, Gravity.START))
            texts.addView(label(subtitle, 11f, muted, false, Gravity.START))
            addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(48, 47, 45))
    }

    private fun roundedGradient(colors: IntArray, radius: Int) = GradientDrawable(
        GradientDrawable.Orientation.TL_BR, colors
    ).apply {
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), Color.rgb(91, 75, 49))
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
