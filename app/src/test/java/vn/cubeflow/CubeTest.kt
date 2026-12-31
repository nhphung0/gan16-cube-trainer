package vn.cubeflow

import org.junit.Assert.*
import org.junit.Test

class CubeTest {
    @Test fun allMoves() {
        val start = CubeState().apply(moves("F2 R U' D L B2"))
        for (face in "URFDLBurfdlbMESxyz") {
            val a = Move(face)
            assertNotEquals(start,start.turn(a))
            assertEquals(start,start.turn(a).turn(a.inverse()))
            assertEquals(start,start.apply(List(4) { a }))
            assertEquals(start.turn(Move(face,2)),start.apply(listOf(a,a)))
        }
        assertEquals(start.apply(moves("R M'")),start.turn(Move.parse("Rw")))
        assertEquals(start.apply(moves("R M' L'")),start.turn(Move('x')))
        assertTrue(CubeState().apply(moves("x y z")).isSolved())
        assertTrue(CubeState().apply(List(6) { moves("R U R' U'") }.flatten()).isSolved())
        assertEquals("FFFFFFFFF",CubeState().turn(Move('x')).faces.take(9))
    }
    @Test fun orbitAndCalibration() {
        val a = Quaternion.angle(Y,90f)
        val b = Quaternion.defaultOrbit
        assertEquals(1f,(b*a.inverse()*a).similarity(b),.0001f)
        assertEquals(1f,Quaternion().slerp(a,.5f).similarity(Quaternion.angle(Y,45f)),.0001f)
        assertNotEquals(a*b,b*a)
    }
}
