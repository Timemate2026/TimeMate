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
    private lateinit var localTime: TextView
    private lateinit var localName: TextView
    private lateinit var results: LinearLayout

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
        setColor(fill)
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), stroke)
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
            if (::localTime.isInitialized) localTime.text = time(TimeZone.getDefault())
            if (::localName.isInitialized) localName.text = name(TimeZone.getDefault().id)
            if (::selectedTime.isInitialized) selectedTime.text = time(selectedZone)
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedZone = TimeZone.getDefault()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(24))
            background = android.graphics.drawable.ColorDrawable(Color.rgb(13, 18, 30))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(root)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label("‹  بازگشت", 15f, Color.rgb(145, 220, 220), true).apply {
            isClickable = true
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp(42), 1f))
        header.addView(label("WORLD CLOCK", 13f, Color.rgb(170, 190, 220), true))
        root.addView(header)

        root.addView(label("ساعت جهانی", 28f, Color.WHITE, true).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(16), 0, dp(4))
        })
        root.addView(label("زمان شهرهای دنیا، در یک نگاه", 13f, Color.rgb(160, 180, 200)).apply {
            gravity = Gravity.RIGHT
        })

        val local = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = shape(Color.rgb(35, 58, 79), Color.rgb(86, 139, 170))
        }
        local.addView(label("ساعت محلی دستگاه", 14f, Color.rgb(175, 220, 230), true))
        localTime = label("--:--:--", 42f, Color.WHITE, true)
        local.addView(localTime)
        localName = label(name(TimeZone.getDefault().id), 13f, Color.rgb(195, 215, 225))
        local.addView(localName)
        root.addView(local, LinearLayout.LayoutParams(-1, dp(152)).apply { topMargin = dp(18) })

        val chosen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = shape(Color.rgb(43, 43, 78), Color.rgb(137, 123, 195))
        }
        chosen.addView(label("مکان و ساعت انتخاب‌شده", 13f, Color.rgb(203, 190, 245), true).apply {
            gravity = Gravity.RIGHT
        })
        selectedName = label(name(selectedZone.id), 16f, Color.WHITE, true).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(8), 0, dp(4))
        }
        selectedTime = label("--:--:--", 38f, Color.rgb(150, 235, 220), true)
        chosen.addView(selectedName)
        chosen.addView(selectedTime)
        root.addView(chosen, LinearLayout.LayoutParams(-1, dp(138)).apply { topMargin = dp(14) })

        root.addView(label("جست‌وجوی کشور یا شهر", 15f, Color.WHITE, true).apply {
            gravity = Gravity.RIGHT
            setPadding(0, dp(20), 0, dp(8))
        })

        val search = EditText(this).apply {
            hint = "مثلاً لندن، Tokyo، Germany، نیویورک"
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(150, 165, 185))
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(Color.rgb(31, 40, 57), Color.rgb(78, 108, 145))
        }
        root.addView(search, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(label("برای نمایش ساعت، روی مکان موردنظر بزن", 11f, Color.rgb(150, 170, 190)).apply {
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
                    background = shape(Color.rgb(29, 40, 58), Color.rgb(55, 80, 110))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        selectedZone = zone
                        selectedName.text = name(id)
                        selectedTime.text = time(zone)
                    }
                }
                item.addView(label(flagFor(id), 22f, Color.WHITE), LinearLayout.LayoutParams(dp(38), dp(42)))
                item.addView(label(name(id), 13f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_END
                }, LinearLayout.LayoutParams(0, dp(42), 1f))
                item.addView(label(time(zone), 14f, Color.rgb(140, 225, 210), true),
                    LinearLayout.LayoutParams(dp(88), dp(42)))
                results.addView(item, LinearLayout.LayoutParams(-1, dp(56)).apply {
                    bottomMargin = dp(7)
                })
            }
            if (found.isEmpty()) {
                results.addView(label("موردی پیدا نشد", 13f, Color.rgb(230, 160, 160)))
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