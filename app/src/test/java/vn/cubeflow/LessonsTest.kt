package vn.cubeflow

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*

class LessonsTest {
    private val library=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"), "app/src/main/assets/algorithms.json").readText())
    private val catalog=LessonCatalog(library)
    private suspend fun verify(start: CubeState,m: Method,physical: Boolean=false): List<LessonStep> {
        val plan=try { catalog.plan(start,m,physical=physical) } catch(e: Exception) {
            throw AssertionError("$m ${start.faces}",e)
        }
        var cube=start
        for(step in plan) {
            assertEquals(step.start,cube.centered())
            if(physical) assertTrue(step.turns.all { it.face in FACES })
            cube=cube.apply(step.turns)
            assertEquals(step.finish,cube.centered())
            assertTrue(step.reason.isNotBlank() && step.observation.isNotBlank())
        }
        assertTrue(cube.isSolved())
        return plan
    }
    @Test fun multiTouchAxesAndTwist() {
        val start=FingerPair(50f,100f,150f,100f)
        fun check(end: FingerPair,expected: Quaternion) {
            assertEquals(1f,start.rotationTo(end,200,200).similarity(expected),.00001f)
        }
        check(FingerPair(150f,100f,250f,100f),Quaternion.angle(Y,90f))
        check(FingerPair(50f,0f,150f,0f),Quaternion.angle(X,-90f))
        check(FingerPair(100f,50f,100f,150f),Quaternion.angle(Z,-90f))
        check(FingerPair(0f,100f,200f,100f),Quaternion())
    }
    @Test fun randomScrambles()=runBlocking {
        val rng=Random(1614)
        for(m in Method.entries) {
            assertTrue(verify(CubeState(),m).isEmpty())
            repeat(60) {
                val start=CubeState().apply(scramble(24,rng))
                verify(start,m,it%2==0)
            }
        }
    }
    @Test fun casesAndRotatedCenters()=runBlocking {
        library.filter { it.category in listOf("OLL","PLL","F2L","2-OLL","2-PLL") }.forEach { a ->
            val m=if(a.category.startsWith("2-")) Method.TWO else Method.FULL
            val plan=verify(CubeState().apply(moves(a.setupMoves)),m)
            assertTrue(a.id,plan.any { it.caseId==a.id })
        }
        for(m in Method.entries) verify(CubeState().apply(moves("M x R u S2 F U'")),m)
    }
}
