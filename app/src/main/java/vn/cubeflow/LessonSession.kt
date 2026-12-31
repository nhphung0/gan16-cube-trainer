package vn.cubeflow

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import androidx.lifecycle.viewModelScope

class LessonSession(private val s: Session) {
    private val catalog by lazy { LessonCatalog(s.library) }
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
    fun restore(saved: List<String>) {
        if(changed) return
        val savedMethods=saved.mapNotNull { n -> Method.entries.find { it.name==n } }.distinct()
        if(savedMethods.isNotEmpty()) methods=savedMethods
    }
    fun choose(choices: List<Method>) {
        require(choices.isNotEmpty())
        changed=true
        methods=choices.distinct()
        val keys=methods.map { it.name }
        s.data.edit { it.copy(methods=keys) }
        analyze()
    }
    fun mode(on: Boolean) {
        if(on==enabled) return
        s.releaseGuide()
        enabled=on
        if(on) analyze() else if(s.virtual) s.practice(s.algorithm)
    }
    fun clear() {
        work?.cancel()
        work=null
        invalid=false
        busy=false
        plan=emptyList()
        index=0
        engine=null
    }
    fun shuffle() {
        if(!s.virtual) return
        s.show(CubeState().apply(scramble(24)))
        analyze()
    }
    fun analyze(wait: Long=0) {
        if(!open) return
        s.releaseGuide()
        if(!s.virtual && (!s.ble.synced.value || s.ble.connectionState.value!=ConnectionState.CONNECTED)) return
        val state=s.frame.state
        if(state.isSolved()) return
        val vi=s.data.settings.value.language=="vi"
        val physical=!s.virtual
        val selected=method
        busy=true
        work=s.viewModelScope.launch {
            delay(wait)
            try {
                val result=withContext(Dispatchers.Default) { catalog.plan(state,selected,vi,physical) }
                ensureActive()
                if(!open || s.frame.state!=state) return@launch
                initial=state
                plan=result
                begin(0,state,null)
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
        index=i
        engine=active?.let { AlgorithmTrainerEngine(it.turns) }
        update(state,animated)
    }
    private fun update(state: CubeState,animated: Move?) {
        val g=engine?.guide()
        s.guide=g
        s.show(state,animated,g?.hint,g?.wrong==true)
    }
    fun preview(step: LessonStep): String = step.start.faces.map {
        initial.faces[FACES.indexOf(it)*9+4]
    }.joinToString("")
    fun restart(i: Int) {
        if(!s.virtual || i !in plan.indices) return
        val state=plan.take(i).fold(initial) { c,step -> c.apply(step.turns) }
        begin(i,state,null)
    }
    fun turn(move: Move,next: CubeState) {
        val t=engine
        if(t==null) {
            s.show(next,move)
            analyze(650)
            return
        }
        s.feedback(t.input(move))
        if(t.done) {
            if(next.centered()==active?.finish) begin(index+1,next,move)
            else {
                s.show(next,move)
                analyze(300)
            }
        } else if(next.isSolved()) {
            begin(plan.size,next,move)
        } else update(next,move)
    }
}
