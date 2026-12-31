package vn.cubeflow

import org.junit.Test
import org.junit.Assert.*
import java.io.File

class TrainerTest {
    @Test fun fullCatalog() {
        val list=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"), "app/src/main/assets/algorithms.json").readText())
        assertEquals(142,list.map { it.id }.distinct().size)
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
