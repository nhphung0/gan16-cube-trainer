package vn.cubeflow

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

// A cubie's location and orientation are fixed by the position of its first named sticker.
private val members=tiles.indices.groupBy { tiles[it].position }.values
private val siblings=Array(54) { i -> members.first { i in it } }
private fun String.mask()=fold(0) { bits,c -> bits or (1 shl FACES.indexOf(c)) }
internal fun CubeState.locate(piece: String): Int {
    val colors=piece.mask()
    return faces.indices.first { i -> faces[i]==piece.first() &&
        siblings[i].fold(0) { bits,j -> bits or (1 shl FACES.indexOf(faces[j])) }==colors }
}
internal fun positionName(i: Int)=siblings[i].joinToString("") { FACES[it/9].toString() }
internal fun home(piece: String)=CubeState().locate(piece)
internal fun CubeState.fixed(piece: String)=locate(piece)==home(piece)
internal fun CubeState.describe(piece: String): String {
    val i=locate(piece)
    return "$piece → ${positionName(i)}  (${piece.first()} → ${FACES[i/9]})"
}
internal fun List<Move>.around(n: Int): List<Move> = map {
    val sides="FRBL"
    val idx=sides.indexOf(it.face)
    if(idx<0) it else it.copy(face=sides[(idx+n)%4])
}
internal val upTurns=(0..3).map { if(it==0) emptyList() else listOf(Move('U',it)) }
private fun turns(faces: String)=faces.flatMap { f -> (1..3).map { Move(f,it) } }

// A short reusable sequence plus its source-to-destination sticker permutation.
internal class ActionMap(val seq: List<Move>) {
    val map=IntArray(54) { it }
    init {
        for(m in seq) for(i in map.indices) map[i]=CubeState.destination(map[i],m)
    }
}
// Pack ordered sticker positions so exchanged pieces cannot be mistaken for solved pieces.
internal fun marks(indices: List<Int>)=indices.fold(0L) { a,i -> (a shl 6) or (i+1).toLong() }
internal fun Long.mark(i: Int)=((this ushr (6*i)) and 63).toInt()-1
internal fun ActionMap.move(code: Long): Long {
    var result=0L
    var bits=code
    var shift=0
    while(bits!=0L) {
        result=result or ((map[bits.mark(0)]+1).toLong() shl shift)
        shift+=6
        bits=bits ushr 6
    }
    return result
}
internal fun CubeState.track(names: List<String>)=marks(names.map { locate(it) })
internal fun maps(sequences: List<List<Move>>) = sequences.distinct().sortedBy { it.size }.map(::ActionMap)
internal object Tools3x3 {
    val u=upTurns.drop(1)
    val inserts=(0..3).flatMap { k ->
        listOf("R U R'","R U' R'","R U2 R'","F' U F","F' U' F","F' U2 F").map { moves(it).around(k) }
    }
    val corner=maps(u+inserts+(0..3).flatMap { k ->
        listOf("R U R' U'","F' U' F U").map { moves(it).around(k) }
    })
    val middle=maps(u+(0..3).flatMap { k ->
        listOf("U R U' R' U' F' U F","U' L' U L U F U' F'").flatMap { text ->
            val a=moves(text).around(k)
            listOf(a,a.inverse())
        }
    })
    val outer by lazy {
        val all=turns(FACES)
        maps(all.map { listOf(it) }+all.flatMap { a -> all.filter { it.face!=a.face }.map { b ->
            listOf(a,b,a.inverse())
        } } + inserts)
    }
    val block by lazy {
        outer + maps(turns("M").flatMap { m -> u.map { listOf(m)+it+m.inverse() } }.map { outerTurns(it) })
    }
    val mu=maps(turns("UM").map { listOf(it) })
    val lsePieces=listOf("UF","UB","DF","DB","UL","UR","UFR","U")
    val lseHome=CubeState().track(lsePieces)
    fun oriented(k: Long)=k.mark(0)==4 && (2..7).all { k.mark(it)/9==0 || k.mark(it)/9==3 }
    fun laterals(k: Long)=oriented(k) && (1..3).all { k.mark(it)==lseHome.mark(it) }
    // Meet the forward search partway through the last six edges.
    val tails by lazy {
        val found=mutableMapOf(lseHome to emptyList<Move>())
        var layer=listOf(lseHome)
        repeat(6) {
            val next=mutableListOf<Long>()
            for(k in layer) for(op in mu) {
                val child=op.move(k)
                if(child !in found) {
                    found[child]=op.seq.inverse()+found.getValue(k)
                    next+=child
                }
            }
            layer=next
        }
        found
    }
}
internal fun List<ActionMap>.protect(locked: Collection<String>): List<ActionMap> {
    val fixed=locked.map(::home)
    return filter { op -> fixed.all { op.map[it]==it } }
}

private class Path(val code: Long,val prev: Path?=null,val via: ActionMap?=null) {
    fun flatten(): List<Move> = generateSequence(this) { it.prev }.mapNotNull { it.via }
        .toList().asReversed().flatMap { it.seq }
}
internal suspend fun search(start: Long,actions: List<ActionMap>,goal: (Long)->Boolean): List<Move> {
    val queue=ArrayDeque<Path>()
    val seen=hashSetOf(start)
    queue.add(Path(start))
    var count=0
    while(queue.isNotEmpty()) {
        if(count++%256==0) coroutineContext.ensureActive()
        val path=queue.removeFirst()
        if(goal(path.code)) return path.flatten()
        for(action in actions) {
            val child=action.move(path.code)
            if(seen.add(child)) queue.add(Path(child,path,action))
        }
    }
    error("Unreachable piece configuration $start")
}
