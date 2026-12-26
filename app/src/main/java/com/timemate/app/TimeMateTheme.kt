package com.timemate.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View

/** Shared, preference-backed palette for TimeMate's dark and ivory light themes. */
internal object TimeMateTheme {
    private const val PREFS = "timemate_settings"
    private const val KEY_LIGHT = "light_theme"

    fun isLight(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LIGHT, false)

    fun setLight(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_LIGHT, enabled).apply()
    }

    fun background(context: Context) = color(context, "#F7F6F1", "#0C0D10")
    fun surface(context: Context) = color(context, "#FDFCF8", "#191A1E")
    fun ink(context: Context) = color(context, "#25241F", "#FFFFFF")
    fun muted(context: Context) = color(context, "#858179", "#9D9EA4")
    fun gold(context: Context) = color(context, "#B58A48", "#DAB56C")
    fun sage(context: Context) = color(context, "#82918A", "#77E1C9")
    fun border(context: Context) = color(context, "#E7E3DA", "#302F2D")
    fun field(context: Context) = color(context, "#F5F2EA", "#2B333E")

    private fun color(context: Context, light: String, dark: String): Int =
        Color.parseColor(if (isLight(context)) light else dark)

    fun raised(view: View, context: Context, radiusDp: Int = 18, elevationDp: Float = 5f) {
        val density = context.resources.displayMetrics.density
        view.background = GradientDrawable().apply {
            setColor(surface(context))
            cornerRadius = radiusDp * density
            setStroke((density).toInt().coerceAtLeast(1), border(context))
        }
        if (isLight(context)) {
            view.elevation = elevationDp * density
            view.translationZ = 0f
        } else {
            view.elevation = 0f
        }
    }
}
