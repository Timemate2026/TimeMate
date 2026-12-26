package com.timemate.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.icu.util.Calendar
import android.icu.util.GregorianCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Stable custom date selector: no NumberPicker internals or platform font resets. */
object TimeMateCalendarUi {
    private const val PREFS = "timemate_settings"
    private const val KEY_ENGLISH = "english"
    private val faMonths = arrayOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
    private val enMonths = arrayOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    private val faWeekdays = arrayOf("ش", "ی", "د", "س", "چ", "پ", "ج")
    private val enWeekdays = arrayOf("Sa", "Su", "Mo", "Tu", "We", "Th", "Fr")

    fun isEnglish(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENGLISH, false)

    fun setEnglish(context: Context, english: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENGLISH, english).apply()
    }

    private fun calendar(english: Boolean): Calendar =
        if (english) GregorianCalendar(TimeZone.getDefault(), ULocale.US)
        else Calendar.getInstance(TimeZone.getDefault(), ULocale("fa_IR@calendar=persian"))

    private fun digits(value: String, english: Boolean): String {
        if (english) return value
        val fa = charArrayOf('۰','۱','۲','۳','۴','۵','۶','۷','۸','۹')
        return buildString(value.length) { value.forEach { ch -> append(if (ch in '0'..'9') fa[ch - '0'] else ch) } }
    }

    fun formatDate(context: Context, millis: Long): String {
        val english = isEnglish(context)
        val c = calendar(english).apply { timeInMillis = millis }
        val year = c.get(Calendar.YEAR)
        val month = c.get(Calendar.MONTH)
        val day = c.get(Calendar.DAY_OF_MONTH)
        val monthName = if (english) enMonths[month.coerceIn(0, 11)] else faMonths[month.coerceIn(0, 11)]
        return if (english) "$monthName $day, $year" else "${digits(year.toString(), false)}  $monthName  ${digits(day.toString(), false)}"
    }

    fun show(context: Context, initialMillis: Long, onSelected: (Long) -> Unit) {
        val english = isEnglish(context)
        val selected = calendar(english).apply { timeInMillis = initialMillis }
        var year = selected.get(Calendar.YEAR)
        var month = selected.get(Calendar.MONTH)
        var day = selected.get(Calendar.DAY_OF_MONTH)
        val light = TimeMateTheme.isLight(context)
        val bg = if (light) Color.rgb(249, 247, 241) else Color.rgb(19, 25, 34)
        val panel = if (light) Color.rgb(255, 254, 250) else Color.rgb(239, 246, 249)
        val ink = if (light) Color.rgb(28, 28, 26) else Color.rgb(27, 43, 58)
        val teal = if (light) Color.rgb(224, 112, 36) else Color.rgb(24, 126, 133)
        val blue = if (light) Color.rgb(184, 104, 55) else Color.rgb(80, 119, 164)
        val gold = if (light) Color.rgb(224, 112, 36) else Color.rgb(225, 190, 126)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (english) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
            setPadding(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 14))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(bg, if (light) Color.rgb(255, 254, 250) else Color.rgb(29, 42, 55))).apply {
                cornerRadius = dp(context, 24).toFloat()
                setStroke(dp(context, 1), if (light) Color.rgb(205, 201, 191) else Color.rgb(83, 112, 132))
            }
        }
        fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
            text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        }
        root.addView(label(if (english) "SELECT DATE" else "انتخاب تاریخ", 21f, gold, true), LinearLayout.LayoutParams(-1, dp(context, 38)))
        root.addView(label(if (english) "Large, fixed-size date controls" else "انتخاب روز، ماه و سال", 13f, Color.rgb(184, 207, 220)), LinearLayout.LayoutParams(-1, dp(context, 30)))

        val columns = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val dayValue = label("", 27f, ink, true)
        val monthValue = label("", 21f, ink, true)
        val yearValue = label("", 25f, ink, true)
        val preview = label("", 18f, if (light) ink else Color.WHITE, true).apply { setPadding(0, dp(context, 14), 0, dp(context, 10)) }

        fun maxDay(): Int {
            val temp = calendar(english).apply { clear(); set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, 1) }
            return temp.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        fun update() {
            day = day.coerceIn(1, maxDay())
            dayValue.text = digits(day.toString(), english)
            monthValue.text = if (english) enMonths[month] else faMonths[month]
            yearValue.text = digits(year.toString(), english)
            val temp = calendar(english).apply {
                clear(); set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, selected.get(Calendar.HOUR_OF_DAY)); set(Calendar.MINUTE, selected.get(Calendar.MINUTE))
                set(Calendar.SECOND, selected.get(Calendar.SECOND)); set(Calendar.MILLISECOND, selected.get(Calendar.MILLISECOND))
            }
            preview.text = formatDate(context, temp.timeInMillis)
        }
        fun controlColumn(title: String, value: TextView, accent: Int, change: (Int) -> Unit): LinearLayout {
            val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8))
                background = GradientDrawable().apply { setColor(panel); cornerRadius = dp(context, 17).toFloat(); setStroke(dp(context, 2), accent) } }
            col.addView(label(title, 12f, accent, true), LinearLayout.LayoutParams(-1, dp(context, 28)))
            fun arrow(symbol: String, delta: Int): TextView = label(symbol, 25f, accent, true).apply {
                background = GradientDrawable().apply { setColor(if (light) Color.rgb(245, 239, 226) else Color.rgb(220, 232, 238)); cornerRadius = dp(context, 10).toFloat() }
                isClickable = true; isFocusable = true
                setOnClickListener { change(delta); update() }
            }
            col.addView(arrow("＋", 1), LinearLayout.LayoutParams(-1, dp(context, 40)).apply { setMargins(dp(context, 3), dp(context, 5), dp(context, 3), dp(context, 5)) })
            col.addView(value, LinearLayout.LayoutParams(-1, dp(context, 54)))
            col.addView(arrow("−", -1), LinearLayout.LayoutParams(-1, dp(context, 40)).apply { setMargins(dp(context, 3), dp(context, 5), dp(context, 3), dp(context, 5)) })
            return col
        }
        val dayCol = controlColumn(if (english) "DAY" else "روز", dayValue, teal) { delta -> day = (day + delta - 1 + maxDay()) % maxDay() + 1 }
        val monthCol = controlColumn(if (english) "MONTH" else "ماه", monthValue, blue) { delta -> month = (month + delta + 12) % 12 }
        val yearCol = controlColumn(if (english) "YEAR" else "سال", yearValue, Color.rgb(150, 104, 67)) { delta -> year = (year + delta).coerceIn(1, 9999) }
        val ordered = if (english) listOf(dayCol, monthCol, yearCol) else listOf(yearCol, monthCol, dayCol)
        ordered.forEachIndexed { index, col ->
            columns.addView(col, LinearLayout.LayoutParams(0, dp(context, 180), 1f).apply {
                if (index != ordered.lastIndex) marginEnd = dp(context, 7)
            })
        }
        root.addView(columns)
        update()
        root.addView(preview, LinearLayout.LayoutParams(-1, dp(context, 48)))
        val dialog = AlertDialog.Builder(context).setView(root)
            .setNegativeButton(if (english) "Cancel" else "انصراف", null)
            .setPositiveButton(if (english) "Select" else "انتخاب", null).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply { setColor(bg); cornerRadius = dp(context, 24).toFloat() })
            dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * .94f).toInt(), -2)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply { setTextColor(gold); textSize = 17f; typeface = Typeface.DEFAULT_BOLD
                setOnClickListener {
                    val result = calendar(english).apply {
                        clear(); set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, day)
                        set(Calendar.HOUR_OF_DAY, selected.get(Calendar.HOUR_OF_DAY)); set(Calendar.MINUTE, selected.get(Calendar.MINUTE))
                        set(Calendar.SECOND, selected.get(Calendar.SECOND)); set(Calendar.MILLISECOND, selected.get(Calendar.MILLISECOND))
                    }
                    onSelected(result.timeInMillis); dialog.dismiss()
                }
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply { setTextColor(if (light) Color.rgb(90, 90, 86) else Color.rgb(132, 205, 199)); textSize = 16f; typeface = Typeface.DEFAULT_BOLD }
        }
        dialog.show()
    }

    fun weekdayLabels(context: Context): List<String> = if (isEnglish(context)) enWeekdays.toList() else faWeekdays.toList()
    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density + .5f).toInt()
}
