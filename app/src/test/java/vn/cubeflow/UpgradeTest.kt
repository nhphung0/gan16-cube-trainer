package vn.cubeflow

import java.io.File
import kotlin.random.Random
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assert.*

class UpgradeTest {
    private val library=json.decodeFromString<List<Algorithm>>(File(System.getProperty("cubeflow.root"),"app/src/main/assets/algorithms.json").readText())
    private val catalog=LessonCatalog(library)

    @Test fun geometry() {
        for(f in "URFDLBurfdlbMESxyz") for(q in 1..3) {
            val m=Move(f,q)
            var count=0
            var last=-1f
            var radius=0f
            MoveArrowOverlay.build(m) { x,y,z,arc,_ ->
                assertTrue(x.isFinite() && y.isFinite() && z.isFinite() && arc.isFinite())
                val depth=if(m.band==Band.ORBIT) .8f else m.depth()
                assertTrue(abs(abs(z)-depth)<=if(m.depth()==0f) .33f else .001f)
                if(count<36) assertTrue(arc>=0)
                if(count==1) assertTrue(arc>last)
                if(count==2) assertEquals(last,arc,0f)
                radius=maxOf(radius,kotlin.math.sqrt(x*x+y*y))
                last=arc
                count++
            }
            assertTrue(count in 3..MAX_VERTICES && count%3==0)
            assertTrue(radius<FRUSTUM)
            assertFalse(m.axis.backFacing(m.peekRotation().matrix()))
        }
        assertTrue((X*-1).backFacing(Quaternion.defaultOrbit.matrix()))
        assertEquals(Band.WIDE,Move('r').band)
        assertEquals("Rw",Move('r').badgeText())
        for(f in "MES") assertEquals(Band.SLICE,Move(f).band)
        assertEquals(Band.ORBIT,Move('x').band)
    }
    @Test fun orbitIsNotASlice() {
        for(m in moves("x x2 y z M M2 E S")) {
            val planes=mutableSetOf<Float>()
            MoveArrowOverlay.build(m) { x,y,z,_,_ ->
                assertTrue(x*x+y*y+z*z<FRUSTUM*FRUSTUM)
                if(z in listOf(-.8f,0f,.8f)) planes.add(z)
            }
            if(m.band==Band.ORBIT) {
                assertEquals(setOf(-.8f,.8f),planes)
                assertTrue(m.badgeText().startsWith("⟳"))
            } else assertEquals(setOf(0f),planes)
        }
    }

    @Test fun preserveCurrentGrip()=runBlocking {
        val start=CubeState().apply(moves("R F U B L D"))
        for(grip in listOf("", "x2","z y","y2 x")) {
            val held=start.apply(moves(grip))
            val plan=catalog.plan(held,Method.BASIC,physical=true,study=Study(base='='),gyro=true)
            assertFalse(plan.first().turns.first().face in "xyz")
            assertTrue(held.apply(plan.flatMap { it.turns }).isSolved())
        }
    }
    @Test fun casesAndFilters() {
        assertEquals(42,library.count { it.category=="CMLL" })
        assertEquals(9,library.count { it.category=="2-CMLL" })
        for(m in Method.entries) for(stage in m.stages()+"ALL") {
            val picks=library.filtered(m,Study(stage=stage))
            assertTrue("$m $stage",picks.isNotEmpty())
            val order=weakCases(picks,emptyList(),0)
            assertTrue(order.all { it.category in m.categories(Study(stage=stage)) })
            if(m==Method.BASIC) assertFalse(order.any { it.category in setOf("OLL","PLL","F2L") })
        }
    }
    @Test fun allPaths()=runBlocking {
        val rng=Random(871)
        for(m in Method.entries) repeat(24) { n ->
            val start=randomState(rng)
            val opt=Study(cross=n%3,base="UD*"[n%3],intuitiveCorners=n%2==0,intuitivePairs=n%2==1,
                fullCmll=n%2==0,gyroLse=n%3==1,oll=n%3,pll=(n+1)%3)
            val plan=catalog.plan(start,m,physical=n%2==0,study=opt)
            assertTrue(start.apply(plan.flatMap { it.turns }).isSolved())
            if(n%2==0) assertTrue(plan.all { step -> step.turns.all { it.face in FACES } })
        }
        for(a in library.filter { it.category=="CMLL" }) {
            val s=CubeState().apply(moves(a.setupMoves))
            val plan=catalog.plan(s,Method.ROUX,study=Study(base='D',fullCmll=true))
            assertTrue(a.name,plan.any { it.caseId==a.id })
        }
    }
    @Test fun exactHintsAndRandomState()=runBlocking {
        val s=CubeState().apply(moves("R U L F2"))
        for(b in listOf(true,false)) {
            val seq=optimalHint(s,b)!!
            assertTrue(seq.size<=4)
            assertTrue((if(b) firstBlock else crossPieces).all { s.apply(seq).fixed(it) })
        }
        assertEquals(1,optimalHint(CubeState().turn(Move('D',2)),false)!!.size)
        val seed=Random(141)
        repeat(8) { assertTrue(catalog.randomScramble(seed).size>1) }
    }
    @Test fun methodSplitsAndFiles()=runBlocking {
        val rng=Random(91)
        for(m in listOf(Method.BASIC,Method.ROUX)) {
            val start=randomState(rng)
            val seq=catalog.plan(start,m).flatMap { it.turns }
            val turns=seq.mapIndexed { i,move -> TimedMove(move.toString(),100L*i,i) }
            val phases=analyze(start,turns,emptyList(),m)
            assertEquals(if(m==Method.ROUX) rouxNames else beginnerNames,phases.map { it.name })
            assertEquals(seq.size,phases.last().end)
            assertEquals(turns.last().stamp,phases.sumOf { it.duration })
            assertTrue(phases.zipWithNext().all { (a,b) -> a.end<=b.end })
        }
        val row=Solve(0,2000,"R U",100,2,
            """[{"notation":"U'","stamp":10,"serial":1},{"notation":"R'","stamp":110,"serial":2}]""","[]","BASIC")
        for(csv in listOf(true,false)) {
            val out=SolveFiles.export(listOf(row),csv)
            val imported=SolveFiles.read(out.byteInputStream())
            assertEquals(listOf(row),imported)
            assertTrue(SolveFiles.newRows(imported,imported).isEmpty())
            assertTrue(runCatching { SolveFiles.read(out.replace("BASIC","invalid").byteInputStream()) }.isFailure)
        }
        assertEquals(25L,trimmed(List(3){ 0L }+List(44){25L}+List(3){null},50))
        assertEquals(10L,trimmed(List(95){10L}+List(5){null},100))
        assertEquals(-1L,trimmed(List(94){10L}+List(6){null},100))
    }

    @Test fun stageIsolationAndReference()=runBlocking {
        val start=randomState(Random(551))
        for(m in Method.entries) for(stage in m.stages()) {
            val route=catalog.plan(start,m,study=Study(stage=stage))
            assertTrue(route.all { it.stage in setOf(stage,"SETUP") })
            if(route.isNotEmpty()) assertEquals(stage,route.last().stage)
        }
        for(m in Method.entries) {
            val route=catalog.plan(start,m,physical=true,gyro=true,study=Study(gyroLse=true))
            assertEquals(Move('x',2),route.first().turns.single())
            var actual=start
            var rotations=emptyList<Move>()
            var last: AlgorithmTrainerEngine?=null
            for(step in route) {
                val engine=AlgorithmTrainerEngine(step.turns,true)
                last?.let(engine::inheritReference)
                while(!engine.done) {
                    val move=engine.next!!
                    if(move.face in "xyz") rotations=rotations+move else actual=actual.turn(engine.toPhysical(move))
                    engine.input(move)
                }
                last=engine
                assertEquals(step.finish,actual.apply(rotations).centered())
            }
            assertTrue(actual.isSolved())
        }
    }
}

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk=[34])
class DirectionTest {
    @Test fun directionsInBothLanguages() {
        val app=org.robolectric.RuntimeEnvironment.getApplication()
        for(lang in listOf("vi","en")) {
            val config=android.content.res.Configuration(app.resources.configuration)
            config.setLocale(java.util.Locale.forLanguageTag(lang))
            val ctx=app.createConfigurationContext(config)
            for(face in "xyzrludfMES") for(q in 1..3) {
                val m=Move(face,q)
                val instruction=direction(m,ctx::getString)
                assertFalse(instruction,instruction.contains("mặt sau",true) || instruction.contains("back face",true))
                val keyword=when(m.band) {
                    Band.ORBIT -> if(lang=="vi") "CẢ KHỐI" else "WHOLE CUBE"
                    Band.SLICE -> if(lang=="vi") "lớp giữa" else "middle layer"
                    else -> if(lang=="vi") "2 lớp" else "2 layers"
                }
                assertTrue(instruction,instruction.contains(keyword))
            }
        }
    }
}
