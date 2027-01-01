package vn.cubeflow

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import kotlinx.serialization.encodeToString

enum class StageMode { IDLE, GENERATING, SCRAMBLING, READY, INSPECTION, RUNNING, FINISHED, RESYNC }
class Race(private val s: Session,private val scope: CoroutineScope) {
    var target by mutableStateOf(Target.FULL)
        private set
    var mode by mutableStateOf(StageMode.IDLE)
        private set
    var guide by mutableStateOf<Guidance?>(null)
    var began by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var penalty by mutableIntStateOf(0)
    var count by mutableIntStateOf(0)
    var sequence by mutableStateOf(emptyList<Move>())
    private var engine: AlgorithmTrainerEngine?=null
    private val turns=mutableListOf<TimedMove>()
    private val trajectory=mutableListOf<Sample>()
    private var alerts: Job?=null
    private var generation: Job?=null
    fun stop(interrupted: Boolean=false) {
        generation?.cancel()
        alerts?.cancel()
        guide=null
        mode=if(interrupted) StageMode.RESYNC else StageMode.IDLE
        engine=null
    }
    fun start(kind: Target=target) {
        stop()
        target=kind
        if(!s.virtual && (!s.frame.state.isSolved() || s.ble.connectionState.value!=ConnectionState.CONNECTED)) return
        val uniform=s.data.settings.value.randomState && kind in listOf(Target.FULL,Target.ROUX,Target.BASIC,Target.CROSS,Target.FB)
        mode=StageMode.GENERATING
        s.show(CubeState())
        generation=scope.launch {
            val seq=withContext(Dispatchers.Default) {
                var candidate: List<Move>
                do {
                    ensureActive()
                    candidate=if(uniform) s.catalog.randomScramble() else generate(kind,s.library)
                } while(kind.finished(CubeState().apply(candidate)))
                candidate
            }
            begin(seq)
        }
    }
    private fun begin(seq: List<Move>) {
        sequence=seq
        engine=AlgorithmTrainerEngine(sequence)
        guide=engine!!.guide()
        mode=StageMode.SCRAMBLING
        turns.clear()
        trajectory.clear()
        duration=0
        count=0
        penalty=0
        s.show(CubeState(),hint=guide!!.hint)
    }
    private fun ready() {
        began=now()
        if(!s.data.settings.value.inspection) { mode=StageMode.READY; return }
        mode=StageMode.INSPECTION
        alerts=scope.launch {
            delay(8000)
            s.beep()
            delay(4000)
            s.beep()
        }
    }
    fun sample(q: Quaternion) {
        if(mode!=StageMode.RUNNING) return
        val ms=now()-began
        if(trajectory.isEmpty() || ms-trajectory.last().at>=32) trajectory+=Sample(ms,q.roomPose(s.liveOffset))
    }
    fun turn(e: CubeMoveEvent,state: CubeState) {
        if(mode==StageMode.GENERATING) {
            s.show(state,e.move)
            stop(true)
            return
        }
        if(mode==StageMode.SCRAMBLING) {
            val t=engine!!
            s.feedback(t.input(e.move))
            guide=if(t.done) null else t.guide()
            s.show(state,e.move,t.next,t.wrong)
            if(t.done) ready()
            return
        }
        s.show(state,e.move)
        if(mode==StageMode.INSPECTION || mode==StageMode.READY) {
            alerts?.cancel()
            if(mode==StageMode.INSPECTION) penalty=inspectionPenalty(now()-began)
            began=now()
            mode=StageMode.RUNNING
            trajectory+=Sample(0,s.live.roomPose(s.liveOffset))
        }
        if(mode!=StageMode.RUNNING) return
        if(turns.isNotEmpty() && e.time<turns.last().stamp) return stop(true)
        turns+=TimedMove(e.move.toString(),e.time,e.moveCnt)
        count=turns.size
        duration=e.time-turns.first().stamp
        if(target.finished(state)) {
            mode=StageMode.FINISHED
            s.feedback(true)
            val solve=Solve(date=System.currentTimeMillis(),scramble=sequence.joinToString(" "),duration=duration,
                penalty=penalty,turns=json.encodeToString(turns.toList()),gyro=json.encodeToString(trajectory.toList()),
                target=target.name)
            s.data.scope.launch { s.data.history.save(solve) }
        }
    }
}
