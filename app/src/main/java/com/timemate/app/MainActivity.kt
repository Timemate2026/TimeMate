package com.timemate.app

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
        rowTwo.addView(featureTile("⏱", "کرنومتر", "تایمر و زمان‌سنج"), LinearLayout.LayoutParams(0, dp(112), 1f))
        rowTwo.addView(spaceWidth(10))
        rowTwo.addView(featureTile("🌍", "ساعت جهانی", "زمان شهرها"), LinearLayout.LayoutParams(0, dp(112), 1f))
        root.addView(rowTwo)
        addGap(root, 10)

        val assistant = featureTile("🎙", "دستیار صوتی یوزی", "به‌زودی با فرمان صوتی", true)
        root.addView(assistant, LinearLayout.LayoutParams(-1, dp(94)))
        addGap(root, 22)

        root.addView(label("طراحی اولیه • نسخه در حال توسعه", 11f, muted, false, Gravity.CENTER))
        scroll.addView(root)
        setContentView(scroll)
        clockHandler.post(clockTick)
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
