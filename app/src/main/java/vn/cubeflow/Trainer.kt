package vn.cubeflow

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
data class Algorithm(val id: String, val category: String, val name: String, val english: String,
    val moves: String,val triggers: List<String>,val setupMoves: String,val tip: String,val tipEn: String,val alts: List<String> = emptyList())

// Smart cubes report only the six outer faces. Whole-cube components come from the gyro.
fun Move.components(): List<Move> {
    val base=when(face) {
        'r' -> "L x"
        'l' -> "R x'"
        'u' -> "D y"
        'd' -> "U y'"
        'f' -> "B z"
        'b' -> "F z'"
        'M' -> "R L' x'"
        'E' -> "U D' y'"
        'S' -> "F' B z"
        else -> return listOf(this)
    }
    return moves(base).map { it.copy(q=(q*it.q)%4) }
}
class AlgorithmTrainerEngine(val target: List<Move>,private val hardware: Boolean=false) {
    var index=0
        private set
    private fun components()=when {
        index>=target.size -> emptyList()
        hardware -> target[index].components()
        else -> listOf(target[index])
    }.toMutableList()
    private var pending=components()
    private val halves=mutableSetOf<Char>()
    var mistakes=0
        private set
    val correct get()=index
    val undoStack=ArrayDeque<Move>()
    val done get() = index==target.size
    val wrong get() = undoStack.isNotEmpty()
    val half get() = expected?.face?.let { it in halves }==true
    val expected get() = pending.firstOrNull()
    val next get() = undoStack.firstOrNull() ?: expected
    // Track the center colors in the new notation frame after a gyro rotation.
    private var reference=CubeState()
    internal val held get()=allGrips.first { it.centers==reference }
    internal val oppositeAxis: Char? get() {
        if(!hardware || undoStack.size!=1 || half || pending.size!=1) return null
        val want=expected?.face ?: return null
        val got=undoStack.first().face
        if(want !in FACES || got !in FACES || kotlin.math.abs(FACES.indexOf(want)-FACES.indexOf(got))!=3) return null
        return if(want in "UD") 'x' else 'y'
    }
    fun setGrip(rotations: List<Move>) { reference=CubeState().apply(rotations) }
    fun inheritReference(previous: AlgorithmTrainerEngine) { reference=previous.reference }
    fun toPhysical(m: Move): Move = if(m.face in FACES)
        m.copy(face=reference.faces[FACES.indexOf(m.face)*9+4]) else m
    fun fromPhysical(m: Move): Move = if(m.face in FACES)
        m.copy(face=FACES.first { toPhysical(Move(it)).face==m.face }) else m

    // The renderer is attached to physical stickers, including its orbit arrows.
    // Keep the displayed notation in the hand frame even when the axis is reversed.
    internal fun renderHint(m: Move): Move {
        if(m.face !in "xyz") return toPhysical(m)
        val positive="RUF"["xyz".indexOf(m.face)]
        val face=toPhysical(Move(positive)).face
        val axis="yxz"[FACES.indexOf(face)%3]
        return Move(axis,if(face in "LDB") 4-m.q else m.q)
    }
    fun input(move: Move): Boolean {
        if(done) return false
        // Both outer turns of a slice commute. Track each half turn independently
        // for GANs reporting R L R L as four quarter turns. Gyro always comes last.
        val commuting=hardware && target[index].face in "MES" && pending.size==3
        val slot=if(commuting && pending[1].face==move.face) 1 else 0
        val want=pending[slot]
        if(!wrong && want.face in halves && move==want.inverse()) {
            pending[slot]=Move(want.face,2)
            halves-=want.face
            mistakes++
            return false
        }
        if(wrong || (move!=want && !(want.q==2 && move.face==want.face))) {
            val top=undoStack.firstOrNull()
            val recovering=top!=null && move.face==top.face && (move==top || top.q==2)
            val count=if(top?.face==move.face) undoStack.removeFirst().q else 0
            val remaining=(count+4-move.q)%4
            if(remaining!=0) undoStack.addFirst(Move(move.face,remaining))
            if(!recovering) mistakes++
            return recovering
        }
        if(hardware && move.face in "xyz") reference=reference.turn(move)
        if(want.q==2 && move.q!=2) {
            pending[slot]=move
            halves+=move.face
        } else {
            halves-=move.face
            pending.removeAt(slot)
            if(pending.isEmpty()) {
                index++
                pending=components()
            }
        }
        return true
    }
}
internal fun AlgorithmTrainerEngine.result(start: Long,first: Long,end: Long): DrillResult {
    // A single event carries no execution interval. Count the actual response
    // time once, without adding it again as recognition time.
    val onset=if(target.size==1) start else first
    return DrillResult(onset-start,(end-onset).coerceAtLeast(1),correct,mistakes)
}
fun Mastery.review(quality: Int,now: Long,ms: Long,errors: Int): Mastery {
    require(quality in 0..5)
    val n=if(quality<3) 0 else reps+1
    val interval=when(n) { 0,1 -> 1; 2 -> 6; else -> (days*ease).roundToInt() }
    val miss=5-quality
    val nextEase=maxOf(1.3,ease+.1-miss*(.08+miss*.02))
    return copy(reps=n,days=interval,ease=nextEase,due=now+interval*86400000L,elapsed=ms,mistakes=errors)
}
fun weakCases(cases: List<Algorithm>,stats: List<Mastery>,now: Long): List<Algorithm> {
    val db=stats.associateBy { it.id }
    return cases.sortedWith(compareBy<Algorithm> {
        val m=db[it.id]
        when { m==null -> 2; m.due<=now -> 0; m.mistakes>0 || m.elapsed>moves(it.moves).size*1200L -> 1; else -> 3 }
    }.thenByDescending { db[it.id]?.mistakes ?: 0 }
        .thenByDescending { (db[it.id]?.elapsed ?: 0L)/moves(it.moves).size })
}
data class Guidance(val steps: List<Move>,val index: Int,val hint: Move?,val wrong: Boolean,val half: Boolean,
    val visible: Boolean=true, val setup: Boolean=false)
fun AlgorithmTrainerEngine.guide(visible: Boolean=true,setup: Boolean=false) =
    Guidance(target,index,if(visible || wrong) next else null,wrong,half,visible || wrong,setup)

data class DrillResult(val recognition: Long,val execution: Long,val correct: Int,val errors: Int) {
    val accuracy get() = 100*correct/maxOf(1,correct+errors)
    val tps get() = if(execution<=0) 0.0 else correct*1000.0/execution
}
