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
    fun captureAnchor() = sensor.capture()
    private var sensor=GyroReference()
    val live get()=sensor.live
    val liveOffset get()=sensor.offset
    private var rawPose=Quaternion()
    private var axes=0
    val calibrated=MutableStateFlow(Quaternion())
    private fun publishPose(save: Boolean) {
        val offset=liveOffset
        calibrated.value=live.roomPose(offset)
        gl?.gyro(live,offset)
        if(save) data.edit { it.copy(offset=offset) }
    }
    fun changeAxes(flags: Int) {
        axes=flags
        data.edit { it.copy(gyroAxes=flags) }
        sensor.sample(rawPose.axes(flags))
        calibrate()
    }
    private fun resetPose() {
        sensor=GyroReference()
        rawPose=Quaternion()
        uCount=0
        publishPose(false)
    }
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
        private set
    private var playback=Quaternion()
    fun replayPose(q: Quaternion) {
        playback=q
        gl?.replayPose(q)
    }
    fun displayReplay(next: Frame?) {
        replayFrame=next
        gl?.enqueue(next ?: frame,next!=null)
    }
    fun bind(surface: CubeGLSurfaceView) {
        gl=surface
        surface.gyro(live,liveOffset)
        surface.replayPose(playback)
        surface.enqueue(replayFrame ?: frame,replayFrame!=null)
    }
    var requestedUpdate=false
    var tab by mutableIntStateOf(0)
        private set
    var frame by mutableStateOf(Frame(CubeState()))
    private var surface=java.lang.ref.WeakReference<CubeGLSurfaceView>(null)
    var gl: CubeGLSurfaceView?
        get()=surface.get()
        set(value) { surface=java.lang.ref.WeakReference(value) }
    var padExpanded by mutableStateOf(false)
    var padGroup by mutableIntStateOf(0)
    var viewedId by mutableStateOf<Long?>(null)
    var historyFilter by mutableStateOf<Target?>(null)
    internal var drillGrip by mutableStateOf(gripFor('U'))
        private set
    internal fun selectedGrip(): Grip {
        val current=when {
            !virtual && ble.gyroActive.value -> calibrated.value.grip()
            virtual && lessons.options.base=='=' -> allGrips.first { grip ->
                FACES.indices.all { grip.centers.faces[9*it+4]==frame.state.faces[9*it+4] }
            }.turns
            else -> emptyList()
        }
        return gripFor(lessons.options.base,current)
    }
    private val currentTrainer get()=if(lessons.enabled) lessons.trainer else engine
    internal val held get()=currentTrainer?.held
    internal val oppositeAxis get()=currentTrainer?.oppositeAxis
    internal fun align(held: Grip) {
        sensor.align(held.pose)
        publishPose(false)
    }
    fun syncOppositeGrip() {
        val t=currentTrainer ?: return
        val axis=t.oppositeAxis ?: return
        val adjusted=gripFor('=',t.held.turns+Move(axis,2))
        align(adjusted)
        if(lessons.enabled) {
            lessons.analyze(grip=adjusted.turns)
        } else {
            // Reinterpret the one outstanding turn in the corrected frame.
            // Its physical stickers have already been updated by accept().
            val physical=t.toPhysical(t.undoStack.removeFirst().inverse())
            t.setGrip(adjusted.turns)
            train(t.fromPhysical(physical),frame.state,null)
        }
    }
    val drillRotation get()=engine?.next?.takeIf { !virtual && it.face in "xyz" }
    fun confirmDrillRotation() {
        val m=drillRotation ?: return
        align(gripFor('=',requireNotNull(engine).held.turns+m))
        gl?.confirmRotation()
        train(m,frame.state,null)
    }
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
        resetPose()
        axes=if(virtual) 0 else data.settings.value.gyroAxes
        streams=viewModelScope.launch {
            launch { connection.moves.collect(::accept) }
            if(connection===ble) launch {
                connection.synced.collect { ready ->
                    if(ready && lessons.enabled && tab==0 && lessons.active==null) lessons.analyze(400)
                }
            }
            if(connection===ble) launch {
                connection.connectionState.collect { state ->
                    if(state!=ConnectionState.CONNECTED && !virtual) {
                        resetPose()
                        if(tab==1 && race.mode !in listOf(StageMode.IDLE,StageMode.FINISHED)) race.stop(true)
                        if(engine!=null || lessons.active!=null || lessons.busy) {
                            interrupted=engine!=null
                            releaseGuide()
                        }
                    }
                }
            }
            launch { connection.facelets.collect { faces ->
                if(faces==frame.state.faces) return@collect
                // BLE publishes only confirmed snapshots. Recover a single lost MOVE
                // through the lesson engine, without inventing a timed race sample.
                val missing=frame.state.singleTurnTo(faces)
                val state=CubeState(faces)
                if(tab==0 && missing!=null && guide!=null) {
                    if(lessons.enabled) lessons.turn(missing,state)
                    else engine?.let { train(it.fromPhysical(missing),state,missing) }
                } else {
                    if(tab==1) race.stop(true)
                    interrupted=engine?.done==false
                    releaseGuide()
                    show(state,missing)
                    lessons.analyze(400)
                }
            } }
            launch { connection.gyro.collect { raw ->
                rawPose=raw
                val first=sensor.sample(raw.axes(axes))
                publishPose(first && !virtual)
                race.sample(live)
                if(!virtual && tab==0 && !first) gyroStep()
            } }
        }
    }
    private fun gyroStep() {
        if(ble.connectionState.value!=ConnectionState.CONNECTED) return
        if(lessons.enabled) lessons.settle(live)
        val t=currentTrainer ?: return
        val next=t.next ?: return
        if(next.face !in "xyz") return
        val held=t.held
        val bottom=if(lessons.enabled) lessons.setupBottom else null
        if(bottom!=null && bottom!=held.bottom) {
            val actual=sensor.matchingSetupGrip(held,bottom)
            if(actual!=null) {
                gl?.confirmRotation()
                lessons.land(actual,sensor.anchor*held.pose.inverse())
                return
            }
        }
        if(sensor.gyroStep(next,held.pose)) {
            gl?.confirmRotation()
            if(lessons.enabled) lessons.turn(next,frame.state,true) else train(next,frame.state,null)
        }
    }
    fun show(state: CubeState, move: Move?=null, hint: Move?=null, wrong: Boolean=false,
             focus: Set<String> = emptySet(),label: Move?=hint) {
        frame=Frame(state,move,hint,wrong,frame.sequence+1,focus,label)
        if(replayFrame==null) gl?.enqueue(frame)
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
        uCount=if(data.settings.value.centerFourU && e.move==Move('U')) (if(e.time-lastU in 0..1000) uCount+1 else 1) else 0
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
        sensor.center()
        publishPose(true)
        if(!virtual && lessons.enabled && tab==0) lessons.analyze()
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
        show(frame.state)
    }
    fun switch(i: Int) {
        if(i==tab) return
        releaseGuide()
        race.stop()
        displayReplay(null)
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
        captureAnchor()
        drillGrip=selectedGrip()
        val initial=if(virtual) a.preview(drillGrip) else frame.state
        engine=AlgorithmTrainerEngine(if(setup) a.setup() else moves(a.moves),!virtual).also {
            if(!virtual) it.setGrip(drillGrip.turns)
        }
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
            show(state,animate,g.hint?.let(t::renderHint),g.wrong,algorithm.maskPieces(drillGrip.centers),label=g.hint)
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
        val index=t.index
        feedback(t.input(move))
        if(t.index!=index) captureAnchor()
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
            val r=t.result(start,first,now())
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
