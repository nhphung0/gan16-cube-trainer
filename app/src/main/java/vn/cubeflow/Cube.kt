package vn.cubeflow

import kotlin.math.*

const val FACES = "URFDLB"
data class V(val x: Int, val y: Int, val z: Int) {
    operator fun plus(b: V) = V(x+b.x, y+b.y, z+b.z)
    operator fun times(s: Int) = V(x*s, y*s, z*s)
    infix fun dot(b: V) = x*b.x + y*b.y + z*b.z
    infix fun cross(b: V) = V(y*b.z-z*b.y, z*b.x-x*b.z, x*b.y-y*b.x)
    fun clockwise(axis: V) = (this cross axis) + axis * (this dot axis)
}
val X = V(1,0,0)
val Y = V(0,1,0)
val Z = V(0,0,1)
val normals = listOf(Y,X,Z,Y*-1,X*-1,Z*-1)
data class Tile(val position: V, val normal: V) {
    val right get() = if (normal.y != 0) X else Y cross normal
    val up get() = normal cross right
    fun turn(axis: V) = Tile(position.clockwise(axis), normal.clockwise(axis))
}
val tiles = List(54) { i ->
    val n = normals[i/9]
    val t = Tile(n,n)
    t.copy(position = n + t.right * (i%3-1) + t.up * (1-i%9/3))
}

data class Move(val face: Char, val q: Int = 1) {
    init { require(face in "URFDLBurfdlbMESxyz" && q in 1..3) }
    val axis: V get() = when(face) {
        'x' -> X
        'y' -> Y
        'z','S' -> Z
        'M' -> X*-1
        'E' -> Y*-1
        else -> normals[FACES.indexOf(face.uppercaseChar())]
    }
    fun affects(v: V) = when(face) {
        'x','y','z' -> true
        'M','E','S' -> (v dot axis) == 0
        in 'a'..'z' -> (v dot axis) >= 0
        else -> (v dot axis) == 1
    }
    fun inverse() = copy(q = 4-q)
    override fun toString() = "$face" + listOf("","","2","'")[q]
    companion object {
        private val token = Regex("([URFDLB]w|[URFDLBurfdlbMESxyz])(2'?|')?")
        fun parse(s: String): Move {
            val (f, suffix) = requireNotNull(token.matchEntire(s.replace('’','\''))) { "Invalid move $s" }.destructured
            return Move(if (f.length == 2) f[0].lowercaseChar() else f[0], when(suffix) {
                "'" -> 3
                "2","2'" -> 2
                else -> 1
            })
        }
    }
}
fun moves(s: String) = s.trim().split(Regex("\\s+")).filter(String::isNotEmpty).map(Move::parse)
fun List<Move>.inverse() = asReversed().map(Move::inverse)
val solvedFaces = FACES.map { it.toString().repeat(9) }.joinToString("")

data class CubeState(val faces: String = solvedFaces) {
    init { require(faces.length == 54 && FACES.all { f -> faces.count { it == f } == 9 }) }
    fun isSolved() = (0..53).all { faces[it] == faces[it/9*9+4] }
    fun centered(): CubeState {
        val centers=FACES.indices.map { faces[it*9+4] }
        if(centers==FACES.toList()) return this
        require(centers.toSet().size==6)
        return CubeState(faces.map { FACES[centers.indexOf(it)] }.joinToString(""))
    }
    fun turn(m: Move): CubeState {
        val map = permutations.getValue(m)
        return CubeState(CharArray(54) { faces[map[it]] }.concatToString())
    }
    fun apply(seq: List<Move>) = seq.fold(this, CubeState::turn)
    companion object {
        internal fun destination(index: Int, move: Move)=permutations.getValue(move.inverse())[index]
        // Store destination-to-source permutations shared by simulation and replay.
        private val permutations = "URFDLBurfdlbMESxyz".flatMap { f -> (1..3).map { Move(f,it) } }.associateWith { m ->
            IntArray(54).also { map ->
                tiles.forEachIndexed { i, tile ->
                    var dest = tile
                    if (m.affects(tile.position)) repeat(m.q) { dest = dest.turn(m.axis) }
                    map[tiles.indexOf(dest)] = i
                }
            }
        }
    }
}

@kotlinx.serialization.Serializable
data class Quaternion(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f, val w: Float = 1f) {
    private fun dot(b: Quaternion) = x*b.x+y*b.y+z*b.z+w*b.w
    private fun scaled(s: Float) = Quaternion(x*s,y*s,z*s,w*s)
    fun unit(): Quaternion {
        val norm = sqrt(dot(this))
        return if (norm > .00001f) scaled(1f/norm) else Quaternion()
    }
    fun inverse() = Quaternion(-x,-y,-z,w).unit()
    operator fun times(b: Quaternion) = Quaternion(
        w*b.x+x*b.w+y*b.z-z*b.y, w*b.y+y*b.w+z*b.x-x*b.z,
        w*b.z+z*b.w+x*b.y-y*b.x, w*b.w-x*b.x-y*b.y-z*b.z
    ).unit()
    fun similarity(to: Quaternion) = abs(dot(to)).coerceAtMost(1f)
    fun slerp(to: Quaternion, amount: Float): Quaternion {
        val b = if (dot(to) < 0) to.scaled(-1f) else to
        val a = acos(similarity(b))
        fun weight(t: Float) = if (a < .001f) t else sin(a*t)/sin(a)
        val l = scaled(weight(1f-amount))
        val r = b.scaled(weight(amount))
        return Quaternion(l.x+r.x,l.y+r.y,l.z+r.z,l.w+r.w).unit()
    }
    fun matrix() = floatArrayOf(
        1-2*(y*y+z*z),2*(x*y+w*z),2*(x*z-w*y),0f,
        2*(x*y-w*z),1-2*(x*x+z*z),2*(y*z+w*x),0f,
        2*(x*z+w*y),2*(y*z-w*x),1-2*(x*x+y*y),0f,
        0f,0f,0f,1f
    )
    companion object {
        fun angle(axis: V, degrees: Float): Quaternion {
            val rad = degrees * PI.toFloat()/360
            return Quaternion(axis.x*sin(rad),axis.y*sin(rad),axis.z*sin(rad),cos(rad))
        }
        val defaultOrbit = angle(X,26f) * angle(Y,-34f)
    }
}
