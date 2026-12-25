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
    private val handler=Handler(Looper.getMainLooper())
    private lateinit var selectedZone:TimeZone
    private lateinit var selectedName:TextView
    private lateinit var selectedTime:TextView
    private lateinit var localTime:TextView
    private lateinit var results:LinearLayout
    private val zones by lazy { TimeZone.getAvailableIDs().filter { it.contains("/") && !it.startsWith("Etc/") }.distinct().sorted() }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
    private fun time(z:TimeZone)=SimpleDateFormat("HH:mm:ss",Locale.getDefault()).apply { timeZone=z }.format(Date())
    private fun shape(fill:Int,stroke:Int)=GradientDrawable().apply { setColor(fill);cornerRadius=dp(18).toFloat();setStroke(dp(1),stroke) }
    private fun label(s:String,size:Float,color:Int,bold:Boolean=false)=TextView(this).apply { text=s;textSize=size;setTextColor(color);gravity=Gravity.CENTER;if(bold)typeface=Typeface.DEFAULT_BOLD }
    private val ticker=object:Runnable { override fun run(){ if(::localTime.isInitialized)localTime.text=time(TimeZone.getDefault());if(::selectedTime.isInitialized)selectedTime.text=time(selectedZone);handler.postDelayed(this,1000) } }
    private fun name(id:String):String {
        val city=id.substringAfter("/",id).replace("_"," ")
        val region=try { android.icu.util.TimeZone.getRegion(id) } catch(_:Exception){ "" }
        val country=try { Locale("",region).getDisplayCountry(Locale("fa")).ifBlank { Locale("",region).displayCountry } } catch(_:Exception){ region }
        return "$city  •  $country"
    }
    override fun onCreate(savedInstanceState:Bundle?){ super.onCreate(savedInstanceState);selectedZone=TimeZone.getDefault()
        val root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL;layoutDirection=View.LAYOUT_DIRECTION_RTL;setPadding(dp(18),dp(18),dp(18),dp(24));background=android.graphics.drawable.ColorDrawable(Color.rgb(13,18,30)) }
        val scroll=ScrollView(this).apply { isFillViewport=true;isVerticalScrollBarEnabled=false;addView(root) }
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL }
        header.addView(label("‹  بازگشت",15f,Color.rgb(145,220,220),true).apply { isClickable=true;setOnClickListener{finish()} },LinearLayout.LayoutParams(0,dp(42),1f))
        header.addView(label("WORLD CLOCK",13f,Color.rgb(170,190,220),true));root.addView(header)
        root.addView(label("ساعت جهانی",28f,Color.WHITE,true).apply{gravity=Gravity.RIGHT;setPadding(0,dp(16),0,dp(4))})
        root.addView(label("زمان شهرهای دنیا، در یک نگاه",13f,Color.rgb(160,180,200)).apply{gravity=Gravity.RIGHT})
        val local=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(dp(16),dp(12),dp(16),dp(12));background=shape(Color.rgb(35,58,79),Color.rgb(86,139,170))}
        local.addView(label("ساعت محلی دستگاه",14f,Color.rgb(175,220,230),true));localTime=label("--:--:--",42f,Color.WHITE,true);local.addView(localTime)
        local.addView(label(TimeZone.getDefault().id.replace("_"," "),12f,Color.rgb(195,215,225)));root.addView(local,LinearLayout.LayoutParams(-1,dp(138)).apply{topMargin=dp(18)})
        val chosen=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(14),dp(16),dp(14));background=shape(Color.rgb(43,43,78),Color.rgb(137,123,195))}
        chosen.addView(label("مکان و ساعت انتخاب‌شده",13f,Color.rgb(203,190,245),true).apply{gravity=Gravity.RIGHT})
        selectedName=label(name(selectedZone.id),16f,Color.WHITE,true).apply{gravity=Gravity.RIGHT;setPadding(0,dp(8),0,dp(4))}
        selectedTime=label("--:--:--",38f,Color.rgb(150,235,220),true)
        chosen.addView(selectedName);chosen.addView(selectedTime);root.addView(chosen,LinearLayout.LayoutParams(-1,dp(138)).apply{topMargin=dp(14)})
        root.addView(label("جست‌وجوی کشور یا شهر",15f,Color.WHITE,true).apply{gravity=Gravity.RIGHT;setPadding(0,dp(20),0,dp(8))})
        val search=EditText(this).apply{hint="مثلاً Tokyo، Germany، New York";textSize=15f;setTextColor(Color.WHITE);setHintTextColor(Color.rgb(150,165,185));setSingleLine(true);setPadding(dp(14),dp(12),dp(14),dp(12));background=shape(Color.rgb(31,40,57),Color.rgb(78,108,145))}
        root.addView(search,LinearLayout.LayoutParams(-1,dp(54)))
        root.addView(label("برای نمایش ساعت، روی مکان موردنظر بزن",11f,Color.rgb(150,170,190)).apply{gravity=Gravity.RIGHT;setPadding(0,dp(8),0,dp(6))})
        results=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        val resultScroll=ScrollView(this).apply{isVerticalScrollBarEnabled=false;addView(results)}
        root.addView(resultScroll,LinearLayout.LayoutParams(-1,dp(300)))
        fun populate(q0:String){results.removeAllViews();val q=q0.trim().lowercase(Locale.ROOT)
            val found=zones.asSequence().filter{id->q.isBlank()||id.lowercase(Locale.ROOT).contains(q)||name(id).lowercase(Locale.ROOT).contains(q)||(try { Locale("",android.icu.util.TimeZone.getRegion(id)).displayCountry.lowercase(Locale.ROOT).contains(q) } catch(_:Exception){ false })}.take(80).toList()
            found.forEach{id->val z=TimeZone.getTimeZone(id);val item=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;layoutDirection=View.LAYOUT_DIRECTION_LTR;setPadding(dp(10),dp(7),dp(10),dp(7));background=shape(Color.rgb(29,40,58),Color.rgb(55,80,110));isClickable=true;setOnClickListener{selectedZone=z;selectedName.text=name(id);selectedTime.text=time(z)}}
                item.addView(label(name(id),13f,Color.WHITE,true).apply{gravity=Gravity.CENTER_VERTICAL;textAlignment=View.TEXT_ALIGNMENT_VIEW_START},LinearLayout.LayoutParams(0,dp(42),1f))
                item.addView(label(time(z),14f,Color.rgb(140,225,210),true),LinearLayout.LayoutParams(dp(88),dp(42)))
                results.addView(item,LinearLayout.LayoutParams(-1,dp(56)).apply{bottomMargin=dp(7)})}
            if(found.isEmpty())results.addView(label("موردی پیدا نشد",13f,Color.rgb(230,160,160)))
        }
        search.addTextChangedListener(object:TextWatcher{override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){};override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){populate(s?.toString()?: "")};override fun afterTextChanged(s:Editable?){} })
        populate("");setContentView(scroll);handler.post(ticker)
    }
    override fun onDestroy(){handler.removeCallbacks(ticker);super.onDestroy()}
}