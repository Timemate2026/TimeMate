package com.timemate.app
import android.content.Context
import android.graphics.Color
internal object TimeMateTheme {
 private const val PREFS="timemate_settings"; private const val KEY_LIGHT="light_theme"
 fun isLight(c:Context)=c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(KEY_LIGHT,false)
 fun toggle(c:Context){c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putBoolean(KEY_LIGHT,!isLight(c)).apply()}
 fun background(c:Context)=if(isLight(c)) Color.rgb(249,247,241) else Color.rgb(12,13,16)
 fun surface(c:Context)=if(isLight(c)) Color.rgb(255,254,250) else Color.rgb(25,26,30)
 fun muted(c:Context)=if(isLight(c)) Color.rgb(91,91,88) else Color.rgb(157,158,164)
 fun accent(c:Context)=if(isLight(c)) Color.rgb(224,112,36) else Color.rgb(218,181,108)
 fun stroke(c:Context)=if(isLight(c)) Color.rgb(205,201,191) else Color.rgb(48,47,45)
 fun fg(c:Context,v:Int):Int { if(!isLight(c)) return v
  if(v==Color.WHITE||v==Color.rgb(255,250,235)||v==Color.rgb(205,198,185)) return Color.rgb(30,30,28)
  if(v==Color.BLACK) return Color.rgb(25,25,23)
  if(v==Color.rgb(157,158,164)||v==Color.rgb(175,187,190)||v==Color.rgb(160,180,200)||v==Color.rgb(150,170,190)||v==Color.rgb(190,199,211)) return muted(c)
  if(v==Color.rgb(218,181,108)||v==Color.rgb(231,194,126)||v==Color.rgb(244,194,92)||v==Color.rgb(224,190,122)) return accent(c)
  return v
 }
 fun fill(c:Context,v:Int):Int { if(!isLight(c)) return v
  if(v==Color.rgb(12,13,16)||v==Color.rgb(13,18,30)||v==Color.rgb(8,24,28)||v==Color.rgb(10,15,22)) return background(c)
  if(v==Color.rgb(25,26,30)||v==Color.rgb(29,34,42)||v==Color.rgb(43,51,62)||v==Color.rgb(34,35,40)||v==Color.rgb(43,43,47)||v==Color.rgb(38,39,43)||v==Color.rgb(31,40,57)||v==Color.rgb(29,40,58)||v==Color.rgb(29,28,27)) return surface(c)
  if(v==Color.rgb(48,41,29)||v==Color.rgb(65,52,31)||v==Color.rgb(39,34,27)) return Color.rgb(255,242,222)
  if(v==Color.rgb(218,181,108)||v==Color.rgb(231,194,126)||v==Color.rgb(244,194,92)) return accent(c)
  if(Color.red(v)<70&&Color.green(v)<70&&Color.blue(v)<75) return surface(c)
  return v
 }
}
