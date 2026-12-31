package vn.cubeflow

import kotlinx.serialization.*
import kotlin.random.Random
import kotlin.math.roundToLong

enum class Target { FULL, CROSS, F2L, LL, OLL, PLL }
fun scramble(count: Int=20,rng: Random=Random.Default): List<Move> = buildList {
    repeat(count) {
        // Avoid consecutive turns of a face, even with a commuting opposite face in between.
        val allowed=FACES.filter { f ->
            val axis=FACES.indexOf(f)%3
            takeLastWhile { FACES.indexOf(it.face)%3==axis }.none { it.face==f }
        }
        add(Move(allowed.random(rng),rng.nextInt(1,4)))
    }
}
fun generate(target: Target,cases: List<Algorithm>,rng: Random=Random.Default): List<Move> {
    fun setup(cat: String)=moves(cases.filter { it.category==cat }.random(rng).setupMoves)
    val raw=when(target) {
        Target.FULL,Target.CROSS -> return scramble(rng=rng)
        Target.F2L -> setup("F2L")
        Target.LL -> setup("PLL")+setup("OLL")
        Target.OLL -> setup("OLL")
        Target.PLL -> setup("PLL")
    }
    // Convert to outer face moves only so a physical cube can reproduce the scramble.
    return outerTurns(raw)
}
fun outerTurns(raw: List<Move>): List<Move> {
    val out=mutableListOf<Move>()
    var centers=CubeState()
    for(m in raw.flatMap { it.components() }) {
        if(m.face in "xyz") centers=centers.turn(m)
        else {
            val f=centers.faces[9*FACES.indexOf(m.face)+4]
            val q=(m.q+if(out.lastOrNull()?.face==f) out.removeAt(out.lastIndex).q else 0)%4
            if(q!=0) out.add(Move(f,q))
        }
    }
    return out
}
fun CubeState.progress(): Int {
    val bottom=normals[(0..5).first { faces[it*9+4]=='D' }]
    fun correct(i: Int)=faces[i]==faces[i/9*9+4]
    fun piece(v: V)=tiles.indices.all { tiles[it].position!=v || correct(it) }
    val sides=normals.filter { (it dot bottom)==0 }
    if(sides.any { !piece(bottom+it) }) return 0
    // Only adjacent sides define a slot. Each unordered pair appears once.
    var count=0
    for(i in sides.indices) for(j in 0 until i) {
        if((sides[i] dot sides[j])!=0) continue
        val edge=sides[i]+sides[j]
        if(piece(edge) && piece(edge+bottom)) count++
    }
    if(count<4) return 1+count
    if(isSolved()) return 7
    return if(tiles.indices.any { tiles[it].normal==bottom*-1 && !correct(it) }) 5 else 6
}
fun Target.finished(state: CubeState) = when(this) {
    Target.CROSS -> state.progress()>=1
    Target.F2L -> state.progress()>=5
    Target.OLL -> state.progress()>=6
    else -> state.isSolved()
}
fun inspectionPenalty(elapsed: Long) = when {
    elapsed>=17000 -> -1
    elapsed>=15000 -> 2
    else -> 0
}
@Serializable data class TimedMove(val notation: String,val stamp: Long,val serial: Int) {
    val move get() = Move.parse(notation)
}
@Serializable data class Sample(val at: Long,val q: Quaternion)
data class Split(val name: String,val end: Int,val duration: Long,val moves: Int,val pause: Long,val rotations: Int) {
    val tps get() = if(duration>0) moves*1000.0/duration else 0.0
}
val phaseNames=listOf("Cross","F2L · 1","F2L · 2","F2L · 3","F2L · 4","OLL","PLL")
fun analyze(initial: CubeState,turns: List<TimedMove>,gyro: List<Sample>): List<Split> {
    if(turns.isEmpty()) return emptyList()
    var state=initial
    val marks=mutableListOf(state.progress())
    for(turn in turns) { state=state.turn(turn.move); marks+=state.progress() }
    // Judge a pair at cross-restored positions only. R/U triggers temporarily
    // break the cross. PLL can also disturb F2L after OLL is complete.
    val milestones=IntArray(marks.last()+1)
    for(phase in 1..marks.last()) {
        var end=milestones[phase-1]
        while(marks[end]<phase) end++
        if(phase in 2..4) {
            var probe=end+1
            while(probe<marks.size && marks[probe]<=phase) {
                if(marks[probe] in 1 until phase) end=probe+1
                probe++
            }
            while(marks[end]<phase) end++
        }
        milestones[phase]=end
    }
    val origin=turns.first().stamp
    val rotations=mutableListOf<Long>()
    var ref=gyro.firstOrNull()?.q
    for(s in gyro) if(ref!=null && ref.similarity(s.q)<.80f) {
        rotations+=s.at
        ref=s.q
    }
    var start=0
    var before=0L
    return (1..marks.last()).map { phase ->
        val end=milestones[phase]
        val time=if(end==0) 0L else turns[end-1].stamp-origin
        val segment=turns.subList(start,end)
        val pauses=(start until end).sumOf { i ->
            val gap=if(i==0) 0L else turns[i].stamp-turns[i-1].stamp
            if(gap>350) gap else 0L
        }
        val explicit=segment.count { it.notation.first() in "xyz" }
        val r=maxOf(explicit,rotations.count { it>before && it<=time })
        Split(phaseNames[phase-1],end,time-before,segment.size-explicit,pauses,r).also {
            start=end
            before=time
        }
    }
}
val Solve.total: Long? get() = if(penalty<0) null else duration+1000L*penalty
fun trimmed(times: List<Long?>,n: Int): Long? {
    require(n>=3)
    if(times.size<n) return null
    val kept=times.take(n).map { it ?: Long.MAX_VALUE }.sorted().drop(1).dropLast(1)
    return if(kept.last()==Long.MAX_VALUE) -1L else kept.average().roundToLong()
}
class Replay(val solve: Solve) {
    val turns=json.decodeFromString<List<TimedMove>>(solve.turns)
    val samples=json.decodeFromString<List<Sample>>(solve.gyro)
    val initial=CubeState().apply(moves(solve.scramble))
    val phases=analyze(initial,turns,samples)
    val states=turns.runningFold(initial) { s,t -> s.turn(t.move) }
    fun at(index: Int) = if(index==0) 0L else turns[index-1].stamp-turns[0].stamp
    fun pose(at: Long): Quaternion {
        val i=samples.indexOfFirst { it.at>=at }
        if(i<0) return samples.lastOrNull()?.q ?: Quaternion()
        if(i==0) return samples[0].q
        val a=samples[i-1]
        val b=samples[i]
        return a.q.slerp(b.q,(at-a.at).toFloat()/(b.at-a.at).coerceAtLeast(1))
    }
}
