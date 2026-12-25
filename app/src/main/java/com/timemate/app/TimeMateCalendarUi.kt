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
import android.widget.NumberPicker
import android.widget.TextView
import java.util.Date

/**
 * Calendar UI for TimeMate. Stored timestamps remain Unix/Gregorian instants;
 * only the date-entry and date-display calendar follows the app language.
 */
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
        return buildString(value.length) {
            value.forEach { ch -> append(if (ch in '0'..'9') fa[ch - '0'] else ch) }
        }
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
        val gold = Color.rgb(181, 132, 54)
        val mint = Color.rgb(30, 112, 101)
        val bg = Color.rgb(20, 23, 27)
        val surface = Color.rgb(250, 245, 234)
        val ink = Color.rgb(35, 31, 25)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (english) View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
            setPadding(dp(context, 18), dp(context, 16), dp(context, 18), dp(context, 12))
            background = GradientDrawable().apply {
                setColor(bg); cornerRadius = dp(context, 22).toFloat()
                setStroke(dp(context, 1), Color.rgb(91, 76, 52))
            }
        }
        val title = TextView(context).apply {
            text = if (english) "SELECT DATE" else "انتخاب تاریخ"
            textSize = 20f; setTextColor(Color.rgb(244, 211, 151)); typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(context, 4))
        }
        root.addView(title, LinearLayout.LayoutParams(-1, -2))
        val subtitle = TextView(context).apply {
            text = if (english) "Gregorian calendar" else "تقویم رسمی هجری شمسی"
            textSize = 13f; setTextColor(Color.rgb(190, 211, 204)); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(context, 12))
        }
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2))

        val row = LinearLayout(context).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        fun picker(): NumberPicker = object : NumberPicker(context) {
            private val luxuryTextSizePx = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP, 23f, context.resources.displayMetrics
            )
            private val luxuryTypeface = Typeface.create("sans-serif", Typeface.BOLD)

            // NumberPicker recreates/reconfigures its internal EditText when values or
            // displayedValues change. Reapply styling at the final drawing/layout stage.
            private fun applyLuxuryTypography() {
                val picker = this
                try {
                    NumberPicker::class.java.getDeclaredField("mTextSize").apply {
                        isAccessible = true
                        setFloat(picker, luxuryTextSizePx)
                    }
                } catch (_: Exception) { }
                try {
                    NumberPicker::class.java.getDeclaredField("mSelectorWheelPaint").apply {
                        isAccessible = true
                        (get(picker) as? android.graphics.Paint)?.apply {
                            color = ink
                            textSize = luxuryTextSizePx
                            typeface = luxuryTypeface
                            isAntiAlias = true
                        }
                    }
                } catch (_: Exception) { }
                try {
                    NumberPicker::class.java.getDeclaredField("mInputText").apply {
                        isAccessible = true
                        (get(picker) as? TextView)?.apply {
                            setTextColor(ink)
                            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 23f)
                            typeface = luxuryTypeface
                            background = null
                        }
                    }
                } catch (_: Exception) { }
            }

            override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
                super.onLayout(changed, left, top, right, bottom)
                applyLuxuryTypography()
                post { applyLuxuryTypography(); invalidate() }
            }

            override fun dispatchDraw(canvas: android.graphics.Canvas) {
                // Apply immediately before the internal input TextView is drawn.
                applyLuxuryTypography()
                super.dispatchDraw(canvas)
            }

            override fun onDraw(canvas: android.graphics.Canvas) {
                applyLuxuryTypography()
                super.onDraw(canvas)
                applyLuxuryTypography()
            }

            init {
                setBackground(GradientDrawable().apply {
                    setColor(surface)
                    cornerRadius = dp(context, 15).toFloat()
                    setStroke(dp(context, 1), Color.rgb(218, 194, 151))
                })
                descendantFocusability = NumberPicker.FOCUS_BLOCK_DESCENDANTS
                wrapSelectorWheel = true
                setOnLongPressUpdateInterval(120)
            }
        }
        fun enforcePickerTypography(p: NumberPicker) {
            // Android may recreate/reset the internal input text after every value change.
            // Re-apply the same bold, high-contrast style to every text child and the wheel paint.
            p.post {
                fun styleChildren(view: View) {
                    if (view is TextView) {
                        view.setTextColor(ink)
                        view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 23f)
                        view.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        if (view is android.widget.EditText) {
                            view.setSelectAllOnFocus(false)
                            view.background = null
                        }
                    }
                    if (view is android.view.ViewGroup) {
                        for (i in 0 until view.childCount) styleChildren(view.getChildAt(i))
                    }
                }
                styleChildren(p)
                try {
                    val paintField = NumberPicker::class.java.getDeclaredField("mSelectorWheelPaint")
                    paintField.isAccessible = true
                    (paintField.get(p) as? android.graphics.Paint)?.apply {
                        color = ink
                        textSize = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 23f, context.resources.displayMetrics)
                        typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        isAntiAlias = true
                    }
                } catch (_: Exception) { }
                p.invalidate()
            }
        }
        val dayPicker = picker()
        val monthPicker = picker()
        val yearPicker = picker()
        val currentYear = selected.get(Calendar.YEAR)
        yearPicker.minValue = (currentYear - 100).coerceAtLeast(1)
        yearPicker.maxValue = currentYear + 100
        yearPicker.value = currentYear
        yearPicker.displayedValues = (yearPicker.minValue..yearPicker.maxValue).map { digits(it.toString(), english) }.toTypedArray()
        monthPicker.minValue = 0
        monthPicker.maxValue = 11
        monthPicker.displayedValues = if (english) enMonths else faMonths
        monthPicker.value = selected.get(Calendar.MONTH)
        fun refreshDays() {
            val year = yearPicker.value
            val month = monthPicker.value
            val temp = calendar(english).apply {
                clear()
                set(Calendar.YEAR, year); set(Calendar.MONTH, month); set(Calendar.DAY_OF_MONTH, 1)
            }
            val maxDay = temp.getActualMaximum(Calendar.DAY_OF_MONTH)
            val old = dayPicker.value.coerceAtMost(maxDay).coerceAtLeast(1)
            dayPicker.displayedValues = null
            dayPicker.minValue = 1
            dayPicker.maxValue = maxDay
            dayPicker.displayedValues = (1..maxDay).map { digits(it.toString(), english) }.toTypedArray()
            dayPicker.value = old
            enforcePickerTypography(dayPicker)
        }
        refreshDays()
        dayPicker.value = selected.get(Calendar.DAY_OF_MONTH)
        val ordered = if (english) listOf(dayPicker, monthPicker, yearPicker) else listOf(yearPicker, monthPicker, dayPicker)
        ordered.forEachIndexed { index, p ->
            row.addView(p, LinearLayout.LayoutParams(0, dp(context, 150), 1f).apply {
                if (index != ordered.lastIndex) marginEnd = dp(context, 6)
            })
        }
        listOf(dayPicker, monthPicker, yearPicker).forEach { p ->
            p.setOnValueChangedListener { _, _, _ ->
                if (p === yearPicker || p === monthPicker) refreshDays()
                enforcePickerTypography(p)
            }
            // NumberPicker updates its internal EditText after the value callback and
            // can restore the platform text size when the wheel settles. Reapply only
            // after scrolling reaches IDLE, then once more after its input refresh.
            p.setOnScrollListener { picker, state ->
                if (state == NumberPicker.OnScrollListener.SCROLL_STATE_IDLE) {
                    picker.post {
                        enforcePickerTypography(picker)
                        picker.postDelayed({ enforcePickerTypography(picker) }, 100)
                        picker.postDelayed({ enforcePickerTypography(picker) }, 250)
                    }
                }
            }
            enforcePickerTypography(p)
        }
        root.addView(row, LinearLayout.LayoutParams(-1, -2))
        val preview = TextView(context).apply {
            text = formatDate(context, initialMillis)
            textSize = 16f; setTextColor(Color.rgb(255, 242, 216)); typeface = Typeface.create("sans-serif", Typeface.BOLD); gravity = Gravity.CENTER
            setPadding(0, dp(context, 12), 0, dp(context, 4))
        }
        root.addView(preview, LinearLayout.LayoutParams(-1, -2))
        val dialog = AlertDialog.Builder(context).setView(root)
            .setNegativeButton(if (english) "Cancel" else "انصراف", null)
            .setPositiveButton(if (english) "Select" else "انتخاب", null).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(GradientDrawable().apply { setColor(bg); cornerRadius = dp(context, 22).toFloat() })
            dialog.window?.setLayout((context.resources.displayMetrics.widthPixels * 0.92f).toInt(), -2)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
                setTextColor(Color.rgb(244, 211, 151))
                textSize = 16f
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
                setTextColor(Color.rgb(151, 218, 202))
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
                val result = calendar(english).apply {
                    clear()
                    set(Calendar.YEAR, yearPicker.value)
                    set(Calendar.MONTH, monthPicker.value)
                    set(Calendar.DAY_OF_MONTH, dayPicker.value)
                    set(Calendar.HOUR_OF_DAY, selected.get(Calendar.HOUR_OF_DAY))
                    set(Calendar.MINUTE, selected.get(Calendar.MINUTE))
                    set(Calendar.SECOND, selected.get(Calendar.SECOND))
                    set(Calendar.MILLISECOND, selected.get(Calendar.MILLISECOND))
                }
                onSelected(result.timeInMillis)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    fun weekdayLabels(context: Context): List<String> = if (isEnglish(context)) enWeekdays.toList() else faWeekdays.toList()
    private fun dp(context: Context, value: Int): Int = (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
