package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable internal fun StageControls(p: Settings,modifier: Modifier,select: (Int)->Unit) {
    val c=ink
    val names=listOf(R.string.peek_face,R.string.reset,R.string.center,R.string.colors,R.string.mask_lesson)
    Row(modifier.padding(horizontal=4.dp,vertical=5.dp).widthIn(max=268.dp).fillMaxWidth()
        .background(c.card.copy(alpha=.9f),pill).border(1.dp,c.border,pill),
        verticalAlignment=Alignment.CenterVertically) {
        names.forEachIndexed { i,id ->
            val name=stringResource(id)
            val selected=i==4 && p.masking
            Box(Modifier.weight(1f).height(46.dp).clip(pill).clickable(role=Role.Button) { select(i) }
                .semantics { contentDescription=name; if(i==4) this.selected=selected },
                contentAlignment=Alignment.Center) {
                if(selected) Box(Modifier.size(36.dp).background(c.blue.copy(alpha=.13f),pill))
                Canvas(Modifier.size(22.dp)) {
                    val u=size.width/24f
                    val stroke=Stroke(1.85f*u,cap=StrokeCap.Round,join=StrokeJoin.Round)
                    fun pt(x: Int,y: Int)=Offset(x*u,y*u)
                    fun line(x: Int,y: Int,a: Int,b: Int)=drawLine(c.blue,pt(x,y),pt(a,b),stroke.width,StrokeCap.Round)
                    when(i) {
                        0 -> {
                            val eye=Path().apply {
                                moveTo(u,12*u)
                                cubicTo(7*u,2*u,17*u,2*u,23*u,12*u)
                                cubicTo(17*u,22*u,7*u,22*u,u,12*u)
                                close()
                            }
                            drawPath(eye,c.blue,style=stroke)
                            drawCircle(c.blue,3.6f*u)
                        }
                        1 -> {
                            drawArc(c.blue,220f,285f,false,pt(3,3),Size(18*u,18*u),style=stroke)
                            line(2,3,3,10); line(3,10,10,8)
                        }
                        2 -> {
                            drawCircle(c.blue,8*u,style=stroke)
                            drawCircle(c.blue,2.6f*u)
                            line(1,12,5,12); line(19,12,23,12)
                            line(12,1,12,5); line(12,19,12,23)
                        }
                        3 -> listOf(1,2,3,5).forEachIndexed { j,f ->
                            drawCircle(Color(p.palette[f].toInt(16) or Color.Black.toArgb()),4.7f*u,
                                pt(6+j%2*12,6+j/2*12))
                        }
                        else -> repeat(9) { j ->
                            val tint=if(j==4 || selected && j%2==1) c.blue else c.muted.copy(alpha=.55f)
                            drawRoundRect(tint,pt(2+j%3*7,2+j/3*7),Size(5.5f*u,5.5f*u),CornerRadius(1.5f*u))
                        }
                    }
                }
            }
        }
    }
}
