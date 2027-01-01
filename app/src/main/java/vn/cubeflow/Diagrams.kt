package vn.cubeflow

import androidx.core.graphics.toColorInt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

@Composable private fun colors(p: Settings)=remember(p.palette) {
    p.palette.map { Color("#$it".toColorInt()) }
}
private fun DrawScope.sticker(x: Float,y: Float,w: Float,h: Float,color: Color) {
    val gap=min(w,h)*.055f
    val radius=CornerRadius(min(w,h)*.12f)
    drawRoundRect(Color(0xff262933),Offset(x,y),Size(w,h),radius)
    drawRoundRect(color,Offset(x+gap,y+gap),Size(w-gap*2,h-gap*2),radius)
}
@Composable fun UnfoldedNet(faces: String,p: Settings,modifier: Modifier=Modifier) {
    val palette=colors(p)
    Canvas(modifier.aspectRatio(4f/3)) {
        val cell=min(size.width/12.6f,size.height/9.4f)
        val left=(size.width-cell*12.6f)/2
        val top=(size.height-cell*9.4f)/2
        for((f,i) in intArrayOf(1,6,5,9,4,7).withIndex()) {
            for(j in 0..8) sticker(left+(i%4*3.2f+j%3)*cell,top+(i/4*3.2f+j/3)*cell,
                cell,cell,palette[FACES.indexOf(faces[9*f+j])])
        }
    }
}
private fun permutation(faces: String,cornersOnly: Boolean): List<Pair<Int,Int>> {
    val cube=CubeState(faces).centered()
    val targets=if(cornersOnly) listOf(0,2,6,8) else (0..8).filter { it!=4 }
    return targets.mapNotNull { dest ->
        val pos=tiles[cube.locate(positionName(dest))].position
        val from=(0..8).firstOrNull { tiles[it].position==pos }
        if(from==null || dest==from) null else from to dest
    }
}
@Composable fun TopDiagram(faces: String,p: Settings,arrows: Boolean,cornersOnly: Boolean,modifier: Modifier) {
    val palette=colors(p)
    val paths=remember(faces,arrows,cornersOnly) { if(arrows) permutation(faces,cornersOnly) else emptyList() }
    Canvas(modifier.aspectRatio(1f)) {
        val d=size.minDimension/3.86f
        val w=.36f*d
        val x0=(size.width-3*d)/2
        val y0=(size.height-3*d)/2
        fun color(i: Int)=palette[FACES.indexOf(faces[i])]
        for(i in 0..8) sticker(x0+(i%3)*d,y0+(i/3)*d,d,d,color(i))
        for(i in 0..2) {
            val x=x0+i*d
            val y=y0+i*d
            sticker(x,y0-.43f*d,d,w,color(47-i))
            sticker(x,y0+3.07f*d,d,w,color(18+i))
            sticker(x0-.43f*d,y,w,d,color(36+i))
            sticker(x0+3.07f*d,y,w,d,color(11-i))
        }
        fun center(i: Int)=Offset(x0+(i%3+.5f)*d,y0+(i/3+.5f)*d)
        for((from,to) in paths) {
            val vec=center(to)-center(from)
            val u=vec/vec.getDistance()
            val normal=Offset(-u.y,u.x)
            val offset=normal*(if((to to from) in paths) .12f*d else 0f)
            val a=center(from)+offset+u*(.12f*d)
            val b=center(to)+offset-u*(.12f*d)
            for(outline in listOf(true,false)) {
                val tint=if(outline) Color.White else Color(0xff171923)
                val width=d*(if(outline) .13f else .075f)
                drawLine(tint,a,b,width,StrokeCap.Round)
                for(sign in listOf(-1,1)) drawLine(tint,b,b-u*(.23f*d)+normal*(.16f*d*sign),width,StrokeCap.Round)
            }
        }
    }
}
@Composable fun CaseDiagram(faces: String,p: Settings,category: String,modifier: Modifier) {
    val cmll="CMLL" in category
    if(cmll || "OLL" in category || "PLL" in category)
        TopDiagram(faces,p,cmll || "PLL" in category,cmll,modifier)
    else UnfoldedNet(faces,p,modifier)
}
