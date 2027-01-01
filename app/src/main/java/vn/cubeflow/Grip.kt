package vn.cubeflow

// A grip maps logical face names to the physical centers. It never depends on RGB.
internal class Grip(val turns: List<Move>) {
    val centers=CubeState().apply(turns)
    val bottom=centers.faces[31]
    val pose=turns.fold(Quaternion()) { q,m -> Quaternion.angle(m.axis,-90f*m.q)*q }
    fun physical(face: Char)=centers.faces[9*FACES.indexOf(face)+4]
    fun map(seq: List<Move>)=seq.map { it.copy(face=physical(it.face)) }
    private val sources=IntArray(54).also { indices ->
        for(i in indices.indices) indices[turns.fold(i) { index,m -> CubeState.destination(index,m) }]=i
    }
    private val names=FACES.map { color -> FACES.first { physical(it)==color } }
    // Rotate the sticker positions AND rename the colors, even during a middle turn.
    fun view(s: CubeState): CubeState {
        if(turns.isEmpty()) return s
        return CubeState(CharArray(54) { names[FACES.indexOf(s.faces[sources[it]])] }.concatToString())
    }
}

internal val allGrips by lazy {
    val rotations=moves("x2 x x' z z' y y' y2 z2")
    val sequences=listOf(emptyList<Move>())+rotations.map { listOf(it) }+
        rotations.flatMap { a -> rotations.map { b -> listOf(a,b) } }
    sequences.distinctBy { CubeState().apply(it) }.map(::Grip).also { check(it.size==24) }
}
internal val baseGrips by lazy { allGrips.distinctBy { it.bottom } }
internal fun gripFor(base: Char,current: List<Move> = emptyList()): Grip {
    val held=CubeState().apply(current)
    return when(base) {
        '=', '*' -> allGrips.first { it.centers==held }
        else -> allGrips.firstOrNull { it.bottom==base && it.centers==held }
            ?: baseGrips.first { it.bottom==base }
    }
}
internal fun Target.grips(base: Char,current: List<Move> = emptyList()): List<Grip> =
    if(base!='*') listOf(gripFor(base,current))
    else if(method==Method.ROUX) allGrips else baseGrips
