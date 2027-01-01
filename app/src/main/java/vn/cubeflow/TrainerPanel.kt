package vn.cubeflow

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import java.util.Locale
import androidx.lifecycle.compose.collectAsStateWithLifecycle

fun seconds(ms: Long)="%.2f".format(Locale.US,ms/1000.0)
fun decimal(value: Double)="%.1f".format(Locale.US,value)
@Composable fun Metrics(vararg stats: Pair<String,String>) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        stats.forEach { (title,value) ->
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Label(title.uppercase(),size=12,color=ink.muted,lines=2)
                Label(value,size=18,bold=true)
            }
        }
    }
}
@Composable private fun drillGoal(a: Algorithm): String {
    return when(a.category) {
        "F2L" -> str(R.string.study_pair_dfr_and_fr_in_the)
        "OLL","2-OLL" -> {
            val edge=a.category=="2-OLL" && a.id.substringAfterLast('-').toInt()<=3
            if(edge) str(R.string.study_focus_on_the_four_u_edges)
            else str(R.string.study_face_all_u_stickers_up_without)
        }
        "PLL","2-PLL" -> {
            str(R.string.study_match_centers_without_flipping_u_follow)
        }
        "CMLL","2-CMLL" -> str(R.string.study_solve_the_four_u_corners_and)
        "LSE" -> str(R.string.study_use_m_and_u_to_finish)
        else -> str(R.string.study_keep_d_down_and_f_in)
    }
}

@Composable fun TrainerPanel(s: Session,p: Settings,methods: ()->Unit) {
    var picker by remember { mutableStateOf(false) }
    val available=remember(s.lessons.method,s.lessons.options) { s.drillSet() }
    val a=s.algorithm
    val vi=p.language=="vi"
    val g=s.guide
    val r=s.result
    val grip=if(g!=null || r!=null) s.drillGrip else s.selectedGrip()
    Segments(listOf(str(R.string.level1),str(R.string.level2),str(R.string.level3)),s.level) {
        s.level=it
        if(s.virtual || s.guide!=null) s.practice(a)
    }
    CardBox {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).clickable { picker=true }) {
                Label((if(a.category=="LBL") str(R.string.basic) else a.category)+"  /  "+str(R.string.library)+"  ▾",size=12,color=ink.blue,bold=true)
                Label(if(vi) a.name else a.english,size=20,bold=true)
            }
            Action(if(g==null && r==null) str(R.string.start) else str(R.string.again),primary=g==null) { s.practice(a) }
            if(r!=null) Action(str(R.string.next),primary=true) { s.nextCase() }
        }
        val records by s.mastery.collectAsStateWithLifecycle()
        val group=remember(a.category,available) { available.filter { it.category==a.category } }
        val left=group.count { c -> records.none { it.id==c.id && it.reps>0 } }
        Label(pluralStringResource(R.plurals.remaining_cases,left,left,group.size),size=13,color=ink.blue,bold=true)
        Label(if(vi) a.tip else a.tipEn,size=14,color=ink.muted)
        if(s.level==0) {
            val start=remember(a,grip) { a.preview(grip) }
            CaseDiagram(start.faces,p,a.category,Modifier.width(162.dp))
            Label(drillGoal(a),size=14)
            a.alts.forEach { seq -> Label("≡  "+seq,size=14,color=ink.blue,mono=true) }
        }
        if(g!=null) HandGuide(s,p,g)
        if(g!=null) s.drillRotation?.let { move ->
            Action(str(R.string.confirm_flip,move),Modifier.fillMaxWidth()) { s.confirmDrillRotation() }
        }
        if(g?.wrong==true) Action(str(R.string.skip_move),tint=ink.bad) { s.nextCase() }
        if(g!=null && s.level==1 && !g.visible) {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.horizontalScroll(rememberScrollState())) {
                g.steps.forEachIndexed { i,_ ->
                    Box(Modifier.size(34.dp,31.dp).background(if(i<g.index) ink.good.copy(.3f) else ink.second,tileShape),
                        contentAlignment=Alignment.Center) { Label(if(i<g.index) "✓" else "•",size=14,color=ink.muted,bold=true) }
                }
            }
        } else if(g!=null) GuideStrip(g,if(g.setup) emptyList() else a.triggers)
        if(r!=null) {
            Label(str(R.string.success),size=15,color=ink.good,bold=true)
            Metrics(str(R.string.recognize) to seconds(r.recognition),str(R.string.execution) to seconds(r.execution),
                "TPS" to decimal(r.tps),str(R.string.accuracy) to (r.accuracy.toString()+"%"))
        }
        if(s.interrupted) Label(str(R.string.missed),size=14,color=ink.warn)
        if(!s.virtual && g==null && r==null) Label(str(R.string.physical_tip),size=14,color=ink.muted)
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(str(R.string.library)+"  ·  "+available.size,Modifier.weight(1f)) { picker=true }
        Action(str(R.string.weak),Modifier.weight(1f)) { s.weakDrill() }
    }
    if(picker) AppDialog(onDismissRequest={ picker=false }) {
        var category by remember { mutableStateOf(a.category) }
        var query by remember { mutableStateOf("") }
        var status by remember { mutableIntStateOf(0) }
        val records by s.mastery.collectAsStateWithLifecycle()
        val results=remember(available,category,query,status,records) {
            val db=records.associateBy { it.id }
            val now=System.currentTimeMillis()
            available.filter { item ->
                val r=db[item.id]
                val level=when { r==null -> 1; r.reps==0 || r.due<=now -> 2; else -> 3 }
                (status==0 || status==level) &&
                (if(query.isBlank()) item.category==category else
                    listOf(item.name,item.english,item.moves,item.category).any { it.contains(query.trim(),true) })
            }
        }
        CardBox {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query,{ query=it },Modifier.weight(1f),singleLine=true,placeholder={ Text(str(R.string.pick_case)) })
                Action(str(R.string.close)) { picker=false }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Action(s.lessons.method.title(vi)+"  ▾") { picker=false; methods() }
                available.map { it.category }.distinct().forEach { key ->
                    Action(if(key=="LBL") str(R.string.basic) else key,primary=category==key) { category=key; query="" }
                }
            }
            Segments(str(R.string.srs_options).split(" / "),status) { status=it }
            if(results.isEmpty()) Label(str(R.string.no_cases),size=14,color=ink.muted)
            key(category,status,query) {
                LazyColumn(Modifier.weight(1f,fill=false)) {
                    items(results,key={ it.id }) { case ->
                        Row(Modifier.fillMaxWidth().clickable {
                            s.practice(case)
                            picker=false
                        }.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            val faces=remember(case,grip) { case.preview(grip).faces }
                            CaseDiagram(faces,p,case.category,Modifier.width(65.dp))
                            Column(Modifier.weight(1f)) {
                                Label(if(vi) case.name else case.english,size=16,color=if(a.id==case.id) ink.blue else ink.text,bold=true)
                                Label(case.moves,size=13,color=ink.muted,mono=true)
                            }
                        }
                        HorizontalDivider(color=ink.border)
                    }
                }
            }
        }
    }
}
@Composable internal fun centerName(p: Settings,face: Char): String {
    val i=FACES.indexOf(face)
    return if(p.scheme==2 && !p.contrast) "#"+p.palette[i]
        else androidx.compose.ui.res.stringArrayResource(R.array.center_names)[i]
}

@Composable internal fun HandGuide(s: Session,p: Settings,g: Guidance) {
    if(s.virtual || !g.visible) return
    val held=s.held ?: return
    if(g.hint?.band==Band.ORBIT) {
        Label(str(R.string.whole_cube),size=15,color=ink.text,bold=true,
            modifier=Modifier.fillMaxWidth().background(ink.warn.copy(.16f),tileShape).padding(10.dp))
    } else {
        Label(str(R.string.hold_centers,centerName(p,held.physical('U')),
            centerName(p,held.physical('F')),centerName(p,held.physical('R'))),size=13,color=ink.muted,bold=true)
    }
    if(g.wrong && s.oppositeAxis!=null) {
        Action(str(R.string.correct_grip),Modifier.fillMaxWidth(),onClick=s::syncOppositeGrip)
    }
}

@Composable fun GuideStrip(g: Guidance,triggers: List<String> = emptyList()) {
    if(!g.visible) {
        Label(str(R.string.drill),size=15,color=ink.muted,bold=true)
        return
    }
    val color by animateColorAsState(if(g.wrong) ink.bad else ink.blue,
        spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMediumLow),label="feedback")
    if(g.wrong) Label(str(R.string.wrong,g.hint.toString()),size=16,color=ink.bad,bold=true,
        modifier=Modifier.fillMaxWidth().background(ink.bad.copy(.1f),tileShape).padding(10.dp))
    val list=rememberLazyListState()
    LaunchedEffect(g.index,g.steps) { list.animateScrollToItem(maxOf(0,g.index-1)) }
    val groups=remember(triggers) { triggers.flatMapIndexed { i,t -> List(moves(t).size) { i } } }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(74.dp,58.dp).background(color,tileShape),contentAlignment=Alignment.Center) {
            Label(g.hint.toString(),size=34,color=Color.White,bold=true,mono=true)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                val info=when { g.hint?.face in listOf('x','y','z') -> R.string.watch
                    g.setup -> R.string.prepare; else -> R.string.next_move }
                Label(str(info).uppercase(),size=12,color=ink.muted,bold=true,modifier=Modifier.weight(1f))
                Label((if(g.half) "½   " else "")+(g.index+1)+"/"+g.steps.size,size=12,color=color,bold=true)
            }
            LazyRow(state=list,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                itemsIndexed(g.steps) { i,m ->
                    val active=i==g.index
                    val past=i<g.index
                    val tint=when { past -> ink.good; active -> color; groups.getOrNull(i)?.rem(2)==1 -> ink.blue; else -> ink.muted }
                    Label(m.toString(),size=16,color=tint,bold=true,modifier=Modifier.background(tint.copy(alpha=.10f),tileShape)
                        .then(if(active) Modifier.border(1.dp,color,tileShape) else Modifier)
                        .padding(horizontal=10.dp,vertical=6.dp),mono=true,strike=past)
                }
            }
        }
    }
    val progress by animateFloatAsState((g.index+if(g.half) .5f else 0f)/g.steps.size,
        spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMediumLow),label="lesson")
    Box(Modifier.fillMaxWidth().height(4.dp).background(ink.second,pill)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f,1f)).background(color,pill))
    }
}
