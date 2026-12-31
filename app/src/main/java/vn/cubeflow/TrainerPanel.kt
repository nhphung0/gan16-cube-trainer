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
                Label(title.uppercase(),12,ink.muted,lines=2)
                Label(value,18,bold=true)
            }
        }
    }
}
private fun drillGoal(a: Algorithm,vi: Boolean): String {
    fun say(v: String,e: String)=if(vi) v else e
    return when(a.category) {
        "F2L" -> say("Ghép góc DFR và cạnh FR vào khe trước phải. Sau bước cuối, cả hai viên phải khớp với tâm F và R, dấu cộng D vẫn nguyên.",
            "Pair DFR and FR in the front-right slot. Both pieces should match F and R while preserving the D cross.")
        "OLL","2-OLL" -> {
            val edge=a.category=="2-OLL" && a.id.substringAfterLast('-').toInt()<=3
            if(edge) say("Chỉ xét bốn cạnh U. Tạo dấu cộng trước để tách việc định hướng góc thành bài riêng.",
                "Focus on the four U edges. Build a cross to isolate corner orientation.")
            else say("Đưa các nhãn U lên trên, giữ nguyên hai tầng dưới. Màu bên chưa cần khớp vì PLL sẽ đổi vị trí các viên.",
                "Face all U stickers up without disturbing the lower layers. PLL handles side alignment later.")
        }
        "PLL","2-PLL" -> {
            val start=CubeState().apply(outerTurns(moves(a.moves)).inverse())
            val displaced=listOf("UF","UR","UB","UL","UFR","UBR","UBL","UFL").filterNot(start::fixed)
            val targets=displaced.joinToString("  ") { positionName(start.locate(it))+"→"+positionName(home(it)) }
            say("Đổi vị trí theo màu tâm, giữ nguyên hướng mặt U. Vị trí hiện tại → đích\n",
                "Match centers without flipping U. Current position → destination\n")+targets
        }
        else -> say("Giữ D ở dưới và F ở trước. So lại các ô vừa di chuyển với màu tâm khi kết thúc.",
            "Keep D down and F in front. Check moved stickers against their centers when done.")
    }
}

@Composable fun TrainerPanel(s: Session,p: Settings) {
    var picker by remember { mutableStateOf(false) }
    val a=s.algorithm
    val vi=p.language=="vi"
    val g=s.guide
    val r=s.result
    Segments(listOf(str(R.string.level1),str(R.string.level2),str(R.string.level3)),s.level) {
        s.level=it
        if(s.virtual || s.guide!=null) s.practice(a)
    }
    CardBox {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).clickable { picker=true }) {
                Label((if(a.category=="LBL") str(R.string.basic) else a.category)+"  /  "+str(R.string.library)+"  ▾",12,ink.blue,true)
                Label(if(vi) a.name else a.english,20,bold=true)
            }
            Action(if(g==null && r==null) str(R.string.start) else str(R.string.again),primary=g==null) { s.practice(a) }
            if(r!=null) Action(str(R.string.next),primary=true) { s.nextCase() }
        }
        val records by s.mastery.collectAsStateWithLifecycle()
        val group=remember(a.category) { s.library.filter { it.category==a.category } }
        val left=group.count { c -> records.none { it.id==c.id && it.reps>0 } }
        Label(if(vi) "Còn $left/${group.size} trường hợp chưa đạt trong nhóm" else
            "$left/${group.size} cases still to pass in this group",13,ink.blue,true)
        Label(if(vi) a.tip else a.tipEn,14,ink.muted)
        if(s.level==0) {
            val start=remember(a) { CubeState().apply(moves(a.setupMoves)) }
            FaceStrip(start.faces,p)
            Label(drillGoal(a,vi),14)
        }
        if(g!=null && s.level==1 && !g.visible) {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.horizontalScroll(rememberScrollState())) {
                g.steps.forEachIndexed { i,_ ->
                    Box(Modifier.size(34.dp,31.dp).background(if(i<g.index) ink.good.copy(.3f) else ink.second,tileShape),
                        contentAlignment=Alignment.Center) { Label(if(i<g.index) "✓" else "•",14,ink.muted,true) }
                }
            }
        } else if(g!=null) GuideStrip(g,if(g.setup) emptyList() else a.triggers)
        if(r!=null) {
            Label(str(R.string.success),15,ink.good,true)
            Metrics(str(R.string.recognize) to seconds(r.recognition),str(R.string.execution) to seconds(r.execution),
                "TPS" to decimal(r.tps),str(R.string.accuracy) to (r.accuracy.toString()+"%"))
        }
        if(s.interrupted) Label(str(R.string.missed),14,ink.warn)
        if(!s.virtual && g==null && r==null) Label(str(R.string.physical_tip),14,ink.muted)
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(str(R.string.library)+"  ·  "+s.library.size,Modifier.weight(1f)) { picker=true }
        Action(str(R.string.weak),Modifier.weight(1f)) { s.weakDrill() }
    }
    if(picker) AppDialog(onDismissRequest={ picker=false }) {
        var category by remember { mutableStateOf(a.category) }
        CardBox {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(str(R.string.library),20,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.close)) { picker=false }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                s.library.map { it.category }.distinct().forEach { key ->
                    Action(if(key=="LBL") str(R.string.basic) else key,primary=category==key) { category=key }
                }
            }
            key(category) {
                LazyColumn(Modifier.weight(1f,fill=false)) {
                    items(s.library.filter { it.category==category },key={ it.id }) { case ->
                        Column(Modifier.fillMaxWidth().clickable {
                            s.practice(case)
                            picker=false
                        }.padding(vertical=11.dp)) {
                            Label(if(vi) case.name else case.english,16,if(a.id==case.id) ink.blue else ink.text,true)
                            Label(case.moves,13,ink.muted,mono=true)
                        }
                        HorizontalDivider(color=ink.border)
                    }
                }
            }
        }
    }
}
@Composable fun GuideStrip(g: Guidance,triggers: List<String> = emptyList()) {
    if(!g.visible) {
        Label(str(R.string.drill),15,ink.muted,true)
        return
    }
    val color by animateColorAsState(if(g.wrong) ink.bad else ink.blue,
        spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMediumLow),label="feedback")
    if(g.wrong) Label(str(R.string.wrong,g.hint.toString()),16,ink.bad,true,
        Modifier.fillMaxWidth().background(ink.bad.copy(.1f),tileShape).padding(10.dp))
    val list=rememberLazyListState()
    LaunchedEffect(g.index,g.steps) { list.animateScrollToItem(maxOf(0,g.index-1)) }
    val groups=remember(triggers) { triggers.flatMapIndexed { i,t -> List(moves(t).size) { i } } }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(74.dp,58.dp).background(color,tileShape),contentAlignment=Alignment.Center) {
            Label(g.hint.toString(),34,Color.White,true,mono=true)
        }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                val info=when { g.hint?.face in listOf('x','y','z') -> R.string.watch
                    g.setup -> R.string.prepare; else -> R.string.next_move }
                Label(str(info).uppercase(),12,ink.muted,true,Modifier.weight(1f))
                Label((if(g.half) "½   " else "")+(g.index+1)+"/"+g.steps.size,12,color,true)
            }
            LazyRow(state=list,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                itemsIndexed(g.steps) { i,m ->
                    val active=i==g.index
                    val past=i<g.index
                    val tint=when { past -> ink.good; active -> color; groups.getOrNull(i)?.rem(2)==1 -> ink.blue; else -> ink.muted }
                    Label(m.toString(),16,tint,true,Modifier.background(tint.copy(alpha=.10f),tileShape)
                        .then(if(active) Modifier.border(1.dp,color,tileShape) else Modifier)
                        .padding(horizontal=10.dp,vertical=6.dp),mono=true,strike=past)
                }
            }
        }
    }
    val progress by animateFloatAsState((g.index+if(g.half) .5f else 0f)/g.steps.size,
        spring(Spring.DampingRatioNoBouncy,Spring.StiffnessMediumLow),label="lesson")
    Box(Modifier.fillMaxWidth().height(4.dp).background(ink.second,pill)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).background(color,pill))
    }
}
