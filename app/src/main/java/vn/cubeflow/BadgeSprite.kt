package vn.cubeflow

import android.graphics.*
import androidx.core.graphics.createBitmap
import android.opengl.GLES30.*
import android.opengl.GLUtils

/** Generated on the GL thread. No bitmap allocation or upload on ordinary animation frames. */
internal class BadgeSprite {
    private val bitmap=createBitmap(256,144)
    private val canvas=Canvas(bitmap)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign=Paint.Align.CENTER
        typeface=Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD)
        textSize=83f
    }
    private var texture=0
    private var cached: Move?=null
    private var back=false
    private var tint=0
    fun create() {
        val ids=IntArray(1)
        glGenTextures(1,ids,0)
        texture=ids[0]
        cached=null
        glBindTexture(GL_TEXTURE_2D,texture)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
    }
    fun bind(m: Move,rear: Boolean,color: Int) {
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D,texture)
        if(m==cached && back==rear && tint==color) return
        cached=m; back=rear; tint=color
        bitmap.eraseColor(Color.TRANSPARENT)
        paint.color=0xFA101825.toInt()
        paint.style=Paint.Style.FILL
        canvas.drawRoundRect(7f,7f,249f,137f,60f,60f,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=9f
        paint.color=color or Color.BLACK
        paint.pathEffect=if(rear) DashPathEffect(floatArrayOf(23f,12f),0f) else null
        canvas.drawRoundRect(7f,7f,249f,137f,60f,60f,paint)
        paint.pathEffect=null
        paint.style=Paint.Style.FILL
        paint.color=Color.WHITE
        paint.textSize=if(m.band==Band.ORBIT) 68f else 83f
        canvas.drawText(m.badgeText(),128f,72f-(paint.ascent()+paint.descent())/2,paint)
        GLUtils.texImage2D(GL_TEXTURE_2D,0,bitmap,0)
    }
}
