package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

private fun score(value: Long?)=when { value==null -> "—"; value<0 -> "DNF"; else -> seconds(value) }
private fun Solve.display() = if(penalty<0) "DNF" else seconds(total!!)+if(penalty==2) " +" else ""
@Composable private fun Target.label() = when(this) { Target.FULL -> str(R.string.full); Target.CROSS -> "Cross"; else -> name }
@Composable fun TimerPanel(s: Session) {
    val race=s.race
    val rows by s.solves.collectAsStateWithLifecycle()
    val times=remember(rows,race.target) { rows.filter { it.target==race.target.name }.map { it.total } }
    val locked=race.mode==StageMode.RUNNING || race.mode==StageMode.INSPECTION
    if(!locked) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Target.entries.forEach { target ->
            Action(target.label(),primary=race.target==target) { race.start(target) }
        }
    }
    CardBox {
        val g=race.guide
        if(g!=null) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(str(R.string.scrambling),18,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.scramble)) { race.start() }
            }
            GuideStrip(g)
            Label(race.sequence.joinToString(" "),14,ink.muted,mono=true)
        } else if(race.mode==StageMode.IDLE || race.mode==StageMode.RESYNC) {
            Label(str(if(race.mode==StageMode.RESYNC) R.string.missed else R.string.physical_solved),15,ink.warn)
            Action(str(R.string.scramble)) { race.start() }
        } else {
            TimerClock(race)
            if(race.mode==StageMode.FINISHED) Action(str(R.string.scramble),Modifier.fillMaxWidth(),true) { race.start() }
        }
        val tps=if(race.duration>0) race.count*1000.0/race.duration else 0.0
        Metrics("PB" to score(times.filterNotNull().minOrNull()),"ao5" to score(trimmed(times,5)),
            "ao12" to score(trimmed(times,12)),"TPS" to decimal(tps))
    }
}
@Composable private fun TimerClock(race: Race) {
    val mode=race.mode
    var elapsed by remember(mode) { mutableLongStateOf(0L) }
    LaunchedEffect(mode) {
        if(mode==StageMode.RUNNING || mode==StageMode.INSPECTION) while(true) {
            elapsed=now()-race.began
            delay(16)
        }
    }
    val penalty=if(mode==StageMode.INSPECTION) inspectionPenalty(elapsed) else race.penalty
    val warn=when { penalty<0 -> "DNF"; penalty>0 -> "+2"; else -> "" }
    val title=when(mode) {
        StageMode.RUNNING -> R.string.running
        StageMode.INSPECTION -> R.string.inspection
        StageMode.FINISHED -> R.string.success
        else -> R.string.ready
    }
    val value=when(mode) {
        StageMode.RUNNING -> elapsed
        StageMode.INSPECTION -> (15000-elapsed).coerceAtLeast(0)
        StageMode.FINISHED -> race.duration+1000L*maxOf(0,penalty)
        else -> 0L
    }
    val tint=when {
        penalty!=0 -> ink.bad
        mode==StageMode.INSPECTION && elapsed>=12000 -> ink.bad
        mode==StageMode.INSPECTION && elapsed>=8000 -> ink.warn
        mode==StageMode.FINISHED -> ink.good
        else -> ink.text
    }
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Label(str(title)+"  "+warn,15,tint,true)
        Label(seconds(value),56,tint,true)
        Label(race.count.toString()+" "+str(R.string.turns),12,ink.muted)
    }
}

@Composable fun HistoryPanel(s: Session) {
    val rows by s.solves.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Solve?>(null) }
    val current=selected
    if(current!=null) {
        Viewer(s,current) { selected=null }
        return
    }
    if(rows.isEmpty()) {
        CardBox { Label(str(R.string.empty),20,bold=true); Label(str(R.string.no_solve),14,ink.muted) }
        return
    }
    val format=remember { SimpleDateFormat("dd/MM · HH:mm",Locale.getDefault()) }
    val recent=rows.filter { it.target==rows.first().target }.mapNotNull { it.total }.take(20).reversed()
    CardBox {
        Label(str(R.string.trend)+" · "+Target.valueOf(rows.first().target).label(),18,bold=true)
        if(recent.isNotEmpty()) Trend(recent)
    }
    var limit by remember { mutableIntStateOf(20) }
    CardBox {
        Label(str(R.string.recent)+"  ·  "+rows.size,20,bold=true)
        rows.take(limit).forEach { solve ->
            Row(Modifier.fillMaxWidth().clickable { selected=solve }.padding(vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(solve.display(),18,if(solve.penalty==0) ink.text else ink.warn,true)
                    Label(format.format(Date(solve.date))+"  ·  "+Target.valueOf(solve.target).label(),12,ink.muted)
                }
                Label(str(R.string.replay)+"  ›",14,ink.blue,true)
            }
            HorizontalDivider(color=ink.border)
        }
        if(rows.size>limit) Action(str(R.string.next)) { limit+=20 }
    }
}
@Composable private fun Trend(values: List<Long>) {
    val c=ink
    val lo=values.min()
    val hi=values.max()
    Canvas(Modifier.height(86.dp).fillMaxWidth().padding(5.dp)) {
        repeat(3) { i -> drawLine(c.border,Offset(0f,i*size.height/2),Offset(size.width,i*size.height/2),1.dp.toPx()) }
        var prev: Offset?=null
        values.forEachIndexed { i,v ->
            val y=if(hi==lo) .5f else (hi-v).toFloat()/(hi-lo)
            val p=Offset(i*size.width/maxOf(1,values.lastIndex),y*size.height)
            prev?.let { drawLine(c.blue,it,p,2.dp.toPx(),StrokeCap.Round) }
            drawCircle(c.blue,3.dp.toPx(),p)
            prev=p
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Label("↓ "+seconds(lo)+" s",12,c.good,true)
        Label("↑ "+seconds(hi)+" s",12,c.muted)
    }
}
@Composable private fun Viewer(s: Session,solve: Solve,back: ()->Unit) {
    val replay=remember(solve) { Replay(solve) }
    var index by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(1) }
    val rates=listOf(.5f,1f,1.5f,2f)
    val end=replay.turns.size
    fun seek(i: Int,animate: Boolean=false) {
        val old=index
        index=i.coerceIn(0,end)
        val move=if(animate && index==old+1) replay.turns[old].move else null
        s.replayFrame=Frame(replay.states[index],move,sequence=index.toLong())
        s.gl?.gyro(replay.pose(replay.at(index)))
    }
    DisposableEffect(solve) {
        seek(0)
        onDispose { s.replayFrame=null; s.gl?.gyro(s.live) }
    }
    LaunchedEffect(playing,speed) {
        if(playing) {
            val initial=replay.at(index)
            val started=now()
            while(index<end) {
                val at=initial+((now()-started)*rates[speed]).toLong()
                while(index<end && replay.at(index+1)<=at) seek(index+1,true)
                s.gl?.gyro(replay.pose(at))
                delay(16)
            }
            playing=false
        }
    }
    CardBox {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(solve.display()+" s  ·  "+str(R.string.replay),20,bold=true,modifier=Modifier.weight(1f))
            Action(str(R.string.back),onClick=back)
        }
        Label(solve.scramble,14,ink.muted,mono=true)
        Segments(listOf("0.5×","1×","1.5×","2×"),speed) { speed=it }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Action("−1",Modifier.weight(1f)) { playing=false; seek(index-1) }
            Action(str(if(playing) R.string.pause else R.string.play),Modifier.weight(2f),true) {
                if(index==end) seek(0)
                playing=!playing
            }
            Action("+1",Modifier.weight(1f)) { playing=false; seek(index+1,true) }
        }
        Slider(index.toFloat(),{ playing=false; seek(it.roundToInt()) },valueRange=0f..end.toFloat())
        val color=ink.blue
        Canvas(Modifier.fillMaxWidth().height(6.dp).padding(horizontal=10.dp)) {
            replay.phases.forEach { drawCircle(color,3.dp.toPx(),Offset(size.width*it.end/end,size.height/2)) }
        }
        Label("$index/$end   ·   "+seconds(replay.at(index))+" s   ·   "+(replay.turns.getOrNull(index-1)?.notation ?: "—"),15,bold=true)
    }
    CardBox {
        Label("CFOP",20,bold=true)
        replay.phases.forEach { phase ->
            Column(Modifier.fillMaxWidth().clickable { playing=false; seek(phase.end) },verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Label(phase.name,15,if(phase.end==index) ink.blue else ink.text,true,Modifier.weight(1f))
                    Label(seconds(phase.duration)+" s   ·   "+phase.moves+" "+str(R.string.turns)+"   ·   "+decimal(phase.tps)+" TPS",14)
                }
                Box(Modifier.fillMaxWidth().height(7.dp).background(ink.second,pill)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(phase.duration.toFloat()/maxOf(1L,solve.duration)).background(ink.blue,pill))
                }
                Label(str(R.string.pauses)+" "+seconds(phase.pause)+" s    ·    "+str(R.string.rotations)+" "+phase.rotations,12,
                    if(phase.pause>350) ink.warn else ink.muted)
            }
        }
    }
}
