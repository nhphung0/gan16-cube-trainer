package vn.cubeflow

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import androidx.lifecycle.viewModelScope

class LessonSession(private val s: Session) {
    private val catalog get()=s.catalog
    var options by mutableStateOf(Study())
        private set
    var noShortPath by mutableStateOf(false)
        private set
    var stageDone by mutableStateOf(false)
        private set
    var rotations=emptyList<Move>()
        private set
    internal val trainer get()=engine
    private var slipped by mutableStateOf(false)
    val faceDuringSetup get()=slipped
    private data class Landing(val origin: Quaternion,val grip: Grip,val until: Long)
    private var landing: Landing?=null
    // Only pure setup rotations allow the solver to choose a new front.
    // A slice or a rotation inside an algorithm must preserve the original target.
    internal val setupBottom: Char? get() {
        val t=engine ?: return null
        if(s.virtual || active?.stage!="SETUP" || t.target.any { it.face !in "xyz" }) return null
        return t.held.centers.apply(t.target.drop(t.index)).faces[31]
    }
    val canRoll get()=pendingRotation==Move('x',2) && setupBottom!=null
    val pendingRotation get()=engine?.expected?.takeIf { it.face in "xyz" && !s.virtual }
    fun confirmFlip(roll: Boolean=false) {
        val rotation=pendingRotation ?: return
        if(roll && !canRoll) return
        val held=gripFor('=',rotations+if(roll) Move('z',2) else rotation)
        s.align(held)
        s.gl?.confirmRotation()
        if(setupBottom!=null) land(held,s.live*held.pose.inverse())
        else if(engine?.wrong==true) analyze(grip=held.turns)
        else turn(rotation,s.frame.state,true)
    }
    fun replanGrip()=analyze(grip=s.calibrated.value.grip(),keepBase=false)

    internal fun land(held: Grip,origin: Quaternion) {
        val t=engine ?: return
        val next=t.next ?: return
        val exact=t.index==t.target.lastIndex && t.held.centers.turn(next)==held.centers
        if(exact && !slipped) turn(next,s.frame.state,true)
        else analyze(grip=held.turns)
        // Allow the last part of a flip (including a change of front) to arrive
        // in a different notification than the first sample inside tolerance.
        landing=Landing(origin,held,now()+550)
    }
    private fun recentLanding(): Landing? {
        if((landing?.until ?: 0)<now()) landing=null
        return landing
    }
    internal fun settle(live: Quaternion) {
        val last=recentLanding() ?: return
        val actual=allGrips.firstOrNull {
            it.bottom==last.grip.bottom && it!=last.grip && live.similarity(last.origin*it.pose)>.94f
        } ?: return
        analyze(grip=actual.turns)
        landing=last.copy(grip=actual)
    }
    fun configure(p: Study) {
        changed=true
        options=p
        s.data.edit { it.copy(study=p) }
        if(open) analyze() else if(s.tab==0) s.selectDrill()
    }
    var enabled by mutableStateOf(true)
        private set
    var methods by mutableStateOf(listOf(Method.BASIC))
        private set
    val method get()=methods.first()
    var plan by mutableStateOf(emptyList<LessonStep>())
        private set
    var index by mutableIntStateOf(0)
        private set
    var busy by mutableStateOf(false)
        private set
    var invalid by mutableStateOf(false)
        private set
    val active get()=plan.getOrNull(index)
    val complete get()=plan.isNotEmpty() && index==plan.size
    private var work: Job?=null
    private var engine: AlgorithmTrainerEngine?=null
    private var changed=false
    private var initial=CubeState()
    private val open get()=enabled && s.tab==0
    fun restore(saved: List<String>,prefs: Study) {
        if(changed) return
        options=prefs
        val savedMethods=saved.mapNotNull { n -> Method.entries.find { it.name==n } }.distinct()
        if(savedMethods.isNotEmpty()) methods=savedMethods
    }
    fun choose(choices: List<Method>,custom: Study?=null) {
        require(choices.isNotEmpty())
        val previous=method
        changed=true
        methods=choices.distinct()
        if(method!=previous) options=options.copy(stage="ALL",oll=0,pll=0)
        if(custom!=null) options=custom
        val prefs=options
        val keys=methods.map { it.name }
        s.data.edit { it.copy(methods=keys,study=prefs) }
        if(open) analyze() else if(s.tab==0) s.selectDrill()
    }
    fun mode(on: Boolean) {
        if(on==enabled) return
        s.releaseGuide()
        enabled=on
        if(on) analyze() else s.selectDrill()
    }
    fun clear() {
        work?.cancel()
        work=null
        invalid=false
        noShortPath=false
        stageDone=false
        rotations=emptyList()
        slipped=false
        landing=null
        busy=false
        plan=emptyList()
        index=0
        engine=null
    }
    fun shuffle() {
        if(!s.virtual) return
        s.show(if(s.data.settings.value.randomState) randomState() else CubeState().apply(scramble(24)))
        analyze(isolate=true)
    }
    fun analyze(wait: Long=0,optimal: Boolean=false,isolate: Boolean=false,
                grip: List<Move>?=null,keepBase: Boolean=true) {
        if(!open) return
        s.releaseGuide()
        if(!s.virtual && (!s.ble.synced.value || s.ble.connectionState.value!=ConnectionState.CONNECTED)) return
        val state=s.frame.state
        if(state.isSolved()) return
        val vi=s.data.settings.value.language=="vi"
        val physical=!s.virtual
        val selected=method
        val study=if(keepBase) options else options.copy(base='=',cross=if(options.cross==1) 2 else options.cross)
        busy=true
        work=s.viewModelScope.launch {
            delay(wait)
            try {
                // The first gyro sample often follows the initial six-face snapshot.
                val gyro=physical && s.ble.gyroActive.value
                val holding=when {
                    grip!=null -> grip
                    gyro -> s.calibrated.value.grip()
                    else -> emptyList()
                }
                val result=withContext(Dispatchers.Default) {
                    catalog.plan(state.apply(holding),selected,vi,physical,study,gyro,optimal)
                }
                ensureActive()
                if(!open || s.frame.state!=state) return@launch
                val strip=isolate && study.stage!="ALL" && result.firstOrNull()?.stage=="SETUP"
                initial=if(strip) state.apply(result.first().turns) else state
                plan=if(strip) result.drop(1) else result
                stageDone=plan.isEmpty()
                rotations=holding
                begin(0,initial,null)
            } catch(e: NoShortPath) {
                noShortPath=true
            } catch(e: CancellationException) {
                throw e
            } catch(e: Exception) {
                invalid=true
                android.util.Log.w("Lesson","Could not plan this cube",e)
            } finally {
                if(isActive) busy=false
            }
        }
    }
    private fun begin(i: Int,state: CubeState,animated: Move?) {
        s.captureAnchor()
        index=i
        val previous=engine
        engine=active?.let { step -> AlgorithmTrainerEngine(step.turns,!s.virtual).also { t ->
            if(previous!=null && !s.virtual) t.inheritReference(previous)
            else if(!s.virtual) t.setGrip(rotations)
        } }
        update(state,animated)
    }
    private fun update(state: CubeState,animated: Move?) {
        val g=engine?.guide()
        s.guide=g
        s.show(state,animated,g?.hint?.let { engine?.renderHint(it) },g?.wrong==true,
            active?.focus.orEmpty(),label=g?.hint)
    }
    fun preview(step: LessonStep)=step.previewFaces
    fun restart(i: Int) {
        if(!s.virtual || i !in plan.indices) return
        val state=plan.take(i).fold(initial) { c,step -> c.apply(step.turns) }
        begin(i,state,null)
    }
    fun turn(move: Move,next: CubeState,rotation: Boolean=false) {
        val t=engine
        if(!rotation && !s.virtual && setupBottom!=null) {
            // A real layer turn changes the stickers, never the gyro target.
            // Wait for the flip and solve the new state instead of demanding an undo.
            slipped=true
            update(next,move)
            return
        }
        val last=recentLanding()
        if(t==null) {
            s.show(next,move)
            analyze(650,grip=last?.grip?.turns)
            landing=last
            return
        }
        val logical=if(s.virtual || rotation) move else t.fromPhysical(move)
        if(!rotation && last!=null) {
            landing=null
            val wanted=t.expected
            if(logical.face in "LR" && logical!=wanted && !(wanted?.q==2 && logical.face==wanted.face)) {
                s.show(next,move)
                analyze(250,grip=last.grip.turns)
                landing=last
                return
            }
        }
        val before=t.index
        s.feedback(t.input(logical))
        if(t.index!=before) s.captureAnchor()
        if(rotation) rotations=rotations+move
        val animation=move.takeUnless { rotation }
        if(t.done) {
            if(next.apply(rotations).centered()==active?.finish) begin(index+1,next,animation)
            else {
                s.show(next,move)
                analyze(300)
            }
        } else if(next.isSolved() && !t.wrong && pendingRotation==null) {
            begin(plan.size,next,move)
        } else update(next,animation)
    }
}
