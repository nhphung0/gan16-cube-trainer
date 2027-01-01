package vn.cubeflow

import org.junit.Test
import org.junit.Assert.*
import java.io.File

class TrainerTest {
    @Test fun fullCatalog() {
        val list=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"), "app/src/main/assets/algorithms.json").readText())
        assertEquals(205,list.map { it.id }.distinct().size)
        list.forEach { a ->
            val seq=moves(a.moves)
            assertEquals(seq,moves(a.triggers.joinToString(" ")))
            assertEquals(seq.inverse(),moves(a.setupMoves))
            assertTrue(CubeState().apply(moves(a.setupMoves)).apply(seq).isSolved())
            val t=AlgorithmTrainerEngine(seq)
            seq.forEach { assertTrue(t.input(it)) }
            assertTrue(t.done)
            val hw=AlgorithmTrainerEngine(seq,true)
            seq.flatMap { it.components() }.forEach {
                assertTrue(hw.input(hw.fromPhysical(hw.toPhysical(it))))
            }
            assertTrue(hw.done)
        }
    }
    @Test fun decomposition() {
        for(f in "rludfbMES") for(q in 1..3) {
            val m=Move(f,q)
            assertEquals(m.toString(),CubeState().turn(m),CubeState().apply(m.components()))
        }
    }
    @Test fun commutingSlices() {
        for(f in "MES") for(q in 1..3) {
            val slice=Move(f,q)
            val (a,b,rotation)=slice.components()
            val orders=mutableListOf(listOf(a,b),listOf(b,a))
            if(q==2) for(sign in listOf(1,3)) {
                val l=a.copy(q=sign)
                val r=b.copy(q=4-sign)
                orders+=listOf(l,r,l,r)
                orders+=listOf(r,l,l,r)
                orders+=listOf(r,r,l,l)
            }
            for(order in orders) {
                val t=AlgorithmTrainerEngine(listOf(slice),true)
                for(m in order) assertTrue("$slice $order",t.input(m))
                assertEquals(rotation,t.next)
                assertTrue(t.input(rotation))
                assertTrue(t.done)
                assertEquals(0,t.mistakes)
            }
        }
    }
    @Test fun accidentalFaceDuringFlip() {
        val t=AlgorithmTrainerEngine(moves("x2 R"),true)
        assertFalse(t.input(Move('L')))
        assertEquals(Move('x',2),t.expected)
        assertEquals(Move('L',3),t.next)
        assertTrue(t.input(Move('L',3)))
        assertTrue(t.input(Move('x',2)))
        assertEquals(Move('R'),t.next)
    }
    @Test fun doubles() {
        for(pair in listOf("U U","U' U'")) {
            val t=AlgorithmTrainerEngine(moves("U2"))
            t.input(moves(pair).first())
            assertTrue(t.half)
            t.input(moves(pair).last())
            assertTrue(t.done)
        }
    }
    @Test fun recovery() {
        val t=AlgorithmTrainerEngine(moves("R"))
        assertFalse(t.input(Move('U')))
        assertEquals(Move.parse("U'"),t.next)
        assertTrue(t.input(Move.parse("U'")))
        assertFalse(t.wrong)
        moves("F U U U").forEach { t.input(it) }
        assertEquals(moves("U F'"),t.undoStack.toList())
        moves("U F' R").forEach { assertTrue(t.input(it)) }
        assertTrue(t.done)
    }
    @Test fun mixedAxesAndPartialWrongTurn() {
        val t=AlgorithmTrainerEngine(moves("R2 F"))
        moves("R' U F U").forEach { t.input(it) }
        assertTrue(t.half)
        assertEquals(moves("U' F' U'"),t.undoStack.toList())
        moves("U' F' U' R' F").forEach { assertTrue(t.input(it)) }
        assertTrue(t.done)
        val physical=AlgorithmTrainerEngine(moves("x U y F"),true)
        physical.input(Move('x'))
        assertEquals('F',physical.toPhysical(Move('U')).face)
    }
    @Test fun intervals() {
        val a=Mastery("test").review(5,0,100,0)
        assertEquals(1,a.days)
        val b=a.review(5,0,100,0)
        assertEquals(6,b.days)
        assertEquals(16,b.review(5,0,100,0).days)
        assertEquals(0,b.review(2,0,100,1).reps)
        assertEquals(86400000L,a.due)
    }
}
