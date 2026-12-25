package com.santaflight.game

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.MotionEvent
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
        setContentView(GameView(this))
    }
}

private class GameView(context: android.content.Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val santaSide = loadSprite("santa_side")
    private val santaFront = loadSprite("santa_front")
    private val sleighSide = loadSprite("sleigh_side")
    private val reindeerSide = loadSprite("reindeer_side")
    private val reindeerGallop = (0 until 12).mapNotNull { loadSprite("reindeer_gallop_$it") }
    private var wireImpact = 0f

    private fun loadSprite(name: String): Bitmap? {
        val id = resources.getIdentifier(name, "drawable", context.packageName)
        return if (id == 0) null else BitmapFactory.decodeResource(resources, id)
    }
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
            wireImpact = max(0f, wireImpact - dt * 2.8f)
            if(abs(wireX-.65f)<.035f && abs(wireY-santaY)<.14f){caught=true;caughtTime=0f;wireImpact=1f}
            if(abs(snowX-.65f)<.035f && abs(snowY-santaY)<.13f){lives--;snowX=1.3f;if(lives<=0)gameOver=true}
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
        // One moon only: a single warm disk with subtle craters.
        color(Color.rgb(255,239,190));c.drawCircle(w*.79f,h*.19f,h*.082f,p)
        color(Color.rgb(225,207,158));c.drawCircle(w*.765f,h*.165f,h*.012f,p)
        c.drawCircle(w*.815f,h*.215f,h*.009f,p)
        c.drawCircle(w*.805f,h*.145f,h*.006f,p)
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
        // The obstacle is a clothesline stretched between TWO separate rooftops.
        // The whole pair of houses scrolls together from right to left.
        val center=wireX*w
        val leftRoofX=center-w*.29f
        val rightRoofX=center+w*.29f
        val roofY=wireY*h+h*.105f
        val antennaTopY=wireY*h

        // Left house: wall, pitched roof and antenna fixed to the roof peak.
        color(Color.rgb(38,48,70))
        c.drawRect(leftRoofX-w*.14f,roofY,leftRoofX+w*.025f,h*.91f,p)
        val leftRoof=android.graphics.Path().apply{
            moveTo(leftRoofX-w*.16f,roofY+2f)
            lineTo(leftRoofX-w*.07f,roofY-h*.055f)
            lineTo(leftRoofX+w*.04f,roofY+2f)
            close()
        }
        color(Color.rgb(74,54,51));c.drawPath(leftRoof,p)
        color(Color.rgb(255,208,112))
        c.drawRect(leftRoofX-w*.105f,roofY+h*.035f,leftRoofX-w*.055f,roofY+h*.085f,p)
        // Right house.
        color(Color.rgb(31,43,65))
        c.drawRect(rightRoofX-w*.025f,roofY,rightRoofX+w*.14f,h*.91f,p)
        val rightRoof=android.graphics.Path().apply{
            moveTo(rightRoofX-w*.04f,roofY+2f)
            lineTo(rightRoofX+w*.07f,roofY-h*.055f)
            lineTo(rightRoofX+w*.16f,roofY+2f)
            close()
        }
        color(Color.rgb(82,59,52));c.drawPath(rightRoof,p)
        color(Color.rgb(255,208,112))
        c.drawRect(rightRoofX+w*.045f,roofY+h*.035f,rightRoofX+w*.095f,roofY+h*.085f,p)

        // Antennas are mounted on the roof peaks, not floating in the sky.
        p.color=Color.rgb(170,184,199);p.style=Paint.Style.STROKE
        p.strokeWidth=max(3f,w*.002f);p.strokeCap=Paint.Cap.ROUND
        c.drawLine(leftRoofX,roofY,leftRoofX,antennaTopY,p)
        c.drawLine(leftRoofX-w*.018f,antennaTopY+h*.012f,leftRoofX+w*.018f,antennaTopY+h*.012f,p)
        c.drawLine(rightRoofX,roofY,rightRoofX,antennaTopY,p)
        c.drawLine(rightRoofX-w*.018f,antennaTopY+h*.012f,rightRoofX+w*.018f,antennaTopY+h*.012f,p)

        // One continuous, sagging clothesline tied between the two antenna tips.
        val rope=android.graphics.Path()
        val phase=time+caughtTime
        for(i in 0..36){
            val t=i/36f
            val sag=sin(t*PI.toFloat())*h*.025f
            val wave=sin(phase*4.2f-t*8.5f)*sin(t*PI.toFloat())*(h*.004f+wireImpact*h*.018f)
            val px=leftRoofX+t*(rightRoofX-leftRoofX)
            val py=antennaTopY+sag+wave
            if(i==0) rope.moveTo(px,py) else rope.lineTo(px,py)
        }
        p.color=Color.rgb(61,49,43);p.style=Paint.Style.STROKE
        p.strokeWidth=max(3f,h*.004f);p.strokeCap=Paint.Cap.ROUND
        c.drawPath(rope,p)
        p.style=Paint.Style.FILL
        color(Color.rgb(219,226,235))
        c.drawCircle(leftRoofX,antennaTopY,4f,p)
        c.drawCircle(rightRoofX,antennaTopY,4f,p)
    }
    private fun drawSnowball(c:Canvas,w:Float,h:Float){color(Color.WHITE);c.drawCircle(snowX*w,snowY*h,10f,p);color(Color.rgb(185,215,244));c.drawCircle(snowX*w-3,snowY*h-3,3f,p)}
    private fun drawSanta(c:Canvas,w:Float,h:Float){
        if (sleighSide == null || reindeerSide == null || santaSide == null) {
            drawFallbackSanta(c,w,h)
            return
        }
        drawModelTeam(c,w,h)
    }

    private fun drawModelTeam(c:Canvas,w:Float,h:Float){
        val centerY=santaY*h
        val deerSprite=reindeerGallop.firstOrNull() ?: reindeerSide!!
        val deerHeight=h*.235f
        val deerWidth=deerHeight*deerSprite.width/deerSprite.height
        val sleighHeight=h*.245f
        val sleighWidth=sleighHeight*sleighSide!!.width/sleighSide!!.height
        val santaHeight=h*.205f
        val santaWidth=santaHeight*santaSide!!.width/santaSide!!.height
        val flightPhase=time+caughtTime

        // Flight direction is left: sleigh leads on the left, reindeer follow on the right.
        // The source reindeer side sprite faces right, so it is used without mirroring.
        for(pair in 0..3){
            for(side in 0..1){
                val x=w*(.60f+pair*.078f)
                val bob=sin(flightPhase*7.5f+pair*.8f+side*.55f)*h*.004f
                val y=centerY-deerHeight*.50f+(side*.042f)*h+bob
                val rect=RectF(x,y,x+deerWidth,y+deerHeight)
                val frameIndex=if(reindeerGallop.isNotEmpty())
                    Math.floorMod((flightPhase*12f+pair*2.1f+side*1.25f).toInt(),reindeerGallop.size)
                    else 0
                val sprite=reindeerGallop.getOrNull(frameIndex) ?: reindeerSide!!
                p.alpha=if(side==0) 205 else 255
                c.drawBitmap(sprite,null,rect,p)
            }
        }
        p.alpha=255

        val bodyBob=sin(flightPhase*4.5f)*h*.003f
        // Draw the sleigh first; its raised front and side hide Santa's lower body,
        // making the existing side-view character read as seated rather than standing.
        val sleighRect=RectF(w*.235f,centerY-sleighHeight*.16f+bodyBob,
            w*.235f+sleighWidth,centerY-sleighHeight*.16f+sleighHeight+bodyBob)
        c.save()
        c.scale(-1f,1f,sleighRect.centerX(),sleighRect.centerY())
        c.drawBitmap(sleighSide!!,null,sleighRect,p)
        c.restore()

        // Santa sits low in the seat, facing right toward the reindeer behind him.
        val santaRect=RectF(w*.355f,centerY-santaHeight*.63f+bodyBob,
            w*.355f+santaWidth,centerY-santaHeight*.63f+santaHeight+bodyBob)
        if(caught && santaFront!=null){
            val frontW=santaHeight*santaFront!!.width/santaFront!!.height
            val frontRect=RectF(w*.385f,centerY-santaHeight*.63f+bodyBob,
                w*.385f+frontW,centerY-santaHeight*.63f+santaHeight+bodyBob)
            c.save()
            c.rotate(sin(caughtTime*8f)*3f,frontRect.centerX(),frontRect.centerY())
            c.drawBitmap(santaFront!!,null,frontRect,p)
            c.restore()
        } else {
            c.drawBitmap(santaSide!!,null,santaRect,p)
        }

        // Two visible reins start at Santa's hands and run back to the lead deer.
        p.color=Color.rgb(224,187,119)
        p.style=Paint.Style.STROKE
        p.strokeWidth=max(2.5f,h*.003f)
        p.strokeCap=Paint.Cap.ROUND
        val reinA=android.graphics.Path().apply{
            moveTo(w*.465f,centerY-h*.045f+bodyBob)
            quadTo(w*.55f,centerY-h*.10f+bodyBob,w*.655f,centerY-h*.075f)
        }
        val reinB=android.graphics.Path().apply{
            moveTo(w*.465f,centerY-h*.020f+bodyBob)
            quadTo(w*.555f,centerY-h*.065f+bodyBob,w*.655f,centerY-h*.035f)
        }
        c.drawPath(reinA,p)
        c.drawPath(reinB,p)
        p.style=Paint.Style.FILL
        // Small gloved hands visibly grip the reins at their starting points.
        color(Color.rgb(248,242,224))
        c.drawCircle(w*.465f,centerY-h*.045f+bodyBob,max(3f,h*.008f),p)
        c.drawCircle(w*.465f,centerY-h*.020f+bodyBob,max(3f,h*.008f),p)

        if(caught){
            p.color=Color.WHITE;p.textSize=h*.038f;p.typeface=Typeface.DEFAULT_BOLD
            c.drawText("ОЙ!",w*.70f,centerY-h*.25f,p)
            p.textSize=h*.027f;p.typeface=Typeface.DEFAULT
            c.drawText("Санта запутался!",w*.57f,centerY-h*.34f,p)
        }
    }
    private fun drawFallbackSanta(c:Canvas,w:Float,h:Float){
        val x=w*.24f; val y=santaY*h
        c.save()
        c.translate(x,y)
        val unit=h/720f
        c.scale(unit,unit)

        // Sleigh: curved red body and visible metal runners, not a flat bed.
        val runner=android.graphics.Path().apply {
            moveTo(-112f,54f); cubicTo(-100f,78f,-52f,82f,12f,73f)
            cubicTo(58f,68f,82f,76f,96f,88f)
        }
        p.style=Paint.Style.STROKE; p.strokeWidth=6f; p.strokeCap=Paint.Cap.ROUND
        color(Color.rgb(224,195,132)); c.drawPath(runner,p); p.style=Paint.Style.FILL
        val sleigh=android.graphics.Path().apply {
            moveTo(-104f,12f); cubicTo(-72f,28f,34f,29f,80f,7f)
            lineTo(65f,48f); cubicTo(18f,65f,-70f,60f,-96f,43f); close()
        }
        color(Color.rgb(170,18,35)); c.drawPath(sleigh,p)
        color(Color.rgb(245,198,91)); p.style=Paint.Style.STROKE; p.strokeWidth=5f
        c.drawPath(sleigh,p); p.style=Paint.Style.FILL
        color(Color.rgb(255,224,145)); c.drawCircle(-65f,29f,4f,p); c.drawCircle(45f,28f,4f,p)

        // Santa's red coat and bent legs, clearly separate from the sleigh.
        color(Color.rgb(190,22,38)); c.drawRoundRect(RectF(-30f,-20f,42f,28f),18f,18f,p)
        color(Color.rgb(245,235,220)); c.drawRect(-29f,18f,39f,25f,p)
        color(Color.rgb(115,24,27)); c.drawRoundRect(RectF(-18f,20f,8f,48f),8f,8f,p)
        c.drawRoundRect(RectF(20f,18f,46f,43f),8f,8f,p)
        color(Color.rgb(35,28,30)); c.drawRoundRect(RectF(-23f,42f,12f,51f),5f,5f,p)
        c.drawRoundRect(RectF(35f,37f,61f,46f),5f,5f,p)

        // Neck and face in profile.
        color(Color.rgb(238,174,126)); c.drawRoundRect(RectF(16f,-48f,38f,-25f),8f,8f,p)
        color(Color.rgb(239,177,130)); c.drawOval(RectF(5f,-82f,53f,-35f),p)
        color(Color.rgb(55,35,28)); c.drawCircle(39f,-65f,3.2f,p)
        color(Color.rgb(225,139,99)); c.drawCircle(51f,-54f,4f,p)

        // Full white beard, distinct from the face and body.
        color(Color.rgb(250,248,239))
        val beard=android.graphics.Path().apply {
            moveTo(12f,-53f); cubicTo(2f,-42f,10f,-23f,28f,-20f)
            cubicTo(47f,-21f,54f,-39f,46f,-52f)
            lineTo(37f,-46f); lineTo(27f,-50f); close()
        }
        c.drawPath(beard,p)
        c.drawCircle(18f,-38f,8f,p); c.drawCircle(34f,-35f,9f,p)

        // Red pointed Santa hat with a white brim and pom-pom.
        color(Color.rgb(190,20,37))
        val hat=android.graphics.Path().apply {
            moveTo(7f,-75f); cubicTo(8f,-102f,39f,-112f,58f,-91f)
            lineTo(47f,-76f); close()
        }
        c.drawPath(hat,p)
        color(Color.WHITE); c.drawRoundRect(RectF(5f,-81f,54f,-72f),5f,5f,p)
        c.drawCircle(59f,-91f,7f,p)

        // Reins extending forward from the sleigh.
        color(Color.rgb(215,177,105)); p.style=Paint.Style.STROKE; p.strokeWidth=2.5f
        c.drawLine(70f,5f,112f,-8f,p); c.drawLine(69f,12f,112f,0f,p)
        p.style=Paint.Style.FILL

        if(caught){
            c.rotate(90f); color(Color.WHITE); p.textSize=24f
            p.typeface=Typeface.DEFAULT_BOLD; c.drawText("ОЙ!",-8f,-120f,p)
        }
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
            if(gameOver){score=0;lives=3;gameOver=false;time=0f;wireImpact=0f;wireX=1.3f;snowX=1.6f;return true}
            targetY=(e.y/height).coerceIn(.18f,.72f)
            if(e.x>width*.55f && giftCooldown<=0f){score+=10;giftCooldown=1.2f}
            return true
        }
        return true
    }
}
