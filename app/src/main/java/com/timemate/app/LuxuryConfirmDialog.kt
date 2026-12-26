package com.timemate.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

internal object LuxuryConfirmDialog {
    fun show(
        context: Context,
        title: String,
        message: String,
        positiveText: String,
        accentColor: Int = Color.rgb(224, 190, 122),
        symbol: String = "✦",
        cancelText: String = "انصراف",
        onConfirm: () -> Unit
    ) {
        val density = context.resources.displayMetrics.density
        val light = TimeMateTheme.isLight(context)
        val accent = if (light) TimeMateTheme.gold(context) else accentColor
        val ink = TimeMateTheme.ink(context)
        val muted = TimeMateTheme.muted(context)
        val surface = TimeMateTheme.surface(context)
        val border = TimeMateTheme.border(context)
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        fun panel(color: Int, radius: Int, stroke: Int = if (light) border else Color.rgb(75, 67, 54)) =
            GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke) }
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(20))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                if (light) intArrayOf(Color.rgb(255, 255, 252), Color.rgb(245, 242, 234)) else intArrayOf(Color.rgb(37, 37, 40), Color.rgb(22, 23, 27))).apply {
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), if (light) border else Color.rgb(111, 91, 60))
            }
        }
        val emblem = TextView(context).apply {
            text = symbol
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(accent)
            background = panel(if (light) surface else Color.rgb(48, 42, 32), 30, if (light) border else Color.rgb(111, 91, 60))
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        root.addView(emblem, LinearLayout.LayoutParams(dp(58), dp(58)).apply { bottomMargin = dp(14) })
        root.addView(TextView(context).apply {
            text = title; textSize = 18f; gravity = Gravity.CENTER
            setTextColor(ink); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }, LinearLayout.LayoutParams(-1, -2))
        root.addView(TextView(context).apply {
            text = message; textSize = 13f; gravity = Gravity.CENTER
            setTextColor(muted); setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, dp(10), 0, dp(20))
        }, LinearLayout.LayoutParams(-1, -2))
        val buttons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val cancel = TextView(context).apply {
            text = cancelText; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(ink); background = panel(surface, 14, border)
            setPadding(dp(12), dp(13), dp(12), dp(13))
        }
        val confirm = TextView(context).apply {
            text = positiveText; textSize = 14f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(37, 36, 31)); typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
            background = panel(accent, 14, accent)
            setPadding(dp(12), dp(13), dp(12), dp(13))
        }
        buttons.addView(cancel, LinearLayout.LayoutParams(0, dp(48), 1f))
        buttons.addView(android.view.View(context), LinearLayout.LayoutParams(dp(10), 1))
        buttons.addView(confirm, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(buttons, LinearLayout.LayoutParams(-1, -2))
        val dialog = AlertDialog.Builder(context).setView(root).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        cancel.setOnClickListener { dialog.dismiss() }
        confirm.setOnClickListener { dialog.dismiss(); onConfirm() }
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((context.resources.displayMetrics.widthPixels - dp(44)).coerceAtLeast(dp(280)), -2)
    }
}
