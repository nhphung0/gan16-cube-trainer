package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.ui.res.stringResource as str

@Composable fun LearningPanel(s: Session,p: Settings) {
    val course=s.lessons
    val vi=p.language=="vi"
    Segments(listOf(str(R.string.study_solve_my_cube),str(R.string.study_case_drills)),
        if(course.enabled) 0 else 1) { course.mode(it==0) }
    var picker by remember { mutableStateOf(false) }
    if(picker) MethodPicker(course,vi) { picker=false }
    if(!course.enabled) {
        Action(course.method.title(vi)+"  ▾",Modifier.fillMaxWidth()) { picker=true }
        TrainerPanel(s,p) { picker=true }
        return
    }
    if(course.options.stage!="ALL") Label(str(R.string.single_stage)+" · "+stageName(course.options.stage),size=13,color=ink.blue,bold=true)
    var roadmap by remember { mutableStateOf(false) }
    val synced by s.ble.synced.collectAsStateWithLifecycle()
    val step=course.active
    val ready=s.virtual || synced
    val g=s.guide
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(course.method.title(vi)+"  ▾",Modifier.weight(1f)) { picker=true }
        if(step!=null || course.complete) {
            Action(str(R.string.study_steps)+"  ${minOf(course.index+1,course.plan.size)}/${course.plan.size}") { roadmap=true }
        }
        if(s.virtual && (step!=null || course.complete)) Action(str(R.string.study_shuffle)) { course.shuffle() }
    }
    if(roadmap && course.plan.isNotEmpty()) AppDialog(onDismissRequest={ roadmap=false }) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(course.method.title(vi),size=18,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.study_done)) { roadmap=false }
            }
            Label(if(s.virtual) str(R.string.study_tap_a_step_to_practice_it)
                else str(R.string.study_progress_follows_your_turns_on_the),size=14,color=ink.muted)
            course.plan.forEachIndexed { i,item ->
                val tint=when { i<course.index -> ink.good; i==course.index -> ink.blue; else -> ink.muted }
                Column(Modifier.fillMaxWidth().clip(tileShape).background(tint.copy(alpha=.08f))
                    .clickable(enabled=s.virtual) { course.restart(i); roadmap=false }.padding(10.dp)) {
                    Label((if(i<course.index) "✓ " else "${i+1}. ")+item.title,size=15,color=tint,bold=true)
                    Label(item.turns.joinToString(" "),size=13,color=ink.text,mono=true)
                }
            }
        }
    }
    var help by remember { mutableStateOf(false) }
    var preview by remember(course.plan) { mutableStateOf<LessonStep?>(null) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        if(step!=null) {
            val scroll=rememberScrollState()
            Row(Modifier.weight(1f).horizontalScroll(scroll),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                course.plan.forEachIndexed { i,entry ->
                    if(i==0 || entry.stage!=course.plan[i-1].stage) {
                        val active=entry.stage==step.stage && course.index>=i && course.plan.subList(i,course.index+1).all { it.stage==entry.stage }
                        val bring=remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
                        LaunchedEffect(active) { if(active) bring.bringIntoView() }
                        Action(stageName(entry.stage),Modifier.bringIntoViewRequester(bring),active) {
                            if(s.virtual) course.restart(i) else preview=entry
                        }
                    }
                }
            }
        }
        Action(str(R.string.notation_help)) { help=true }
        if(ready && !course.busy && !s.frame.state.isSolved() && course.options.stage in listOf("ALL","FB","CROSS"))
            Action(str(R.string.optimal_hint,if(course.method==Method.ROUX) "FB" else "Cross")) { course.analyze(optimal=true) }
    }
    if(help) AppDialog(onDismissRequest={ help=false }) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Label(str(R.string.notation_help),size=18,bold=true)
            Label(str(R.string.notation_detail))
            Action(str(R.string.close)) { help=false }
        }
    }
    preview?.let { item -> AppDialog(onDismissRequest={ preview=null }) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Label(item.title,size=18,bold=true)
            CaseDiagram(item.previewFaces,p,item.stage,Modifier.width(164.dp))
            Label(item.reason)
            Label(item.turns.joinToString(" "),mono=true)
            Action(str(R.string.close)) { preview=null }
        }
    } }
    CardBox {
        when {
            course.noShortPath -> {
                Label(str(R.string.no_short),size=15,color=ink.warn)
                Action(str(R.string.replan_skip)) { course.analyze() }
            }
            !ready -> {
                Label(str(R.string.study_waiting_for_6_faces),size=18,bold=true)
                Action(str(R.string.study_connection_details)) { s.bluetoothOpen=true }
            }
            course.busy -> {
                Label(str(R.string.study_analyzing_the_cube),size=16,bold=true)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            course.invalid -> {
                Label(str(R.string.study_could_not_plan_this_state_check),size=15,color=ink.warn)
                Action(str(R.string.study_retry)) { if(s.virtual) course.analyze() else s.ble.readFaces() }
            }
            step!=null && g!=null -> {
                val left=course.plan.size-course.index-1
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Label(step.title,size=18,bold=true,modifier=Modifier.weight(1f))
                    Label(str(R.string.study_more_steps,left),size=12,color=ink.muted)
                }
                val rotation=course.pendingRotation
                HandGuide(s,p,g)
                if(rotation!=null) {
                    if(course.faceDuringSetup) Label(str(R.string.face_during_flip),size=14,color=ink.muted)
                    if(g.wrong) Label(str(R.string.flip_slip,rotation,g.hint ?: ""),size=15,color=ink.bad,bold=true)
                    if(course.canRoll) {
                        val held=requireNotNull(s.held)
                        for(turn in listOf(rotation,Move('z',2))) {
                            val front=held.centers.turn(turn).faces[22]
                            Action(str(R.string.confirm_front,centerName(p,front),turn),Modifier.fillMaxWidth()) {
                                course.confirmFlip(roll=turn.face=='z')
                            }
                        }
                    } else Action(str(R.string.confirm_flip,rotation),Modifier.fillMaxWidth()) { course.confirmFlip() }
                    Action(str(R.string.replan_grip),Modifier.fillMaxWidth()) { course.replanGrip() }
                } else if(g.wrong) Action(str(R.string.replan_skip),tint=ink.bad) { course.analyze() }
                GuideStrip(g)
                val hint=g.hint
                if(hint!=null) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        val resources=androidx.compose.ui.platform.LocalResources.current
                        Label(direction(hint,resources::getString),size=14,color=if(g.wrong) ink.bad else ink.text,bold=true,modifier=Modifier.weight(1f))
                        if(s.virtual) Action(str(R.string.study_turn)+" "+hint,primary=true) { s.data.mock.turn(hint) }
                    }
                }
                HorizontalDivider(color=ink.border)
                Label(str(R.string.study_at_the_start_of_this_step),size=13,color=ink.blue,bold=true)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    CaseDiagram(course.preview(step),p,step.stage,Modifier.weight(1f).heightIn(max=160.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(7.dp)) {
                        Label(str(R.string.goal_caption),size=13,color=ink.good,bold=true)
                        val target=remember(step) { CubeState(step.previewFaces).apply(step.turns).faces }
                        CaseDiagram(target,p,step.stage,Modifier.fillMaxWidth().heightIn(max=136.dp))
                    }
                }
                Label(str(R.string.study_goal_and_reason),size=13,color=ink.blue,bold=true)
                Label(step.reason,size=15)
                if(!s.virtual && step.standard!=step.turns && step.stage!="LSE") Label(str(R.string.ghost_note),size=13,color=ink.muted)
                if(rotation!=null) Label(str(R.string.no_gyro_note),size=13,color=ink.muted)
                if(!s.virtual && g.steps.getOrNull(g.index)?.face?.let { it in "MES" }==true)
                    Label(str(R.string.slice_gan),size=13,color=ink.muted)
                if(step.standard!=step.turns && step.stage=="LSE") {
                    Label(str(R.string.study_equivalent_m_u_notation_follow_the),size=13,color=ink.muted)
                    Label(step.standard.joinToString(" "),size=14,mono=true)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(s.virtual) Action(str(R.string.study_retry_step)) { course.restart(course.index) }
                    Action(str(R.string.study_replan)) { course.analyze() }
                }
            }
            else -> {
                Label(if(course.stageDone || course.complete && course.options.stage!="ALL") str(R.string.stage_done) else if(course.complete) str(R.string.study_all_six_faces_solved)
                    else str(R.string.study_start_from_any_scramble),size=19,
                    color=if(course.complete) ink.good else ink.text,bold=true)
                if(course.complete) Label(str(R.string.study_completed_steps_with,course.plan.size,course.method.title(vi)),size=14,color=ink.muted)
                Label(methodInfo(course.method),size=14,color=ink.muted)
                Label(if(s.virtual) str(R.string.study_shuffle_or_use_the_keypad_below)
                    else str(R.string.study_scramble_your_gan_and_pause_use),size=14)
                if(s.virtual) Action(str(R.string.study_shuffle_and_learn),Modifier.fillMaxWidth(),true) { course.shuffle() }
                else Action(str(R.string.study_refresh_faces)) { s.ble.readFaces() }
            }
        }
    }
}

internal fun direction(m: Move,label: (Int)->String): String {
    val how=when(m.q) {
        1 -> label(R.string.study_90_clockwise)
        2 -> "180°"
        else -> label(R.string.study_90_counterclockwise)
    }
    fun format(id: Int,vararg args: String)=label(id).format(*args)
    return when(m.face) {
        'x' -> if(m.q==2) label(R.string.flip_x2) else format(R.string.turn_x,how)
        'y' -> format(R.string.turn_y,how)
        'z' -> format(R.string.turn_z,how)
        'M' -> format(R.string.slice_m,how)
        'E' -> format(R.string.slice_e,how)
        'S' -> format(R.string.slice_s,how)
        else -> {
            val face=when(m.face.uppercaseChar()) {
                'U' -> R.string.study_top
                'D' -> R.string.study_bottom
                'R' -> R.string.study_right
                'L' -> R.string.study_left
                'F' -> R.string.study_front
                'B' -> R.string.study_back
                else -> error("Unsupported turn $m")
            }
            format(if(m.band==Band.WIDE) R.string.turn_wide else R.string.study_look_at_the_face_and_turn,label(face),how)
        }
    }
}

@Composable private fun MethodPicker(course: LessonSession,vi: Boolean,close: ()->Unit) {
    var chosen by remember { mutableStateOf(course.methods) }
    var settings by remember(chosen.first()) { mutableStateOf(if(chosen.first()==course.method) course.options
        else course.options.copy(stage="ALL",oll=0,pll=0)) }
    var options by remember { mutableStateOf(false) }
    AppDialog(onDismissRequest=close) {
        CardBox {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Label(str(R.string.study_methods),size=18,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.study_done),primary=true) { course.choose(chosen,settings); close() }
            }
            Segments(listOf(str(R.string.study_options),str(R.string.stage_custom)),if(options) 1 else 0) { options=it==1 }
            if(options) {
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    Label(chosen.first().title(vi),size=16,color=ink.blue,bold=true)
                    StudyOptions(chosen.first(),settings) { settings=it }
                }
                return@CardBox
            }
            Label(str(R.string.study_check_several_to_save_tap_a),size=13,color=ink.muted)
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())) {
                Method.entries.forEach { m ->
                    val active=m==chosen.first()
                    Row(Modifier.fillMaxWidth().padding(vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
                        Checkbox(checked=m in chosen,enabled=m !in chosen || chosen.size>1,
                            onCheckedChange={ on -> chosen=if(on) listOf(m)+chosen else chosen-m })
                        Column(Modifier.weight(1f).clickable { course.choose(listOf(m)+(chosen-m)); close() }.padding(vertical=5.dp)) {
                            Label(m.title(vi)+(if(active) "  ●" else ""),size=16,color=if(active) ink.blue else ink.text,bold=true)
                            Label(m.path,size=12,color=ink.blue)
                            Label(methodInfo(m),size=13,color=ink.muted)
                        }
                    }
                    HorizontalDivider(color=ink.border)
                }
            }
        }
    }
}
@Composable private fun methodInfo(m: Method)=when(m) {
    Method.BASIC -> str(R.string.study_solve_layer_by_layer_cross_four)
    Method.TWO -> str(R.string.study_pair_four_f2l_slots_learn_10)
    Method.MIXED -> str(R.string.study_41_f2l_10_two_look_oll)
    Method.FULL -> str(R.string.study_41_f2l_57_oll_21_pll)
    Method.ROUX -> str(R.string.study_build_left_and_right_1_2)
}
