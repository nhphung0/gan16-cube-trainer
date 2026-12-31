package vn.cubeflow

import android.app.Application
import android.media.*
import android.os.*
import android.view.HapticFeedbackConstants
import androidx.compose.runtime.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

fun now()=SystemClock.elapsedRealtime()
class Session(app: Application): AndroidViewModel(app) {
    val data=(app as CubeApp).container
    val library=json.decodeFromString<List<Algorithm>>(app.assets.open("algorithms.json").bufferedReader().use { it.readText() })
    val catalog by lazy { LessonCatalog(library) }
    fun drillSet()=library.filtered(lessons.method,lessons.options)
    fun captureAnchor() { anchor=live }
    fun selectDrill() {
        releaseGuide()
        weak.clear()
        val pool=drillSet()
        algorithm=pool.firstOrNull { it.id==algorithm.id } ?: pool.first()
        if(virtual) practice(algorithm)
    }
    val mastery=data.history.mastery().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    val solves=data.history.solves().stateIn(viewModelScope,SharingStarted.Eagerly,emptyList())
    val race=Race(this,viewModelScope)
    var replayFrame by mutableStateOf<Frame?>(null)
    var requestedUpdate=false
    var tab by mutableIntStateOf(0)
        private set
    var frame by mutableStateOf(Frame(CubeState()))
    var live=Quaternion()
    var gl: CubeGLSurfaceView? = null
    var source by mutableStateOf<SmartCubeConnection>(data.mock)
    val virtual get() = source===data.mock
    private var streams: Job?=null
    val ble=GanBleCubeConnection(data)
    var bluetoothOpen by mutableStateOf(false)
    private var uCount=0
    private var lastU=0L
    private var requested=false
    private val tone by lazy { runCatching { ToneGenerator(AudioManager.STREAM_MUSIC,32) }.getOrNull() }
    var algorithm by mutableStateOf(library[1])
    var level by mutableIntStateOf(0)
    var guide by mutableStateOf<Guidance?>(null)
    private var engine: AlgorithmTrainerEngine?=null
    var result by mutableStateOf<DrillResult?>(null)
    private var start=0L
    private var first=0L
    private var peek: Job?=null
    private var setup=false
    private var anchor=Quaternion()
    private var weak=ArrayDeque<Algorithm>()
    var interrupted by mutableStateOf(false)
    val lessons=LessonSession(this)
    init {
        attach(data.mock)
        viewModelScope.launch {
            val saved=data.read()
            lessons.restore(saved.methods,saved.study)
            val mac=saved.mac
            if(mac.isNotEmpty() && !requested && app.permitted()) scan(mac)
        }
    }
    fun scan(mac: String="") {
        requested=true
        releaseGuide()
        race.stop()
        attach(ble)
        show(CubeState())
        ble.scan(mac)
    }
    fun simulate() {
        requested=true
        ble.disconnect()
        data.edit { it.copy(mac="",offset=Quaternion()) }
        race.stop()
        attach(data.mock)
        reset()
        if(tab==0 && !lessons.enabled) practice(algorithm)
        if(tab==1) race.start()
    }
    override fun onCleared() { ble.disconnect(); tone?.release() }
    private fun attach(connection: SmartCubeConnection) {
        streams?.cancel()
        source=connection
        live=Quaternion()
        gl?.gyro(live)
        streams=viewModelScope.launch {
            launch { connection.moves.collect(::accept) }
            if(connection===ble) launch {
                connection.synced.collect { ready ->
                    if(lessons.enabled && tab==0) {
                        if(ready && lessons.active==null) lessons.analyze(400)
                        if(!ready) releaseGuide()
                    }
                }
            }
            if(connection===ble) launch {
                connection.connectionState.collect { state ->
                    if(state!=ConnectionState.CONNECTED && !virtual) {
                        if(tab==1 && race.mode !in listOf(StageMode.IDLE,StageMode.FINISHED)) race.stop(true)
                        if(engine!=null) { interrupted=true; releaseGuide() }
                    }
                }
            }
            launch { connection.facelets.collect { faces ->
                if(faces!=frame.state.faces) {
                    if(tab==1) race.stop(true)
                    interrupted=engine!=null && engine?.done==false
                    releaseGuide()
                    show(CubeState(faces))
                    lessons.analyze(400)
                }
            } }
            launch { connection.gyro.collect { q ->
                live=q
                if(replayFrame==null) gl?.gyro(q)
                race.sample(q)
                if(!virtual && tab==0) gyroStep(q)
            } }
        }
    }
    private fun gyroStep(q: Quaternion) {
        if(ble.connectionState.value!=ConnectionState.CONNECTED) return
        val next=(if(lessons.enabled) lessons.expectedRotation else engine?.next) ?: return
        if(next.face !in "xyz") return
        val basis=data.settings.value.offset
        val goal=basis.inverse()*Quaternion.angle(next.axis,-90f*next.q)*basis*anchor
        if(q.similarity(goal)>.976f) {
            anchor=goal
            if(lessons.enabled) lessons.turn(next,frame.state,true) else train(next,frame.state,null)
        }
    }
    fun show(state: CubeState, move: Move?=null, hint: Move?=null, wrong: Boolean=false,focus: Set<String> = emptySet()) {
        frame=Frame(state,move,hint,wrong,frame.sequence+1,focus)
    }
    fun beep(wrong: Boolean=false) {
        if(data.settings.value.sound) tone?.startTone(if(wrong) ToneGenerator.TONE_PROP_NACK else ToneGenerator.TONE_PROP_BEEP,100)
    }
    fun feedback(ok: Boolean) {
        if(!ok) beep(true)
        if(!data.settings.value.vibration) return
        if(ok) gl?.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        else data.app.getSystemService(android.os.Vibrator::class.java)?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0,32,46,32),-1))
    }
    private fun accept(e: CubeMoveEvent) {
        uCount=if(e.move==Move('U')) (if(e.time-lastU in 0..1000) uCount+1 else 1) else 0
        lastU=e.time
        if(uCount==4) { calibrate(); uCount=0 }
        val next=frame.state.turn(e.move)
        if(tab==0 && lessons.enabled) lessons.turn(e.move,next)
        else if(tab==0 && engine?.done==false) train(engine!!.fromPhysical(e.move),next,e.move)
        else if(tab==1) race.turn(e,next)
        else show(next,e.move)
    }
    fun calibrate() {
        if(!virtual && !ble.gyroActive.value) return
        anchor=live
        val ref=live.inverse()
        data.edit { it.copy(offset=ref) }
    }
    fun reset() {
        releaseGuide()
        if(virtual) show(CubeState()) else ble.syncSolved()
    }
    internal fun releaseGuide() {
        lessons.clear()
        peek?.cancel()
        guide=null
        engine=null
        result=null
        frame=frame.copy(hint=null,wrong=false,focus=emptySet())
    }
    fun switch(i: Int) {
        if(i==tab) return
        releaseGuide()
        race.stop()
        replayFrame=null
        gl?.gyro(live)
        tab=i
        if(i==1) race.start(when(lessons.method) { Method.BASIC -> Target.BASIC; Method.ROUX -> Target.ROUX; else -> Target.FULL })
        if(i==0) {
            if(lessons.enabled) lessons.analyze() else selectDrill()
        }
    }
    fun weakDrill() {
        weak=ArrayDeque(weakCases(drillSet(),mastery.value,System.currentTimeMillis()))
        practice(weak.removeFirst(),true)
    }
    fun nextCase() {
        if(weak.isNotEmpty()) practice(weak.removeFirst(),true)
        else { val pool=drillSet(); practice(pool[(pool.indexOf(algorithm)+1)%pool.size]) }
    }
    fun practice(a: Algorithm,queued: Boolean=false) {
        releaseGuide()
        if(!virtual && ble.connectionState.value!=ConnectionState.CONNECTED) {
            bluetoothOpen=true
            return
        }
        if(!queued) weak.clear()
        algorithm=a
        interrupted=false
        setup=!virtual && frame.state.isSolved()
        anchor=live
        val initial=if(virtual) CubeState().apply(moves(a.setupMoves)) else frame.state
        engine=AlgorithmTrainerEngine(moves(if(setup) a.setupMoves else a.moves),!virtual)
        start=now()
        first=0
        prompt(initial,null)
    }
    private fun prompt(state: CubeState,move: Move?) {
        val t=engine ?: return
        peek?.cancel()
        fun display(visible: Boolean,animate: Move?) {
            val g=t.guide(visible,setup)
            guide=g
            show(state,animate,g.hint?.let(t::toPhysical),g.wrong,algorithm.maskPieces())
        }
        display(level==0 || setup,move)
        if(level==1 && !setup && !t.wrong) peek=viewModelScope.launch {
            delay(2000)
            display(true,null)
        }
    }
    private fun train(move: Move,state: CubeState,animated: Move?) {
        val t=engine ?: return
        if(first==0L) first=now()
        feedback(t.input(move))
        if(t.done && setup) {
            setup=false
            // Carry the new reference frame through a physical setup containing rotations.
            val drill=AlgorithmTrainerEngine(moves(algorithm.moves),true)
            drill.inheritReference(t)
            engine=drill
            first=0
            start=now()
        } else if(t.done) {
            peek?.cancel()
            guide=null
            val r=DrillResult(first-start,now()-first,t.correct,t.mistakes)
            result=r
            val id=algorithm.id
            val old=mastery.value.find { it.id==id } ?: Mastery(id)
            val grade=when { t.mistakes>0 -> 2; r.recognition>3500 -> 3; r.tps<2 -> 4; else -> 5 }
            viewModelScope.launch {
                data.history.update(old.review(grade,System.currentTimeMillis(),r.recognition+r.execution,r.errors))
            }
            show(state,animated)
            return
        }
        prompt(state,animated)
    }
}
