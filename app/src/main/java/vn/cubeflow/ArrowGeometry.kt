package vn.cubeflow

import kotlin.math.*

internal enum class Band { FACE, WIDE, SLICE, ORBIT }
internal val Move.band: Band get()=when(face) {
    in "MES" -> Band.SLICE
    in "xyz" -> Band.ORBIT
    in "urfdlb" -> Band.WIDE
    else -> Band.FACE
}
internal fun Move.badgeText()=when(band) {
    Band.WIDE -> face.uppercase()+"w"+toString().drop(1)
    Band.ORBIT -> "⟳ $this"
    else -> toString()
}
internal fun Move.depth()=if(band==Band.FACE || band==Band.WIDE) 1.54f else 0f
internal fun V.backFacing(matrix: FloatArray)=matrix[2]*x+matrix[6]*y+matrix[10]*z<0f
internal fun Move.peekRotation(): Quaternion {
    val facing=when(axis) {
        X -> Quaternion.angle(Y,-90f)
        X*-1 -> Quaternion.angle(Y,90f)
        Y -> Quaternion.angle(X,90f)
        Y*-1 -> Quaternion.angle(X,-90f)
        Z -> Quaternion()
        else -> Quaternion.angle(Y,180f)
    }
    return if(depth()==0f) Quaternion.angle(Y,62f)*facing else facing
}
internal const val FRUSTUM=3.35f
internal const val MAX_VERTICES=16384
internal object MoveArrowOverlay {
    // Arc coordinates are lengths in cube units, independent of radius and view angle.
    fun build(m: Move, point:(Float,Float,Float,Float,Boolean)->Unit) {
        val ring=m.depth()==0f
        val bands=when(m.band) {
            Band.SLICE -> listOf(1.82f to 0f)
            Band.ORBIT -> listOf(2.15f to -.80f,2.15f to .80f)
            Band.WIDE -> listOf(.72f to m.depth(),1.08f to m.depth())
            Band.FACE -> listOf(.92f to m.depth())
        }
        val halves=if(m.q==2) 2 else 1
        val angle=if(halves==2) 126 else if(ring) 310 else 212
        val dir=if(m.q==3) 1 else -1
        for(outline in listOf(false,true)) for((radius,depth) in bands) repeat(halves) { half ->
            val border=if(outline) .044f else 0f
            val width=(if(m.band==Band.WIDE) .055f else .085f)+border
            fun vertex(degrees: Float,r: Float,z: Float=depth) {
                val rad=(degrees*dir+half*180+25)*PI/180
                point(r*cos(rad).toFloat(),r*sin(rad).toFloat(),z,(degrees+angle+2)*radius*PI.toFloat()/180f,outline)
            }
            val start=-angle-(if(outline) 2 else 0)
            for(a in start until 0 step 2) {
                for((u,v) in quad) vertex(a+1f+u,radius+v*width)
                // A second ribbon keeps the ring readable when looking along the slice plane.
                if(ring) for((u,v) in quad) vertex(a+1f+u,radius,depth+v*width)
            }
            val spread=(if(m.band==Band.WIDE) .145f else .28f)+border
            val tip=(if(m.band==Band.WIDE) 20f else 28f)/radius+border*90
            val base=if(outline) -4f else -1f
            vertex(base,radius-spread); vertex(base,radius+spread); vertex(tip,radius)
            if(ring) {
                vertex(base,radius,depth-spread); vertex(base,radius,depth+spread); vertex(tip,radius)
            }
        }
    }
}
internal val quad = listOf(-1 to -1, 1 to -1, 1 to 1, -1 to -1, 1 to 1, -1 to 1)
