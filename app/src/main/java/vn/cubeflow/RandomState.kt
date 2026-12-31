package vn.cubeflow

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext
import kotlin.random.Random

// Uniform cubie coordinates. Match parity with a fixed transposition, then determine the
// last twist and flip from the constraints. Reject only states at distance zero or one.
fun randomState(rng: Random=Random.Default): CubeState {
    fun odd(p: List<Int>)=p.indices.sumOf { i -> (0 until i).count { p[it]>p[i] } }%2
    while(true) {
        val c=corners.indices.shuffled(rng)
        val e=edges.indices.shuffled(rng).toMutableList()
        if(odd(c)!=odd(e)) java.util.Collections.swap(e,0,1)
        val out=solvedFaces.toCharArray()
        fun place(group: List<List<Int>>,perm: List<Int>) {
            var sum=0
            val k=group.first().size
            for(i in perm.indices) {
                val offset=if(i<perm.lastIndex) rng.nextInt(k) else (k-sum%k)%k
                sum+=offset
                for(j in 0 until k) out[group[i][(j+offset)%k]]=solvedFaces[group[perm[i]][j]]
            }
        }
        place(corners,c)
        place(edges,e)
        val state=CubeState(out.concatToString())
        if(!state.isSolved() && FACES.none { f -> (1..3).any { state.turn(Move(f,it)).isSolved() } }) return state
    }
}

internal suspend fun LessonCatalog.randomScramble(rng: Random=Random.Default): List<Move> {
    val state=randomState(rng)
    val seq=outerTurns(plan(state,Method.FULL,physical=true).flatMap { it.turns }.inverse())
    check(CubeState().apply(seq)==state)
    return seq
}

internal val crossPieces=listOf("DF","DR","DB","DL")
internal fun blockPieces(side: Char)=listOf("D$side","DF$side","DB$side","F$side","B$side")
internal val firstBlock=blockPieces('L')
internal val secondBlock=blockPieces('R')
private val htm by lazy { FACES.flatMap { f -> (1..3).map { ActionMap(listOf(Move(f,it))) } } }

// Exact bidirectional search on the relevant cubies in the face-turn metric.
// Each half has at most four moves. A null result means no path within the bound.
internal suspend fun optimalHint(state: CubeState,block: Boolean): List<Move>? {
    val names=if(block) firstBlock else crossPieces
    val start=state.centered().track(names)
    val goal=CubeState().track(names)
    if(start==goal) return emptyList()
    // Encode move indices in base 19, zero denotes the empty path.
    fun unpack(value: Int): List<Move> {
        var n=value
        val path=mutableListOf<Move>()
        while(n>0) {
            path+=htm[n%19-1].seq.first()
            n/=19
        }
        return path.asReversed()
    }
    val visited=listOf(hashMapOf(start to 0),hashMapOf(goal to 0))
    val layers=mutableListOf(listOf(start),listOf(goal))
    repeat(8) { depth ->
        val side=depth%2
        val here=visited[side]
        val other=visited[1-side]
        val layer=mutableListOf<Long>()
        for(key in layers[side]) {
            coroutineContext.ensureActive()
            val path=here.getValue(key)
            for((i,op) in htm.withIndex()) {
                if(path!=0 && (path%19-1)/3==i/3) continue
                val child=op.move(key)
                if(child in here) continue
                val route=path*19+i+1
                val hit=other[child]
                if(hit!=null) return if(side==0) unpack(route)+unpack(hit).inverse()
                    else unpack(hit)+unpack(route).inverse()
                here[child]=route
                layer+=child
            }
        }
        layers[side]=layer
    }
    return null
}
