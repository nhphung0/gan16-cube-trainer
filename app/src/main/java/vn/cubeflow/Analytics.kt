package vn.cubeflow

import kotlinx.serialization.*
import kotlin.random.Random
import kotlin.math.roundToLong

enum class Target { FULL, BASIC, ROUX, CROSS, F2L, LL, OLL, PLL, FB, SB, CMLL, LSE }
val Target.method get()=when(this) {
    Target.BASIC -> Method.BASIC
    Target.ROUX,Target.FB,Target.SB,Target.CMLL,Target.LSE -> Method.ROUX
    else -> Method.FULL
}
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
        Target.FULL,Target.BASIC,Target.ROUX,Target.CROSS,Target.FB -> return scramble(rng=rng)
        Target.SB -> setup("CMLL")+moves("R U R' U R2")
        Target.CMLL -> setup("CMLL")
        Target.LSE -> setup("LSE")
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
    Target.FB -> state.milestone(Method.ROUX)>=1
    Target.SB -> state.milestone(Method.ROUX)>=2
    Target.CMLL -> state.milestone(Method.ROUX)>=3
    Target.CROSS -> state.progress()>=1
    Target.F2L -> state.progress()>=5
    Target.OLL -> state.progress()>=6
    else -> state.isSolved()
}
internal fun Target.finished(state: CubeState,options: List<Grip>): Boolean = when(this) {
    Target.FULL,Target.BASIC,Target.ROUX,Target.LL,Target.PLL,Target.LSE -> state.isSolved()
    else -> options.any { finished(it.view(state)) }
}
fun Target.finished(state: CubeState,base: Char,current: List<Move> = emptyList())=
    finished(state,grips(base,current))

// With a first-move timer, one-turn races have no measurable interval.
internal fun Target.validScramble(state: CubeState,options: List<Grip>): Boolean {
    if(finished(state,options)) return false
    if(this!=Target.CROSS && this!=Target.FB) return true
    return FACES.none { f -> (1..3).any { finished(state.turn(Move(f,it)),options) } }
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
val beginnerNames=listOf("Cross","Corners","Middle","EO","CO","CP","EP")
val rouxNames=listOf("FB","SB","CMLL","LSE")
internal fun CubeState.milestone(method: Method): Int {
    if(method!=Method.BASIC && method!=Method.ROUX) return progress()
    val c=if(method==Method.ROUX) this else centered()
    val corners=listOf("UFR","UFL","UBL","UBR")
    if(method==Method.ROUX) {
        if(isSolved()) return 4
        if(!firstBlock.all(c::fixed)) return 0
        if(!secondBlock.all(c::fixed)) return 1
        return if(upTurns.any { u -> corners.all(c.apply(u)::fixed) }) 3 else 2
    }
    if(!crossPieces.all(c::fixed)) return 0
    if(!listOf("DFR","DFL","DBL","DBR").all(c::fixed)) return 1
    if(!listOf("FR","FL","BR","BL").all(c::fixed)) return 2
    if(!listOf("UF","UR","UL","UB").all { c.locate(it)/9==0 }) return 3
    if(!corners.all { c.locate(it)/9==0 }) return 4
    if(!corners.all(c::fixed)) return 5
    return if(c.isSolved()) 7 else 6
}
fun analyze(initial: CubeState,turns: List<TimedMove>,gyro: List<Sample>,method: Method=Method.FULL): List<Split> {
    val labels=when(method) { Method.ROUX -> rouxNames; Method.BASIC -> beginnerNames; else -> phaseNames }
    if(turns.isEmpty()) return emptyList()
    val states=turns.runningFold(initial) { state,t -> state.turn(t.move) }
    val candidates=if(method==Method.ROUX) allGrips else baseGrips
    val milestones=candidates.map { grip ->
        val marks=states.map { grip.view(it).milestone(method) }
        boundaries(marks,method)
    }.minWith { a,b ->
        // First maximize completed phases, then compare the earliest stable
        // boundaries in order. Iteration order breaks ties D, U, then the sides.
        if(a.size!=b.size) b.size-a.size
        else a.indices.firstOrNull { a[it]!=b[it] }?.let { a[it]-b[it] } ?: 0
    }
    return splitTimes(milestones,turns,gyro,labels)
}
private fun boundaries(marks: List<Int>,method: Method): IntArray {
    // Judge a pair at cross-restored positions only. R/U triggers temporarily
    // break the cross. PLL can also disturb F2L after OLL is complete.
    val milestones=IntArray(marks.last()+1)
    for(phase in 1..marks.last()) {
        var end=milestones[phase-1]
        while(marks[end]<phase) end++
        if(method!=Method.ROUX && method!=Method.BASIC && phase in 2..4) {
            var probe=end+1
            while(probe<marks.size && marks[probe]<=phase) {
                if(marks[probe] in 1 until phase) end=probe+1
                probe++
            }
            while(marks[end]<phase) end++
        }
        milestones[phase]=end
    }
    return milestones
}
private fun splitTimes(milestones: IntArray,turns: List<TimedMove>,gyro: List<Sample>,labels: List<String>): List<Split> {
    val origin=turns.first().stamp
    val rotations=mutableListOf<Long>()
    var ref=gyro.firstOrNull()?.q
    for(s in gyro) if(ref!=null && ref.similarity(s.q)<.80f) {
        rotations+=s.at
        ref=s.q
    }
    var start=0
    var before=0L
    return (1..milestones.lastIndex).map { phase ->
        val end=milestones[phase]
        val time=if(end==0) 0L else turns[end-1].stamp-origin
        val segment=turns.subList(start,end)
        val pauses=(start until end).sumOf { i ->
            val gap=if(i==0) 0L else turns[i].stamp-turns[i-1].stamp
            if(gap>350) gap else 0L
        }
        val explicit=segment.count { it.notation.first() in "xyz" }
        val r=maxOf(explicit,rotations.count { it>before && it<=time })
        Split(labels[phase-1],end,time-before,segment.size-explicit,pauses,r).also {
            start=end
            before=time
        }
    }
}
val Solve.total: Long? get() = if(penalty<0) null else duration+1000L*penalty
fun trimmed(times: List<Long?>,n: Int): Long? {
    require(n>=3)
    if(times.size<n) return null
    val cut=(n+19)/20
    val kept=times.take(n).map { it ?: Long.MAX_VALUE }.sorted().drop(cut).dropLast(cut)
    return if(kept.last()==Long.MAX_VALUE) -1L else kept.average().roundToLong()
}
class Replay(val solve: Solve) {
    val turns=json.decodeFromString<List<TimedMove>>(solve.turns)
    val samples=json.decodeFromString<List<Sample>>(solve.gyro)
    val initial=CubeState().apply(moves(solve.scramble))
    val phases=analyze(initial,turns,samples,Target.valueOf(solve.target).method)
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
