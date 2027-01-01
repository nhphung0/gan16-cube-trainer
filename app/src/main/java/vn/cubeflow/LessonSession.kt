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
    val expectedRotation get()=engine?.next?.takeIf { it.face in "xyz" }
    val pendingRotation get()=engine?.expected?.takeIf { it.face in "xyz" && !s.virtual }
    fun confirmFlip() {
        val rotation=pendingRotation ?: return
        s.captureAnchor()
        s.gl?.confirmRotation()
        // A slipped face is still part of the real cube. Rebuild from its actual stickers.
        if(engine?.wrong==true) analyze(grip=rotations+rotation)
        else turn(rotation,s.frame.state,true)
    }
    fun replanGrip()=analyze(grip=s.calibrated.value.grip())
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
    fun analyze(wait: Long=0,optimal: Boolean=false,isolate: Boolean=false,grip: List<Move>?=null) {
        if(!open) return
        s.releaseGuide()
        if(!s.virtual && (!s.ble.synced.value || s.ble.connectionState.value!=ConnectionState.CONNECTED)) return
        val state=s.frame.state
        if(state.isSolved()) return
        val vi=s.data.settings.value.language=="vi"
        val physical=!s.virtual
        val selected=method
        val study=if(grip==null) options else options.copy(base='=',cross=if(options.cross==1) 2 else options.cross)
        busy=true
        work=s.viewModelScope.launch {
            delay(wait)
            try {
                // The first gyro sample often follows the initial six-face snapshot.
                val gyro=physical && s.ble.gyroActive.value
                val holding=when {
                    grip!=null -> grip
                    gyro && study.base=='=' -> s.calibrated.value.grip()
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
        s.show(state,animated,g?.hint?.let { engine?.toPhysical(it) },g?.wrong==true,active?.focus.orEmpty())
    }
    fun preview(step: LessonStep)=step.previewFaces
    fun restart(i: Int) {
        if(!s.virtual || i !in plan.indices) return
        val state=plan.take(i).fold(initial) { c,step -> c.apply(step.turns) }
        begin(i,state,null)
    }
    fun turn(move: Move,next: CubeState,rotation: Boolean=false) {
        val t=engine
        if(t==null) {
            s.show(next,move)
            analyze(650)
            return
        }
        val logical=if(s.virtual || rotation) move else t.fromPhysical(move)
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
