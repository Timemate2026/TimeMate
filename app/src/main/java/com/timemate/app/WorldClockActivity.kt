package com.timemate.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class WorldClockActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var selectedZone: TimeZone
    private lateinit var selectedName: TextView
    private lateinit var selectedTime: TextView
    private lateinit var results: LinearLayout
    private val isLightTheme get() = TimeMateTheme.isLight(this)
    private val bg get() = TimeMateTheme.background(this)
    private val surface get() = TimeMateTheme.surface(this)
    private val ink get() = TimeMateTheme.ink(this)
    private val muted get() = TimeMateTheme.muted(this)
    private val gold get() = TimeMateTheme.gold(this)
    private val sage get() = TimeMateTheme.sage(this)

    private val zones by lazy {
        TimeZone.getAvailableIDs()
            .filter { it.contains("/") && !it.startsWith("Etc/") }
            .distinct()
            .sorted()
    }

    // Offline Persian aliases for commonly searched cities. Each alias resolves to an IANA time-zone ID.
    private val cityAliases by lazy {
        mapOf(
            "Europe/London" to listOf("لندن", "لاندن"),
            "Europe/Paris" to listOf("پاریس"),
            "Europe/Berlin" to listOf("برلین"),
            "Europe/Rome" to listOf("رم"),
            "Europe/Madrid" to listOf("مادرید"),
            "Europe/Lisbon" to listOf("لیسبون"),
            "Europe/Amsterdam" to listOf("آمستردام", "امستردام"),
            "Europe/Brussels" to listOf("بروکسل"),
            "Europe/Vienna" to listOf("وین"),
            "Europe/Zurich" to listOf("زوریخ"),
            "Europe/Stockholm" to listOf("استکهلم"),
            "Europe/Oslo" to listOf("اسلو"),
            "Europe/Copenhagen" to listOf("کپنهاگ"),
            "Europe/Helsinki" to listOf("هلسینکی"),
            "Europe/Athens" to listOf("آتن"),
            "Europe/Istanbul" to listOf("استانبول"),
            "Europe/Moscow" to listOf("مسکو"),
            "Europe/Kyiv" to listOf("کی‌یف", "کیف"),
            "Europe/Warsaw" to listOf("ورشو"),
            "Europe/Prague" to listOf("پراگ"),
            "Europe/Budapest" to listOf("بوداپست"),
            "Europe/Bucharest" to listOf("بخارست"),
            "Europe/Dublin" to listOf("دوبلین"),
            "Europe/Belgrade" to listOf("بلگراد"),
            "Europe/Sofia" to listOf("صوفیه"),
            "Europe/Minsk" to listOf("مینسک"),
            "Europe/Monaco" to listOf("موناکو"),
            "Asia/Tehran" to listOf("تهران"),
            "Asia/Dubai" to listOf("دبی"),
            "Asia/Riyadh" to listOf("ریاض"),
            "Asia/Baghdad" to listOf("بغداد"),
            "Asia/Kuwait" to listOf("کویت"),
            "Asia/Qatar" to listOf("دوحه", "قطر"),
            "Asia/Muscat" to listOf("مسقط", "عمان"),
            "Asia/Jerusalem" to listOf("اورشلیم", "بیت المقدس"),
            "Asia/Beirut" to listOf("بیروت"),
            "Asia/Damascus" to listOf("دمشق"),
            "Asia/Amman" to listOf("امان", "عمان اردن"),
            "Asia/Kabul" to listOf("کابل"),
            "Asia/Karachi" to listOf("کراچی"),
            "Asia/Lahore" to listOf("لاهور"),
            "Asia/Kolkata" to listOf("کلکته", "دهلی", "دهلی نو", "بمبئی", "مومبای"),
            "Asia/Dhaka" to listOf("داکا"),
            "Asia/Bangkok" to listOf("بانکوک"),
            "Asia/Singapore" to listOf("سنگاپور"),
            "Asia/Kuala_Lumpur" to listOf("کوالالامپور"),
            "Asia/Jakarta" to listOf("جاکارتا"),
            "Asia/Manila" to listOf("مانیل"),
            "Asia/Shanghai" to listOf("شانگهای", "پکن"),
            "Asia/Hong_Kong" to listOf("هنگ کنگ"),
            "Asia/Taipei" to listOf("تایپه"),
            "Asia/Tokyo" to listOf("توکیو"),
            "Asia/Seoul" to listOf("سئول"),
            "Asia/Pyongyang" to listOf("پیونگ یانگ"),
            "Asia/Hanoi" to listOf("هانوی"),
            "Asia/Ho_Chi_Minh" to listOf("هوشی مین"),
            "Asia/Tashkent" to listOf("تاشکند"),
            "Asia/Almaty" to listOf("آلماتی"),
            "Asia/Yerevan" to listOf("ایروان"),
            "Asia/Baku" to listOf("باکو"),
            "Asia/Tbilisi" to listOf("تفلیس"),
            "Asia/Nicosia" to listOf("نیکوزیا"),
            "Africa/Cairo" to listOf("قاهره"),
            "Africa/Casablanca" to listOf("کازابلانکا"),
            "Africa/Tunis" to listOf("تونس"),
            "Africa/Algiers" to listOf("الجزیره"),
            "Africa/Tripoli" to listOf("طرابلس"),
            "Africa/Johannesburg" to listOf("ژوهانسبورگ"),
            "Africa/Nairobi" to listOf("نایروبی"),
            "Africa/Lagos" to listOf("لاگوس"),
            "Africa/Accra" to listOf("آکرا"),
            "Africa/Addis_Ababa" to listOf("آدیس آبابا"),
            "America/New_York" to listOf("نیویورک", "نیویورک سیتی"),
            "America/Los_Angeles" to listOf("لس آنجلس", "لس‌آنجلس"),
            "America/Chicago" to listOf("شیکاگو"),
            "America/Denver" to listOf("دنور"),
            "America/Phoenix" to listOf("فینیکس"),
            "America/Anchorage" to listOf("انکوریج"),
            "Pacific/Honolulu" to listOf("هونولولو"),
            "America/Toronto" to listOf("تورنتو"),
            "America/Vancouver" to listOf("ونکوور"),
            "America/Montreal" to listOf("مونترال"),
            "America/Mexico_City" to listOf("مکزیکوسیتی"),
            "America/Havana" to listOf("هاوانا"),
            "America/Panama" to listOf("پاناما"),
            "America/Bogota" to listOf("بوگوتا"),
            "America/Lima" to listOf("لیما"),
            "America/Santiago" to listOf("سانتیاگو"),
            "America/Buenos_Aires" to listOf("بوئنوس آیرس", "بوینس آیرس"),
            "America/Sao_Paulo" to listOf("سائوپائولو"),
            "America/Caracas" to listOf("کاراکاس"),
            "America/Montevideo" to listOf("مونته ویدئو"),
            "Australia/Sydney" to listOf("سیدنی"),
            "Australia/Melbourne" to listOf("ملبورن"),
            "Australia/Brisbane" to listOf("بریزبن"),
            "Australia/Perth" to listOf("پرت"),
            "Australia/Adelaide" to listOf("آدلاید"),
            "Pacific/Auckland" to listOf("اوکلند"),
            "Pacific/Fiji" to listOf("فیجی")
        )
    }

    private fun normalize(value: String): String {
        return value.trim().lowercase(Locale.ROOT)
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace("‌", " ")
            .replace(Regex("[\\u064B-\\u065F\\u0670]"), "")
            .replace(Regex("\\s+"), " ")
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density + .5f).toInt()

    private fun time(z: TimeZone) =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).apply { timeZone = z }.format(Date())

    private fun shape(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(if (isLightTheme) surface else fill)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), if (isLightTheme) TimeMateTheme.border(this@WorldClockActivity) else stroke)
    }

    private fun label(s: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }

    private fun countryCode(id: String): String {
        return try {
            android.icu.util.TimeZone.getRegion(id).uppercase(Locale.ROOT)
        } catch (_: Exception) {
            ""
        }
    }

    private fun flagFor(id: String): String {
        val code = countryCode(id)
        if (code.length != 2 || code == "001") return "🌐"
        val first = Character.codePointAt(code, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(code, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    private fun cityFor(id: String): String {
        val alias = cityAliases[id]?.firstOrNull()
        if (alias != null) return alias
        return try {
            val localized = android.icu.text.TimeZoneNames
                .getInstance(Locale("fa"))
                .getExemplarLocationName(id)
            if (!localized.isNullOrBlank()) localized
            else id.substringAfterLast("/").replace("_", " ")
        } catch (_: Exception) {
            id.substringAfterLast("/").replace("_", " ")
        }
    }

    private fun countryFor(id: String, locale: Locale = Locale("fa")): String {
        val code = countryCode(id)
        if (code.length != 2) return ""
        return try {
            Locale("", code).getDisplayCountry(locale)
        } catch (_: Exception) {
            ""
        }
    }

    private fun name(id: String): String {
        val city = cityFor(id)
        val country = countryFor(id)
        val flag = flagFor(id)
        return if (country.isBlank()) "$flag  $city" else "$flag  $city • $country"
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (::selectedTime.isInitialized) selectedTime.text = time(selectedZone)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedZone = TimeZone.getDefault()
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = if (isLightTheme)
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(34), dp(18), dp(24))
            background = android.graphics.drawable.ColorDrawable(bg)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(root)
        }

        val pageHeader = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(15), dp(18), dp(15))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(76, 57, 29), Color.rgb(34, 36, 39))).apply {
                cornerRadius = dp(21).toFloat()
                setStroke(dp(1), Color.rgb(139, 111, 67))
            }
            elevation = dp(5).toFloat()
        }
        pageHeader.addView(label("ساعت جهانی", 25f, Color.WHITE, true).apply { gravity = Gravity.RIGHT })
        pageHeader.addView(label("زمان شهرهای دنیا، در یک نگاه", 12f, Color.rgb(236, 218, 183)).apply { gravity = Gravity.RIGHT })
        root.addView(pageHeader, LinearLayout.LayoutParams(-1, dp(94)))

        val chosen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = shape(surface, TimeMateTheme.border(this@WorldClockActivity)).also { if (isLightTheme) elevation = dp(7).toFloat() }
        }
        chosen.addView(label("مکان و ساعت انتخاب‌شده", 13f, gold, true).apply {
            gravity = Gravity.RIGHT
        })
        selectedName = label(name(selectedZone.id), 16f, ink, true).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(8), 0, dp(4))
        }
        selectedTime = label("--:--:--", 38f, sage, true)
        chosen.addView(selectedName)
        chosen.addView(selectedTime)
        root.addView(chosen, LinearLayout.LayoutParams(-1, dp(138)).apply { topMargin = dp(14) })

        root.addView(label("جست‌وجوی کشور یا شهر", 15f, ink, true).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(20), 0, dp(8))
        })

        val search = EditText(this).apply {
            hint = "مثلاً لندن، Tokyo، Germany، نیویورک"
            textSize = 15f
            setTextColor(ink)
            setHintTextColor(muted)
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(TimeMateTheme.field(this@WorldClockActivity), TimeMateTheme.border(this@WorldClockActivity))
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(label("برای نمایش ساعت، روی مکان موردنظر بزن", 11f, muted).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(8), 0, dp(6))
        })

        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val resultScroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(results)
        }
        root.addView(resultScroll, LinearLayout.LayoutParams(-1, dp(300)))

        fun populate(queryText: String) {
            results.removeAllViews()
            val q = normalize(queryText)
            val found = zones.asSequence().filter { id ->
                if (q.isBlank()) true
                else {
                    val englishId = normalize(id.replace("_", " "))
                    val city = normalize(cityFor(id))
                    val countryFa = normalize(countryFor(id, Locale("fa")))
                    val countryEn = normalize(countryFor(id, Locale.ENGLISH))
                    val aliases = cityAliases[id].orEmpty().map(::normalize)
                    englishId.contains(q) || city.contains(q) ||
                        countryFa.contains(q) || countryEn.contains(q) ||
                        aliases.any { it.contains(q) || q.contains(it) }
                }
            }.take(100).toList()

            found.forEach { id ->
                val zone = TimeZone.getTimeZone(id)
                val item = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(10), dp(7), dp(10), dp(7))
                    background = shape(surface, TimeMateTheme.border(this@WorldClockActivity))
                    if (isLightTheme) elevation = dp(4).toFloat()
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        selectedZone = zone
                        selectedName.text = name(id)
                        selectedTime.text = time(zone)
                    }
                }
                item.addView(label(flagFor(id), 22f, ink), LinearLayout.LayoutParams(dp(38), dp(42)))
                item.addView(label(name(id), 13f, ink, true).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_END
                }, LinearLayout.LayoutParams(0, dp(42), 1f))
                item.addView(label(time(zone), 14f, sage, true),
                    LinearLayout.LayoutParams(dp(88), dp(42)))
                results.addView(item, LinearLayout.LayoutParams(-1, dp(56)).apply {
                    bottomMargin = dp(7)
                })
            }
            if (found.isEmpty()) {
                results.addView(label("موردی پیدا نشد", 13f, Color.rgb(190, 105, 95)))
            }
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                populate(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        populate("")
        setContentView(scroll)
        handler.post(ticker)
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }
}