package vn.cubeflow

import org.junit.Test
import org.junit.Assert.*
import kotlin.random.Random
import java.io.File

class AnalyticsTest {
    @Test fun scrambles() {
        val rng=Random(12)
        repeat(100) {
            val s=scramble(rng=rng)
            assertEquals(20,s.size)
            assertTrue(s.all { it.face in FACES })
            assertTrue(s.zipWithNext().all { (a,b) -> a.face!=b.face })
            assertTrue(s.windowed(3).none { w -> w.all { FACES.indexOf(it.face)%3==FACES.indexOf(w.first().face)%3 } })
        }
        val cases=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"), "app/src/main/assets/algorithms.json").readText())
        for(a in cases.filter { it.category in listOf("F2L","OLL","PLL") }) {
            val t=Target.valueOf(a.category)
            val seq=generate(t,listOf(a),rng)
            assertTrue(seq.all { it.face in FACES })
            val p=CubeState().apply(seq).progress()
            assertEquals(a.id,when(t) { Target.F2L -> 4; Target.OLL -> 5; else -> 6 },p)
        }
    }
    @Test fun splits() {
        val seq=moves("R U R' U'")
        val turns=seq.mapIndexed { i,m -> TimedMove(m.toString(),listOf(0L,200,750,1000)[i],i) }
        val parts=analyze(CubeState().apply(seq.inverse()),turns,emptyList())
        assertEquals(7,parts.size)
        assertEquals(1000L,parts.sumOf { it.duration })
        assertEquals(4,parts.sumOf { it.moves })
        assertEquals(550L,parts.sumOf { it.pause })
        assertEquals(0,parts[0].end)
        assertEquals(3,parts[4].end)
        assertEquals(4.0,parts[4].tps,.001)
        assertEquals(7,CubeState().apply(moves("x z y")).progress())
    }
    @Test fun averagesAndPenalties() {
        assertEquals(3L,trimmed(listOf(1L,2L,4L,3L,null),5))
        assertEquals(-1L,trimmed(listOf(null,1L,2L,4L,null),5))
        assertEquals(65L,trimmed((1L..12L).map { it*10 },12))
        assertNull(trimmed(listOf(2L),5))
        assertEquals(0,inspectionPenalty(14999))
        assertEquals(2,inspectionPenalty(15000))
        assertEquals(-1,inspectionPenalty(17000))
    }
}
