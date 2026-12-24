package com.timemate.app

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val gold = Color.rgb(214, 178, 103)
    private val dark = Color.rgb(17, 17, 17)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = dark
        window.navigationBarColor = dark

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 36, 28, 36)
            setBackgroundColor(dark)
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

        root.addView(text("TIMEMATE", 27f, gold, true))
        root.addView(text("همراه هوشمند زمان تو", 16f, Color.LTGRAY))
        root.addView(text("🐆", 76f, Color.WHITE))
        root.addView(text("سلام! من یوزی‌ام 💚", 23f, Color.WHITE, true))
        root.addView(text("نسخه آغازین برنامه آماده توسعه است.", 14f, Color.LTGRAY))

        val items = listOf("⏰  بیدارباش و هشدارها", "📝  یادآوری کارها", "⏱  کرنومتر و تایمر", "🌍  ساعت جهانی", "🎙  دستیار صوتی یوزی")
        items.forEach { label ->
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.rgb(48, 42, 31))
                textSize = 16f
            }
            root.addView(button, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 9
            })
        }
        root.addView(text("این پوسته اولیه است؛ قابلیت‌ها در مراحل بعدی پیاده‌سازی می‌شوند.", 12f, Color.GRAY))
        setContentView(root)
    }
}
