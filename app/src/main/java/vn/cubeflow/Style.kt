package vn.cubeflow

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*

data class Ink(val bg: Color, val card: Color, val second: Color, val border: Color, val text: Color,
    val muted: Color, val blue: Color, val good: Color, val bad: Color, val warn: Color, val stage: Color)
private val light=Ink(Color(0xfff5f5f7),Color.White,Color(0xffefeff4),Color(0xffe5e5ea),Color(0xff1d1d1f),
    Color(0xff6e6e73),Color(0xff007aff),Color(0xff34c759),Color(0xffff3b30),Color(0xffff9500),Color(0xffefeff4))
private val night=Ink(Color.Black,Color(0xff1c1c1e),Color(0xff2c2c2e),Color(0xff38383a),Color(0xfff5f5f7),
    Color(0xff98989d),Color(0xff0a84ff),Color(0xff30d158),Color(0xffff453a),Color(0xffff9f0a),Color(0xff111113))
val LocalInk=staticCompositionLocalOf { light }
val ink: Ink @Composable get() = LocalInk.current
val pill=RoundedCornerShape(999.dp)
val tileShape=RoundedCornerShape(12.dp)
val cardShape=RoundedCornerShape(18.dp)
@Composable fun themeDark(theme: Int)=when(theme) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
@Composable fun FlatTheme(theme: Int,content: @Composable () -> Unit) {
    val dark=themeDark(theme)
    val c=if (dark) night else light
    val colors=(if (dark) darkColorScheme() else lightColorScheme()).copy(primary=c.blue, surface=c.card,
        background=c.bg, onSurface=c.text, onBackground=c.text, outline=c.border, error=c.bad)
    CompositionLocalProvider(LocalInk provides c) { MaterialTheme(colorScheme=colors,content=content) }
}
@Composable fun Label(s: String, modifier: Modifier=Modifier, size: Int=15, color: Color=ink.text,
    bold: Boolean=false, mono: Boolean=false, lines: Int=Int.MAX_VALUE, strike: Boolean=false) {
    Text(s,modifier, color=color, fontSize=size.sp, maxLines=lines, overflow=TextOverflow.Ellipsis,
        style=TextStyle(fontFeatureSettings="tnum",fontFamily=if (mono) FontFamily.Monospace else FontFamily.SansSerif,
            fontWeight=when { mono && bold -> FontWeight.Bold; bold -> FontWeight.SemiBold; else -> FontWeight.Medium },
            textDecoration=if(strike) TextDecoration.LineThrough else TextDecoration.None,
            letterSpacing=when { size>=50 -> (-1.5).sp; size<=12 && s.any(Char::isUpperCase) && s.none(Char::isLowerCase) -> .5.sp; else -> 0.sp }))
}
@Composable fun CardBox(modifier: Modifier=Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(ink.card,cardShape).border(1.dp,ink.border,cardShape).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp),content=body)
}
@Composable fun Action(s: String, modifier: Modifier=Modifier, primary: Boolean=false,
    tint: Color=ink.blue, onClick: () -> Unit) {
    Box(modifier.heightIn(min=42.dp).clip(tileShape).background(if(primary) tint else tint.copy(alpha=.10f))
        .clickable(onClick=onClick).padding(horizontal=12.dp, vertical=7.dp),contentAlignment=Alignment.Center) {
        Label(s,size=14,color=if(primary) Color.White else tint,bold=true)
    }
}
@Composable fun Segments(options: List<String>, index: Int, select: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(ink.second,pill).padding(3.dp)) {
        val w=maxWidth/options.size
        val start by animateDpAsState(w*index,spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMediumLow),label="selection")
        Box(Modifier.matchParentSize()) {
            Box(Modifier.offset { IntOffset(start.roundToPx(),0) }.width(w).fillMaxHeight().background(ink.card,pill).border(1.dp,ink.border,pill))
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),verticalAlignment=Alignment.CenterVertically) {
            options.forEachIndexed { i, s ->
                Box(Modifier.weight(1f).heightIn(min=39.dp).clip(pill).clickable { select(i) }.padding(horizontal=3.dp,vertical=4.dp),
                    contentAlignment=Alignment.Center) {
                    Text(s, fontSize=if (w<108.dp) 12.sp else 14.sp, color=if(i==index) ink.blue else ink.muted,
                        fontWeight=FontWeight.SemiBold, textAlign=TextAlign.Center,lineHeight=15.sp,maxLines=2)
                }
            }
        }
    }
}
@Composable fun Option(s: String, enabled: Boolean, change: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().clickable { change(!enabled) },verticalAlignment=Alignment.CenterVertically) {
        Label(s,modifier=Modifier.weight(1f))
        Switch(enabled,change, colors=SwitchDefaults.colors(checkedTrackColor=ink.good, checkedThumbColor=Color.White))
    }
}
