package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp

@Composable private fun Choice(title: Int,options: Int,index: Int,change: (Int)->Unit) {
    Label(str(title),size=14,color=ink.muted,bold=true)
    Segments(str(options).split(" / "),index,change)
}
@Composable private fun BaseChoice(p: Study,set: (Study)->Unit) =
    Choice(R.string.base_color,R.string.base_options,"UD*=".indexOf(p.base)) { set(p.copy(base="UD*="[it])) }

@Composable fun VisualPreferences(s: Session,p: Settings) {
    val data=s.data
    CardBox {
        Label(str(R.string.appearance),size=20,bold=true)
        Segments(str(R.string.theme_modes).split(" / "),p.theme) { k -> data.edit { it.copy(theme=k) } }
        Option(str(R.string.keep_screen),p.keepScreenOn) { b -> data.edit { it.copy(keepScreenOn=b) } }
        Option(str(R.string.four_u),p.centerFourU) { b -> data.edit { it.copy(centerFourU=b) } }
        Option(str(R.string.allow_portrait),p.portrait) { b -> data.edit { it.copy(portrait=b) } }
        Option(str(R.string.contrast),p.contrast) { b -> data.edit { it.copy(contrast=b) } }
        Option(str(R.string.uniform_state),p.randomState) { b -> data.edit { it.copy(randomState=b) } }
        BaseChoice(s.lessons.options,s.lessons::configure)
        val speeds=listOf(320,200,120)
        Choice(R.string.turn_speed,R.string.speeds,speeds.indexOf(p.turnMs)) { k -> data.edit { it.copy(turnMs=speeds[k]) } }
    }
    CardBox {
        Choice(R.string.arrow_style,R.string.arrow_modes,p.rearStyle) { k -> data.edit { it.copy(rearStyle=k) } }
        Option(str(R.string.badge_move),p.moveBadge) { b -> data.edit { it.copy(moveBadge=b) } }
        Option(str(R.string.mask_lesson),p.masking) { b -> data.edit { it.copy(masking=b) } }
        var part by remember { mutableIntStateOf(0) }
        Choice(R.string.arrow_colors,R.string.arrow_parts,part) { part=it }
        val current=listOf(p.hintColor,p.undoColor,p.rearColor,p.rearUndo)[part]
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            listOf(0x34C759,0xFF3B30,0x5AC8FA,0xFF8A80,0xFFD60A,0xC38AFF,0xFFFFFF,0xFF9100).forEach { rgb ->
                Box(Modifier.size(42.dp).border(if(rgb==current) 3.dp else 1.dp,if(rgb==current) ink.text else ink.border,CircleShape)
                    .padding(5.dp).background(Color(rgb or 0xff000000.toInt()),CircleShape).clickable {
                        val selected=part
                        data.edit { when(selected) {
                            0 -> it.copy(hintColor=rgb)
                            1 -> it.copy(undoColor=rgb)
                            2 -> it.copy(rearColor=rgb)
                            else -> it.copy(rearUndo=rgb)
                        } }
                    })
            }
        }
    }
}
@Composable fun stageName(stage: String): String=when(stage) {
    "ALL" -> str(R.string.all_stages)
    "CORNERS" -> str(R.string.only_corners)
    "MIDDLE" -> str(R.string.only_middle)
    "SETUP" -> str(R.string.prepare)
    "CROSS" -> "Cross"
    else -> stage
}
@Composable fun StudyOptions(method: Method,p: Study,set: (Study)->Unit) {
    Label(str(R.string.single_stage),size=15,bold=true)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        (listOf("ALL")+method.stages()).forEach { key ->
            Action(stageName(key),primary=p.stage==key) { set(p.copy(stage=key)) }
        }
    }
    BaseChoice(p,set)
    if(method==Method.ROUX) {
        Label("CMLL",size=14,bold=true)
        Segments(str(R.string.cmll_choices).split(" / "),if(p.fullCmll) 1 else 0) { set(p.copy(fullCmll=it==1)) }
        Label("LSE",size=14,bold=true)
        Segments(str(R.string.lse_choices).split(" / "),if(p.gyroLse) 1 else 0) { set(p.copy(gyroLse=it==1)) }
    } else {
        if(method==Method.BASIC) {
            Label("Cross",size=14,bold=true)
            Segments(str(R.string.cross_kinds).split(" / "),p.cross) { set(p.copy(cross=it)) }
            Choice(R.string.basic_moves,R.string.basic_options,if(p.intuitiveCorners) 1 else 0) {
                set(p.copy(intuitiveCorners=it==1))
            }
        } else {
            Label("F2L",size=14,bold=true)
            Segments(str(R.string.pairs_mode).split(" / "),if(p.intuitivePairs) 1 else 0) { set(p.copy(intuitivePairs=it==1)) }
        }
        Label("OLL",size=14,bold=true)
        Segments(str(R.string.ll_choices).split(" / "),p.oll) { set(p.copy(oll=it)) }
        Label("PLL",size=14,bold=true)
        Segments(str(R.string.ll_choices).split(" / "),p.pll) { set(p.copy(pll=it)) }
    }
}
