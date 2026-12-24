package com.santaflight.game

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.MotionEvent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.RectF
import android.os.SystemClock
import kotlin.math.*

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
        setContentView(GameView())
    }
}

private class GameView : View(thisContext()) {
    companion object { private fun thisContext(): android.content.Context = throw IllegalStateException() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var last = SystemClock.uptimeMillis()
    private var santaY = 0.48f
    private var targetY = santaY
    private var score = 0
    private var lives = 3
    private var time = 0f
    private var giftCooldown = 0f
    private var wireX = 1.3f
    private var wireY = 0.57f
    private var snowX = 1.6f
    private var snowY = 0.32f
    private var blink = 0f
    private var caught = false
    private var caughtTime = 0f
    private var gameOver = false

    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val w=width.toFloat(); val h=height.toFloat()
        val dt=((SystemClock.uptimeMillis()-last)/1000f).coerceAtMost(.05f); last=SystemClock.uptimeMillis()
        if (!gameOver && !caught) {
            time+=dt; santaY += (targetY-santaY)*min(1f,dt*3.4f)
            wireX-=dt*.24f; snowX-=dt*.38f; giftCooldown=max(0f,giftCooldown-dt)
            if(wireX<-.1f){wireX=1.2f;wireY=.42f+(time%3f)*.1f}
            if(snowX<-.1f){snowX=1.25f;snowY=.22f+(time%4f)*.12f}
            if(abs(wireX-.24f)<.035f && abs(wireY-santaY)<.09f){caught=true;caughtTime=0f}
            if(abs(snowX-.24f)<.035f && abs(snowY-santaY)<.08f){lives--;snowX=1.3f;if(lives<=0)gameOver=true}
        } else if(caught) { caughtTime+=dt; blink+=dt; if(caughtTime>2.2f){caught=false; lives--; wireX=1.3f;if(lives<=0)gameOver=true} }
        drawSky(c,w,h)
        drawCity(c,w,h)
        drawWire(c,w,h)
        drawSnowball(c,w,h)
        drawSanta(c,w,h)
        drawHud(c,w,h)
        postInvalidateOnAnimation()
    }
    private fun color(v:Int){p.color=v;p.style=Paint.Style.FILL}
    private fun drawSky(c:Canvas,w:Float,h:Float){
        p.shader=android.graphics.LinearGradient(0f,0f,0f,h,Color.rgb(5,13,44),Color.rgb(22,55,99),android.graphics.Shader.TileMode.CLAMP);c.drawRect(0f,0f,w,h,p);p.shader=null
        color(Color.WHITE); for(i in 0..65){val x=((i*173f+time*3)%w);val y=(i*67f% (h*.68f));c.drawCircle(x,y,if(i%5==0)2.2f else 1f,p)}
        color(Color.rgb(255,244,198));c.drawCircle(w*.78f,h*.19f,h*.105f,p)
        color(Color.rgb(255,255,225));c.drawCircle(w*.75f,h*.16f,h*.105f,p)
    }
    private fun drawCity(c:Canvas,w:Float,h:Float){
        val base=h*.79f
        for(i in 0..8){
            val x=i*w/8f-(time*22% (w/8f)); val bw=w*.15f
            color(if(i%2==0) Color.rgb(25,38,64) else Color.rgb(34,48,76))
            c.drawRect(x,base-h*(.08f+(i%3)*.035f),x+bw,h,p)
            color(Color.rgb(226,237,247));c.drawRect(x-4,base-h*(.08f+(i%3)*.035f)-5,x+bw+4,base-h*(.08f+(i%3)*.035f)+5,p)
            color(Color.rgb(255,211,119))
            for(j in 0..3)c.drawRect(x+12+j%2*22,base-35-(j/2)*32,x+22+j%2*22,base-20-(j/2)*32,p)
            color(Color.rgb(240,246,255)); c.drawRect(x+bw*.68f,base-h*.13f,x+bw*.71f,base-h*.08f,p)
        }
        color(Color.rgb(214,231,247));c.drawRect(0f,base,w,h,p)
    }
    private fun drawWire(c:Canvas,w:Float,h:Float){
        val x=wireX*w; val y=wireY*h
        color(Color.DKGRAY);p.strokeWidth=3f;c.drawLine(x-55,y,x+55,y-8,p)
        color(Color.rgb(190,205,220));c.drawRect(x-60,y-15,x-55,y+12,p);c.drawRect(x+55,y-22,x+60,y+8,p)
    }
    private fun drawSnowball(c:Canvas,w:Float,h:Float){color(Color.WHITE);c.drawCircle(snowX*w,snowY*h,10f,p);color(Color.rgb(185,215,244));c.drawCircle(snowX*w-3,snowY*h-3,3f,p)}
    private fun drawSanta(c:Canvas,w:Float,h:Float){
        val x=w*.24f;val y=santaY*h
        c.save();c.translate(x,y)
        color(Color.rgb(130,20,35));c.drawRoundRect(RectF(-52f,8f,52f,27f),8f,8f,p)
        color(Color.rgb(190,20,35));c.drawRoundRect(RectF(-20f,-5f,35f,13f),10f,10f,p)
        color(Color.rgb(245,245,245));c.drawCircle(15f,-18f,13f,p)
        color(Color.rgb(210,30,40));val hat=android.graphics.Path().apply{moveTo(3f,-26f);lineTo(28f,-27f);lineTo(18f,-48f);close()};c.drawPath(hat,p)
        color(Color.WHITE);c.drawCircle(18f,-48f,4f,p)
        color(Color.rgb(240,180,105));c.drawCircle(17f,-18f,3f,p)
        color(Color.rgb(235,25,40));c.drawRect(-45f,18f,-33f,34f,p);c.drawRect(35f,18f,47f,34f,p)
        color(Color.rgb(255,255,255));c.drawCircle(-45f,34f,5f,p);c.drawCircle(47f,34f,5f,p)
        if(caught){c.rotate(90f);color(Color.WHITE);p.textSize=22f;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("ОЙ!",-8f,-62f,p); if((blink%1f)<.22f){color(Color.BLACK);c.drawRect(8f,-22f,12f,-20f,p)}}
        c.restore()
    }
    private fun drawHud(c:Canvas,w:Float,h:Float){
        color(Color.WHITE);p.textSize=24f;p.typeface=Typeface.DEFAULT_BOLD;c.drawText("Очки: $score",24f,35f,p);c.drawText("Жизни: $lives",24f,65f,p)
        p.textSize=18f;p.typeface=Typeface.DEFAULT;c.drawText("Касайся выше или ниже, чтобы управлять полётом. Нажми на трубу для подарка!",w*.32f,h-22f,p)
        if(gameOver){p.textSize=48f;c.drawText("ПОЛЁТ ОКОНЧЕН",w*.32f,h*.48f,p);p.textSize=24f;c.drawText("Коснись экрана, чтобы начать заново",w*.35f,h*.57f,p)}
        if(caught){p.textSize=22f;c.drawText("Санта запутался в проводе!",w*.38f,90f,p)}
    }
    override fun onTouchEvent(e:MotionEvent):Boolean{
        if(e.action==MotionEvent.ACTION_DOWN || e.action==MotionEvent.ACTION_MOVE){
            if(gameOver){score=0;lives=3;gameOver=false;time=0f;wireX=1.3f;snowX=1.6f;return true}
            targetY=(e.y/height).coerceIn(.18f,.72f)
            if(e.x>width*.55f && giftCooldown<=0f){score+=10;giftCooldown=1.2f}
            return true
        }
        return true
    }
}
