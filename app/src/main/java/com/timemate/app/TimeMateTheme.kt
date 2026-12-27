package com.timemate.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.LinearGradient
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.Gravity
import android.graphics.Typeface
import android.widget.LinearLayout
import android.widget.TextView

/** Shared, preference-backed palette for TimeMate's dark and ivory light themes. */
internal object TimeMateTheme {
    private const val PREFS = "timemate_settings"
    private const val KEY_LIGHT = "light_theme"

    fun isLight(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LIGHT, true)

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

    /**
     * Canonical page header shared by feature screens.
     * Layout, spacing and typography stay identical; only palette tokens change by theme.
     */
    /** Shared status-bar policy for every feature page. */
    fun prepareFeatureWindow(activity: Activity) {
        val light = isLight(activity)
        val bg = background(activity)
        activity.window.statusBarColor = bg
        activity.window.navigationBarColor = bg
        activity.window.decorView.systemUiVisibility = if (light)
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        activity.window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
    }

    /** Canonical content root: identical top inset and side gutters on every feature page. */
    fun pageRoot(context: Context, horizontalPadding: Int = 20, bottomPadding: Int = 24): LinearLayout {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(horizontalPadding), dp(56), dp(horizontalPadding), dp(bottomPadding))
            setBackgroundColor(background(context))
        }
    }

    /** Shared framed shell for the alarm and medication music pickers. */
    fun musicPickerDialog(context: Context, content: View): AlertDialog {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        val dialog = AlertDialog.Builder(context)
            .setView(content)
            .setNegativeButton("بستن", null)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.decorView?.setPadding(dp(12), dp(12), dp(12), dp(12))
        return dialog
    }

    /** Flat canonical header; dimensions and hierarchy stay fixed across themes. */
    fun pageHeader(context: Context, title: String, subtitle: String): LinearLayout {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + 0.5f).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(surface(context))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), border(context))
            }
            elevation = if (isLight(context)) dp(2).toFloat() else 0f
            addView(TextView(context).apply {
                text = title
                textSize = 23f
                setTextColor(ink(context))
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                includeFontPadding = true
            }, LinearLayout.LayoutParams(-1, -2))
            addView(TextView(context).apply {
                text = subtitle
                textSize = 12f
                setTextColor(muted(context))
                gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
                setPadding(0, dp(3), 0, 0)
                includeFontPadding = true
            }, LinearLayout.LayoutParams(-1, -2))
        }
    }

    private fun color(context: Context, light: String, dark: String): Int =
        Color.parseColor(if (isLight(context)) light else dark)

    /** Soft directional, two-sided neumorphic surface for the ivory theme. */
    fun raised(view: View, context: Context, radiusDp: Int = 18, elevationDp: Float = 5f) {
        applyRaised(view, context, radiusDp, surface(context))
    }

    fun applyRaised(view: View, context: Context, radiusDp: Int = 18, baseColor: Int = surface(context)) {
        if (!isLight(context)) {
            view.setLayerType(View.LAYER_TYPE_NONE, null)
            view.elevation = 0f
            view.translationZ = 0f
            view.background = GradientDrawable().apply {
                setColor(baseColor)
                cornerRadius = radiusDp * context.resources.displayMetrics.density
                setStroke((1f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1), border(context))
            }
            return
        }
        view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        view.elevation = 0f
        view.translationZ = 0f
        view.background = NeumorphicSurfaceDrawable(
            baseColor, radiusDp * context.resources.displayMetrics.density,
            context.resources.displayMetrics.density
        )
    }


    /** Gentle inset bevel for controls nested inside raised cards. */
    fun applyInset(view: View, context: Context, radiusDp: Int = 12, baseColor: Int = field(context)) {
        if (!isLight(context)) return
        view.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        view.elevation = 0f
        view.background = InsetNeumorphicDrawable(
            baseColor, radiusDp * context.resources.displayMetrics.density,
            context.resources.displayMetrics.density
        )
    }

    private class InsetNeumorphicDrawable(
        private val baseColor: Int,
        private val radius: Float,
        private val density: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun draw(canvas: Canvas) {
            val inset = 2f * density
            rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
            if (rect.width() <= 0f || rect.height() <= 0f) return
            paint.style = Paint.Style.FILL
            paint.shader = null
            paint.color = baseColor
            canvas.drawRoundRect(rect, radius, radius, paint)

            // Darker inner bevel toward the upper-left, with a soft reflected highlight opposite it.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f * density
            paint.shader = LinearGradient(
                rect.left, rect.top, rect.right, rect.bottom,
                intArrayOf(Color.argb(78, 111, 101, 83), Color.argb(18, 111, 101, 83), Color.argb(105, 255, 255, 255)),
                floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.shader = null
            paint.strokeWidth = density
            paint.color = Color.argb(115, 224, 219, 207)
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private class NeumorphicSurfaceDrawable(
        private val baseColor: Int,
        private val radius: Float,
        private val density: Float
    ) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        override fun draw(canvas: Canvas) {
            val inset = 3f * density
            rect.set(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset)
            if (rect.width() <= 0f || rect.height() <= 0f) return
            val blur = 7f * density
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.setShadowLayer(blur, -3f * density, -3f * density, Color.argb(220, 255, 255, 255))
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.clearShadowLayer()
            paint.color = baseColor
            paint.setShadowLayer(blur, 4f * density, 5f * density, Color.argb(105, 117, 108, 91))
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.clearShadowLayer()
            paint.color = baseColor
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = density
            paint.color = borderColor()
            canvas.drawRoundRect(rect, radius, radius, paint)
            paint.style = Paint.Style.FILL
        }
        private fun borderColor() = Color.rgb(232, 228, 218)
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }
}
