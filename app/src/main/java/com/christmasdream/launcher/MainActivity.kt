package com.christmasdream.launcher

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val categories = listOf("ТВ", "Фильмы", "Сериалы", "Игры", "Музыка", "Фото", "Приложения")
    private val symbols = listOf("▣", "▤", "▣", "♟", "♫", "▧", "▦")
    private lateinit var clock: TextView
    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockTick = object : Runnable { override fun run() { if (::clock.isInitialized) updateClock(); clockHandler.postDelayed(this, 30_000) } }
    private val white = Color.WHITE
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun panel(color: Int, stroke: Int = 0x88FFFFFF.toInt(), radius: Int = 22): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, 0xB51C3855.toInt())).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), stroke)
        }
    private fun text(value: String, size: Float, color: Int = white, bold: Boolean = false) = TextView(this).apply {
        this.text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        if (bold) setTypeface(null, Typeface.BOLD)
        isFocusable = true
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)
        buildScreen()
    }
    private fun buildScreen() {
        val root = FrameLayout(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF07172C.toInt(),0xFF173B5B.toInt(),0xFF9AB6C7.toInt(),0xFF102A45.toInt()))
        }
        // Winter scene: moon, stars, snowy hills, lit cabin, central tree and snowman are drawn without external assets.
        val scene = object : View(this) {
            val p = android.graphics.Paint(3)
            override fun onDraw(c: android.graphics.Canvas) {
                super.onDraw(c); val w=width.toFloat(); val h=height.toFloat()
                p.color=0xFFFFF4D6.toInt(); c.drawCircle(w*.83f,h*.20f,h*.095f,p)
                p.color=0xFF172B40.toInt()
                for(i in 0..7) c.drawCircle(w*(.04f+i*.13f),h*(.08f+(i%3)*.055f),dp(2).toFloat(),p)
                p.color=0xFF18334A.toInt(); c.drawOval(-w*.1f,h*.62f,w*.62f,h*1.05f,p)
                p.color=0xFF294B63.toInt(); c.drawOval(w*.38f,h*.66f,w*1.12f,h*1.08f,p)
                p.color=0xFF563D35.toInt(); c.drawRect(w*.06f,h*.47f,w*.27f,h*.75f,p)
                p.color=0xFF392A2B.toInt(); val roof=android.graphics.Path().apply{moveTo(w*.035f,h*.48f);lineTo(w*.165f,h*.34f);lineTo(w*.30f,h*.48f);close()};c.drawPath(roof,p)
                p.color=0xFFFFD78A.toInt(); c.drawRect(w*.09f,h*.54f,w*.135f,h*.62f,p);c.drawRect(w*.20f,h*.54f,w*.245f,h*.62f,p)
                p.color=0xFF173D37.toInt(); for(i in 0..3){val y=h*(.72f-i*.105f); val half=w*(.10f-i*.022f); val path=android.graphics.Path().apply{moveTo(w*.49f,y-h*.29f+i*h*.02f);lineTo(w*.49f-half,y);lineTo(w*.49f+half,y);close()};c.drawPath(path,p)}
                p.color=0xFFDCEAF0.toInt(); c.drawCircle(w*.88f,h*.68f,h*.055f,p);c.drawCircle(w*.88f,h*.78f,h*.075f,p)
                p.color=0xFF9A2E38.toInt(); c.drawRect(w*.825f,h*.69f,w*.935f,h*.715f,p)
                p.color=0xFF182B3E.toInt(); c.drawOval(w*.82f,h*.59f,w*.94f,h*.63f,p);c.drawRect(w*.845f,h*.53f,w*.915f,h*.60f,p)
                p.color=0xFFDDEBF4.toInt();c.drawRect(0f,h*.84f,w,h,p)
            }
        }
        root.addView(scene, FrameLayout.LayoutParams(-1,-1))
        val shade=View(this).apply{background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(0x55102038,0x00203040,0x66305070))}
        root.addView(shade,FrameLayout.LayoutParams(-1,-1))
        val content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(26),dp(18),dp(28),dp(18))}
        root.addView(content,FrameLayout.LayoutParams(-1,-1))
        val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
        clock=text("",20f,white,true).apply{gravity=Gravity.CENTER_VERTICAL}
        header.addView(clock,LinearLayout.LayoutParams(0,dp(48),1f))
        listOf("◉" to "Wi-Fi","⚙" to "Настройки","⏻" to "Питание").forEach { (glyph,label) ->
            val b=text(glyph,27f).apply{contentDescription=label;background=panel(0x995B7892.toInt());setPadding(dp(15),dp(5),dp(15),dp(5));setOnClickListener{if(label=="Настройки") startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)) else if(label=="Питание") Toast.makeText(this@MainActivity,"Используйте меню питания телевизора",Toast.LENGTH_SHORT).show() else Toast.makeText(this@MainActivity,"Управление Wi-Fi доступно в настройках TCL",Toast.LENGTH_SHORT).show()}}
            header.addView(b,LinearLayout.LayoutParams(dp(62),dp(48)).apply{leftMargin=dp(12)})
        }
        content.addView(header)
        val body=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL}
        content.addView(body,LinearLayout.LayoutParams(-1,0,1f))
        val dock=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=panel(0xAA172F49.toInt());setPadding(dp(7),dp(8),dp(7),dp(8))}
        val dockItems=listOf("⌂","▣","▤","♟","♫","▦","⚙")
        dockItems.forEachIndexed{idx,g->
            val v=text(g,25f).apply{background=if(idx==0)panel(0xCC3979A2.toInt(),0xFF8EE8FF.toInt()) else null;setOnClickListener{Toast.makeText(this@MainActivity,categories.getOrNull(idx)?: "Главная",Toast.LENGTH_SHORT).show()};setOnFocusChangeListener{view,focus->view.background=if(focus)panel(0xCC3979A2.toInt(),0xFF72DDFF.toInt()) else null}}
            dock.addView(v,LinearLayout.LayoutParams(dp(58),0,1f).apply{topMargin=dp(3);bottomMargin=dp(3)})
        }
        body.addView(dock,LinearLayout.LayoutParams(dp(72),dp(430)))
        val center=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL}
        body.addView(center,LinearLayout.LayoutParams(0,-1,1f).apply{leftMargin=dp(24)})
        val row=LinearLayout(this).apply{gravity=Gravity.CENTER;orientation=LinearLayout.HORIZONTAL}
        categories.forEachIndexed{idx,name->
            val tile=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=panel(0xB83C5F7A.toInt());isFocusable=true;isClickable=true;setPadding(dp(6),dp(12),dp(6),dp(8))}
            val icon=text(symbols[idx],42f)
            tile.addView(icon,LinearLayout.LayoutParams(-1,0,1f))
            tile.addView(text(name,14f,white,true),LinearLayout.LayoutParams(-1,dp(32)))
            tile.setOnFocusChangeListener{v,focus->v.background=if(focus)panel(0xDD287AA5.toInt(),0xFF6CE5FF.toInt(),20) else panel(0xB83C5F7A.toInt());v.animate().scaleX(if(focus)1.08f else 1f).scaleY(if(focus)1.08f else 1f).setDuration(130).start()}
            tile.setOnClickListener{Toast.makeText(this,"Раздел: $name",Toast.LENGTH_SHORT).show()}
            row.addView(tile,LinearLayout.LayoutParams(0,dp(172),1f).apply{leftMargin=dp(5);rightMargin=dp(5)})
        }
        center.addView(row,LinearLayout.LayoutParams(-1,dp(188)))
        val popular=text("Популярные приложения",20f,white,true).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(5),0,0,dp(8))}
        content.addView(popular,LinearLayout.LayoutParams(-1,dp(36)))
        val apps=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
        val appRow=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL}
        apps.addView(appRow)
        content.addView(apps,LinearLayout.LayoutParams(-1,dp(92)))
        loadApps(appRow)
        setContentView(root)
        updateClock()
        clockHandler.removeCallbacks(clockTick)
        clockHandler.post(clockTick)
        dock.getChildAt(0).requestFocus()
    }
    override fun onDestroy() { clockHandler.removeCallbacks(clockTick); super.onDestroy() }
    private fun updateClock(){clock.text=SimpleDateFormat("HH:mm  |  EEE, d MMM",Locale("ru")).format(Date()).replaceFirstChar{it.uppercase(Locale("ru"))}}
    private fun loadApps(row: LinearLayout) {
        val pm=packageManager
        val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val list=pm.queryIntentActivities(intent,PackageManager.MATCH_DEFAULT_ONLY).filter{it.activityInfo.packageName!=packageName}.distinctBy{it.activityInfo.packageName}.take(14)
        val entries=if(list.isEmpty()) pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),PackageManager.MATCH_DEFAULT_ONLY).filter{it.activityInfo.packageName!=packageName}.distinctBy{it.activityInfo.packageName}.take(14) else list
        entries.forEach{info->
            val card=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;background=panel(0xB52A4965.toInt());isFocusable=true;isClickable=true;setPadding(dp(8),dp(5),dp(8),dp(5))}
            val iv=ImageView(this).apply{setImageDrawable(info.loadIcon(pm));scaleType=ImageView.ScaleType.FIT_CENTER}
            card.addView(iv,LinearLayout.LayoutParams(dp(42),dp(42)))
            card.addView(text(info.loadLabel(pm).toString(),12f),LinearLayout.LayoutParams(-1,dp(25)))
            card.setOnFocusChangeListener{v,focus->v.background=if(focus)panel(0xDD287AA5.toInt(),0xFF6CE5FF.toInt()) else panel(0xB52A4965.toInt());v.scaleX=if(focus)1.06f else 1f;v.scaleY=if(focus)1.06f else 1f}
            card.setOnClickListener{val launch=pm.getLaunchIntentForPackage(info.activityInfo.packageName);if(launch!=null)startActivity(launch)}
            row.addView(card,LinearLayout.LayoutParams(dp(126),dp(82)).apply{rightMargin=dp(10)})
        }
        if(entries.isEmpty()) row.addView(text("Установленные приложения не найдены",14f))
    }
}
