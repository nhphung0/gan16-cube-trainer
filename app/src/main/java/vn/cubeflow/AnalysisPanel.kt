package vn.cubeflow

import androidx.activity.compose.BackHandler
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
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

private fun score(value: Long?)=when { value==null -> "—"; value<0 -> "DNF"; else -> seconds(value) }
internal fun Solve.display() = if(penalty<0) "DNF" else seconds(total!!)+if(penalty==2) "+" else "s"
internal fun inspectionClock(elapsed: Long)=if(elapsed<15000) 15000-elapsed else elapsed.coerceAtMost(17000)
@Composable private fun Target.label() = when(this) { Target.FULL -> "CFOP"; Target.BASIC -> str(R.string.basic); Target.ROUX -> "Roux"; Target.CROSS -> "Cross"; else -> name }
@Composable fun TimerPanel(s: Session,p: Settings) {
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
        if(race.mode==StageMode.GENERATING) {
            Label(str(R.string.generating),size=15,color=ink.muted)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if(g!=null) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(str(R.string.scrambling),size=18,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.scramble)) { race.start() }
            }
            if(g.wrong) Action(str(R.string.skip_move),tint=ink.bad) { race.start() }
            GuideStrip(g)
            Label(race.sequence.joinToString(" "),size=14,color=ink.muted,mono=true)
        } else if(race.mode==StageMode.IDLE || race.mode==StageMode.RESYNC) {
            Label(str(if(race.mode==StageMode.RESYNC) R.string.missed else R.string.physical_solved),size=15,color=ink.warn)
            Action(str(R.string.scramble)) { race.start() }
        } else {
            TimerClock(race)
            if(race.mode==StageMode.FINISHED) rows.firstOrNull { it.id==race.resultId }?.let { row ->
                ResultActions(s,row)
            }
            if(race.mode==StageMode.FINISHED || race.mode==StageMode.EXPIRED) Action(str(R.string.scramble),Modifier.fillMaxWidth(),true) { race.start() }
        }
        if(race.mode in listOf(StageMode.SCRAMBLING,StageMode.READY,StageMode.INSPECTION)) {
            val faces=remember(race.sequence) { CubeState().apply(race.sequence).faces }
            UnfoldedNet(faces,p,Modifier.width(142.dp).align(Alignment.CenterHorizontally))
        }
        val tps=if(race.duration>0) race.count*1000.0/race.duration else 0.0
        Metrics("PB" to score(times.filterNotNull().minOrNull()),"ao5" to score(trimmed(times,5)),
            "ao12" to score(trimmed(times,12)),"TPS" to decimal(tps))
    }
}
@Composable private fun rememberReplay(row: Solve): Replay? {
    val value by produceState<Replay?>(null,row.id) {
        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Replay(row) }
    }
    if(value==null) LinearProgressIndicator(Modifier.fillMaxWidth())
    return value
}

@Composable private fun ResultActions(s: Session,row: Solve) {
    var confirm by remember(row.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        for(k in listOf(2,-1)) Action(if(k==2) "+2" else "DNF",primary=row.penalty==k) {
            val edited=row.copy(penalty=if(row.penalty==k) 0 else k)
            s.race.penalty=edited.penalty
            s.data.scope.launch { s.data.history.editSolve(edited) }
        }
        Action(str(R.string.hist_delete),tint=ink.bad) { confirm=true }
        Action(str(R.string.replay)+" ›",Modifier.weight(1f)) {
            s.viewedId=row.id
            s.switch(2)
        }
    }
    if(confirm) AppDialog({ confirm=false }) {
        CardBox {
            Label(str(R.string.hist_confirm),size=16,bold=true)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Action(str(R.string.cancel)) { confirm=false }
                Action(str(R.string.hist_delete),primary=true,tint=ink.bad) {
                    confirm=false
                    s.data.scope.launch { s.data.history.removeSolve(row) }
                    s.race.stop()
                }
            }
        }
    }
    val replay=rememberReplay(row) ?: return
    val grouped=replay.phases.groupBy { phase -> phase.name.substringBefore(" · ") }
    if(grouped.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        grouped.forEach { (name,parts) ->
            Column(Modifier.background(ink.second,tileShape).padding(horizontal=10.dp,vertical=6.dp)) {
                val title=if(row.target=="BASIC") str(R.string.beginner_phase).split(" / ")[beginnerNames.indexOf(name)] else name
                Label(title,size=12,color=ink.muted,bold=true)
                Label(seconds(parts.sumOf { it.duration })+"s",size=15,bold=true)
            }
        }
    }
}

@Composable private fun TimerClock(race: Race) {
    val mode=race.mode
    var elapsed by remember(mode) { mutableLongStateOf(0L) }
    LaunchedEffect(mode,race.began) {
        while(mode==StageMode.RUNNING || mode==StageMode.INSPECTION) {
            elapsed=now()-race.began
            if(mode==StageMode.INSPECTION && elapsed>=17000) break
            delay(16)
        }
    }
    val penalty=if(mode==StageMode.INSPECTION) inspectionPenalty(elapsed) else race.penalty
    val warn=when { penalty<0 && mode==StageMode.RUNNING -> "DNF"; penalty>0 -> "+2"; else -> "" }
    val title=when(mode) {
        StageMode.RUNNING -> R.string.running
        StageMode.INSPECTION -> R.string.inspection
        StageMode.EXPIRED -> R.string.inspection
        StageMode.FINISHED -> R.string.success
        else -> R.string.ready
    }
    val value=when(mode) {
        StageMode.RUNNING -> elapsed
        StageMode.INSPECTION -> inspectionClock(elapsed)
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
        Label(str(title)+"  "+warn,size=15,color=tint,bold=true)
        Label(if(penalty<0 && mode!=StageMode.RUNNING) "DNF" else seconds(value),size=56,color=tint,bold=true)
        Label(race.count.toString()+" "+str(R.string.turns),size=12,color=ink.muted)
    }
}

@Composable fun HistoryPanel(s: Session) {
    val all by s.solves.collectAsStateWithLifecycle()
    val filter=s.historyFilter
    var editing by remember { mutableStateOf<Solve?>(null) }
    editing?.let { row -> EditSolve(s,row) { editing=null } }
    val rows=remember(all,filter) { all.filter { filter==null || it.target==filter?.name } }
    val current=all.firstOrNull { it.id==s.viewedId }
    if(current!=null) {
        BackHandler { s.viewedId=null }
        Viewer(s,current) { s.viewedId=null }
        return
    }
    HistoryFiles(s,all)
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Action(str(R.string.all_stages),primary=filter==null) { s.historyFilter=null }
        Target.entries.forEach { target -> Action(target.label(),primary=filter==target) { s.historyFilter=target } }
    }
    if(rows.isEmpty()) {
        CardBox { Label(str(R.string.empty),size=20,bold=true); Label(str(R.string.no_solve),size=14,color=ink.muted) }
        return
    }
    val format=remember { SimpleDateFormat("dd/MM · HH:mm",Locale.getDefault()) }
    val totals=remember(rows) { rows.filter { it.target==rows.first().target }.map { it.total } }
    val recent=totals.filterNotNull().take(20).reversed()
    CardBox {
        Label(str(R.string.trend)+" · "+Target.valueOf(rows.first().target).label(),size=18,bold=true)
        if(recent.isNotEmpty()) Trend(recent)
        Metrics("ao5" to score(trimmed(totals,5)),"ao12" to score(trimmed(totals,12)),
            "ao50" to score(trimmed(totals,50)),"ao100" to score(trimmed(totals,100)))
    }
    var limit by remember { mutableIntStateOf(20) }
    CardBox {
        Label(str(R.string.recent)+"  ·  "+rows.size,size=20,bold=true)
        rows.take(limit).forEach { solve ->
            Row(Modifier.fillMaxWidth().clickable { s.viewedId=solve.id }.padding(vertical=6.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Label(solve.display(),size=18,color=if(solve.penalty==0) ink.text else ink.warn,bold=true)
                    Label(format.format(Date(solve.date))+"  ·  "+Target.valueOf(solve.target).label(),size=12,color=ink.muted)
                }
                Action(str(R.string.hist_edit)) { editing=solve }
                Label(str(R.string.replay)+"  ›",size=14,color=ink.blue,bold=true)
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
        Label("↓ "+seconds(lo)+" s",size=12,color=c.good,bold=true)
        Label("↑ "+seconds(hi)+" s",size=12,color=c.muted)
    }
}
@Composable private fun Viewer(s: Session,solve: Solve,back: ()->Unit) {
    val replay=rememberReplay(solve) ?: return
    var index by androidx.compose.runtime.saveable.rememberSaveable(solve.id) { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableIntStateOf(1) }
    val rates=listOf(.5f,1f,1.5f,2f)
    val end=replay.turns.size
    fun seek(i: Int,animate: Boolean=false) {
        val old=index
        index=i.coerceIn(0,end)
        val move=if(animate && index==old+1) replay.turns[old].move else null
        s.replayPose(replay.pose(replay.at(index)))
        s.displayReplay(Frame(replay.states[index],move,sequence=index.toLong()))
    }
    DisposableEffect(solve) {
        seek(index)
        onDispose { s.displayReplay(null) }
    }
    LaunchedEffect(playing,speed) {
        if(playing) {
            val initial=replay.at(index)
            val started=now()
            while(index<end) {
                val at=initial+((now()-started)*rates[speed]).toLong()
                while(index<end && replay.at(index+1)<=at) seek(index+1,true)
                s.replayPose(replay.pose(at))
                delay(16)
            }
            playing=false
        }
    }
    CardBox {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(solve.display()+"  ·  "+str(R.string.replay),size=20,bold=true,modifier=Modifier.weight(1f))
            Action(str(R.string.back),onClick=back)
        }
        Label(solve.scramble,size=14,color=ink.muted,mono=true)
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
        Label("$index/$end   ·   "+seconds(replay.at(index))+" s   ·   "+(replay.turns.getOrNull(index-1)?.notation ?: "—"),size=15,bold=true)
    }
    CardBox {
        val method=Target.valueOf(solve.target).method
        Label(when(method) { Method.BASIC -> str(R.string.basic); Method.ROUX -> "Roux"; else -> "CFOP" },size=20,bold=true)
        replay.phases.forEach { phase ->
            Column(Modifier.fillMaxWidth().clickable { playing=false; seek(phase.end) },verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    val name=if(method==Method.BASIC) str(R.string.beginner_phase).split(" / ")[beginnerNames.indexOf(phase.name)] else phase.name
                    Label(name,size=15,color=if(phase.end==index) ink.blue else ink.text,bold=true,modifier=Modifier.weight(1f))
                    Label(seconds(phase.duration)+" s   ·   "+phase.moves+" "+str(R.string.turns)+"   ·   "+decimal(phase.tps)+" TPS",size=14)
                }
                Box(Modifier.fillMaxWidth().height(7.dp).background(ink.second,pill)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth((phase.duration.toFloat()/maxOf(1L,solve.duration)).coerceIn(0f,1f)).background(ink.blue,pill))
                }
                Label(str(R.string.pauses)+" "+seconds(phase.pause)+" s    ·    "+str(R.string.rotations)+" "+phase.rotations,size=12,
                    color=if(phase.pause>350) ink.warn else ink.muted)
            }
        }
    }
}

@Composable private fun HistoryFiles(s: Session,rows: List<Solve>) {
    var csv by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val resources=androidx.compose.ui.platform.LocalResources.current
    val resolver=s.data.app.contentResolver
    val save=androidx.activity.compose.rememberLauncherForActivityResult(
        remember(csv) { androidx.activity.result.contract.ActivityResultContracts.CreateDocument(if(csv) "text/csv" else "application/json") }
    ) { uri ->
        if(uri!=null) scope.launch {
            notice=try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val text=SolveFiles.export(rows,csv)
                    checkNotNull(resolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(text) }
                }
                resources.getString(R.string.hist_saved)
            } catch(e: Exception) { resources.getString(R.string.hist_bad) }
        }
    }
    val load=androidx.activity.compose.rememberLauncherForActivityResult(
        remember { androidx.activity.result.contract.ActivityResultContracts.OpenDocument() }
    ) { uri ->
        if(uri!=null) scope.launch {
            notice=try {
                val count=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val imported=SolveFiles.read(checkNotNull(resolver.openInputStream(uri)))
                    val fresh=SolveFiles.newRows(imported,s.data.history.allSolves())
                    if(fresh.isNotEmpty()) s.data.history.importSolves(fresh)
                    fresh.size
                }
                resources.getQuantityString(R.plurals.hist_loaded,count,count)
            } catch(e: Exception) { resources.getString(R.string.hist_bad) }
        }
    }
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) { Segments(listOf("JSON","CSV"),if(csv) 1 else 0) { csv=it==1 } }
        Action(str(R.string.hist_export)) { save.launch(if(csv) "CubeFlow.csv" else "CubeFlow.json") }
        Action(str(R.string.hist_import)) { load.launch(arrayOf("application/json","text/*","application/octet-stream","application/vnd.ms-excel")) }
    }
    if(notice.isNotBlank()) Label(notice,size=14,color=ink.muted)
}

@Composable private fun EditSolve(s: Session,row: Solve,close: ()->Unit) {
    var confirm by remember { mutableStateOf(false) }
    AppDialog(onDismissRequest=close) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Label(row.display(),size=20,bold=true)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                for(k in listOf(2,-1)) Action(if(k==2) "+2" else "DNF",primary=row.penalty==k) {
                    s.data.scope.launch { s.data.history.editSolve(row.copy(penalty=if(row.penalty==k) 0 else k)) }
                    close()
                }
                Action(str(R.string.close)) { close() }
            }
            if(confirm) Label(str(R.string.hist_confirm),size=15,color=ink.bad,bold=true)
            Action(str(R.string.hist_delete),tint=ink.bad,primary=confirm) {
                if(!confirm) confirm=true else {
                    s.data.scope.launch { s.data.history.removeSolve(row) }
                    close()
                }
            }
        }
    }
}
