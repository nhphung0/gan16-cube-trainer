package vn.cubeflow

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AuditTest {
    private val cases=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"),
        "app/src/main/assets/algorithms.json").readText())
    private val catalog=LessonCatalog(cases)

    @Test fun allBottomsAndRouxGrips()=runBlocking {
        assertEquals(24,allGrips.map { it.centers }.distinct().size)
        assertEquals("DU",baseGrips.take(2).map { it.bottom }.joinToString(""))
        for(method in listOf(Method.FULL,Method.BASIC,Method.ROUX)) {
            val start=randomState(Random(802))
            val plan=catalog.plan(start,method,physical=true)
            val solution=plan.flatMap { it.turns }
            val grips=if(method==Method.ROUX) allGrips else baseGrips
            val first=if(method==Method.ROUX) Target.FB else Target.CROSS
            for(grip in grips) {
                val real=grip.map(solution)
                val initial=CubeState().apply(real.inverse())
                assertEquals(start,grip.view(initial))
                val timed=real.mapIndexed { i,m -> TimedMove(m.toString(),i*200L,i) }
                val phases=analyze(initial,timed,emptyList(),method)
                val firstEnd=plan.takeWhile { it.stage==first.name }.sumOf { it.turns.size }
                assertTrue("$method ${grip.turns} $phases",phases.first().end<=firstEnd)
                assertTrue(phases.drop(1).any { it.duration>0 })
                assertEquals(timed.last().stamp,phases.sumOf { it.duration })
                val partial=initial.apply(real.take(firstEnd))
                assertTrue(first.finished(partial,'*'))
                assertTrue(first.finished(partial,'=',grip.turns))
                if(grip in baseGrips) assertTrue(first.finished(partial,grip.bottom))
            }
        }
    }

    @Test fun selectedTargetAndScramble() {
        val white=gripFor('U')
        val state=CubeState().apply(white.map(moves("U")))
        assertTrue(Target.CROSS.finished(state,'U'))
        assertFalse(Target.CROSS.finished(state,'D'))
        assertTrue(Target.FB.finished(state,'U'))
        assertFalse(Target.FB.finished(state,'D'))
        for(t in listOf(Target.CROSS,Target.FB)) {
            assertFalse(t.validScramble(state.turn(Move('L')),t.grips('U')))
        }
        for(g in allGrips) for(t in listOf(Target.OLL,Target.PLL,Target.LL,Target.F2L,Target.CMLL,Target.SB,Target.LSE)) {
            val seq=generate(t,cases,Random(17))
            val physical=CubeState().apply(g.map(seq))
            assertEquals(CubeState().apply(seq),g.view(physical))
            assertFalse(t.finished(physical,'=',g.turns))
        }
    }

    @Test fun topFirstWithSideCenters()=runBlocking {
        val rng=Random(66)
        for(grip in baseGrips) for(physical in listOf(true,false)) for(base in "U*") {
            val start=randomState(rng).apply(grip.turns)
            val steps=catalog.plan(start,Method.BASIC,physical=physical,study=Study(base=base,cross=1))
            assertTrue(start.apply(steps.flatMap { it.turns }).isSolved())
        }
        for(face in FACES+"*") {
            val start=randomState(rng)
            val steps=catalog.plan(start,Method.BASIC,study=Study(base=face,cross=1))
            assertTrue(start.apply(steps.flatMap { it.turns }).isSolved())
        }
    }

    @Test fun drillColorsAndHardware() {
        val grip=gripFor('U')
        for(a in cases) {
            val start=a.preview(grip)
            assertEquals(a.id,'D',start.faces[4])
            assertEquals(a.id,'U',start.faces[31])
            assertTrue(a.id,start.apply(moves(a.moves)).isSolved())
            assertEquals(a.id,start.centered(),CubeState().apply(moves(a.setupMoves)).centered())
        }
        val f2l=cases.first { it.category=="F2L" }
        assertEquals(setOf("BRU","BR"),f2l.maskPieces(f2l.preview(grip)))
        val t=AlgorithmTrainerEngine(moves("U"),true)
        t.setGrip(grip.turns)
        assertTrue(t.input(t.fromPhysical(Move('D'))))
    }

    @Test fun sliceTpsAndSingleTurn() {
        val h=AlgorithmTrainerEngine(moves("M2 U M2 U2 M2 U M2"),true)
        while(!h.done) {
            val step=h.next!!
            assertTrue(h.input(if(step.q==2 && step.face in FACES) step.copy(q=1) else step))
        }
        assertEquals(7,h.correct)
        assertEquals(3.5,h.result(0,100,2100).tps,0.0001)
        val one=AlgorithmTrainerEngine(moves("F2"))
        one.input(Move('F',2))
        assertEquals(4.0,one.result(100,350,350).tps,.0001)
    }

    @Test fun wristDriftAndInspection() {
        val gyro=GyroReference()
        gyro.sample(Quaternion())
        val wrist=Quaternion.angle(Y,28f)
        gyro.sample(wrist)
        gyro.capture()
        val turn=Move('x',2)
        assertFalse(gyro.gyroStep(turn))
        gyro.sample(Quaternion.angle(Z,32f)*Quaternion.angle(X,-180f)*wrist)
        assertTrue(gyro.gyroStep(turn))
        assertEquals(1000L,inspectionClock(14000))
        assertEquals(15000L,inspectionClock(15000))
        assertEquals(16350L,inspectionClock(16350))
        assertEquals(17000L,inspectionClock(19000))
        val row=Solve(date=0,scramble="F",duration=12340,penalty=0,turns="[]",gyro="[]",target="FULL")
        assertEquals("12.34s",row.display())
        assertEquals("14.34+",row.copy(penalty=2).display())
        assertEquals("DNF",row.copy(penalty=-1).display())
    }
}
