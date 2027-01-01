package vn.cubeflow

import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GyroLessonSimulationTest {
    private val flip=Move('x',2)
    private val roll=Move('z',2)
    private fun Move.pose()=Quaternion.angle(axis,-90f*q)

    @Test fun everyHeadingAndGripSeparatesFlipFromRoll() {
        for(degrees in 0 until 360) for(held in allGrips) {
            val heading=Quaternion.angle(Y,degrees.toFloat())
            val sensor=GyroReference()
            sensor.sample(heading)
            sensor.sample(heading*held.pose)
            sensor.capture()
            val bottom=held.centers.turn(flip).faces[31]
            sensor.sample(heading*Quaternion.angle(X,90f)*held.pose)
            assertNull(sensor.matchingSetupGrip(held,bottom))
            sensor.sample(heading*roll.pose()*held.pose)
            assertFalse(sensor.gyroStep(flip,held.pose))
            assertEquals(held.centers.turn(roll),sensor.matchingSetupGrip(held,bottom)?.centers)
            sensor.sample(heading*flip.pose()*held.pose)
            assertEquals(held.centers.turn(flip),sensor.matchingSetupGrip(held,bottom)?.centers)
            assertTrue(sensor.gyroStep(flip,held.pose))
            assertFalse(sensor.gyroStep(flip,held.pose))
        }
    }

    @Test fun physicalArrowAndLogicalLabelRemainConsistent() {
        for(g in allGrips) {
            val trainer=AlgorithmTrainerEngine(moves("R"),true)
            trainer.setGrip(g.turns)
            for(m in moves("x y z x' y' z' x2 y2 z2")) {
                val mesh=trainer.renderHint(m)
                assertTrue((g.pose*mesh.pose()).similarity(m.pose()*g.pose)>.9999f)
            }
            for(f in FACES) for(q in 1..3) {
                val logical=Move(f,q)
                val mesh=trainer.renderHint(logical)
                val frame=Frame(CubeState(),hint=mesh,label=logical)
                assertEquals(logical,frame.label)
                assertEquals(g.physical(f),frame.hint!!.face)
                assertEquals(g.centers.turn(logical),CubeState().turn(mesh).apply(g.turns))
                assertEquals(logical,trainer.fromPhysical(mesh))
            }
        }
    }

    @Test fun oppositeAndCancelledDoublesAreRecoverable() {
        for(f in FACES) {
            val start=Move(f)
            val opposite=Move(FACES[(FACES.indexOf(f)+3)%6])
            val t=AlgorithmTrainerEngine(listOf(start),true)
            assertFalse(t.input(opposite))
            assertEquals(if(f in "UD") 'x' else 'y',t.oppositeAxis)
            assertTrue(t.input(opposite.inverse()))
            assertNull(t.oppositeAxis)
            for(q in listOf(1,3)) {
                val half=Move(f,q)
                val d=AlgorithmTrainerEngine(listOf(Move(f,2)),true)
                assertTrue(d.input(half))
                assertFalse(d.input(half.inverse()))
                assertFalse(d.half || d.wrong)
                assertEquals(Move(f,2),d.next)
                assertEquals(1,d.mistakes)
                assertTrue(d.input(half))
                assertTrue(d.input(half))
                assertTrue(d.done)
            }
        }
    }

    @Test fun solveAfterAllFourLandingsWithLayerSlips()=runBlocking {
        val file=File(System.getProperty("cubeflow.root"),"app/src/main/assets/algorithms.json")
        val catalog=LessonCatalog(json.decodeFromString<List<Algorithm>>(file.readText()))
        val rng=Random(167)
        val origin=Quaternion.angle(Y,-96f)
        for(method in Method.entries) for(front in listOf("x2","z2","x2 y","x2 y'")) {
            for(slip in listOf("","L","R'","L R L' R'")) {
                val gyro=GyroReference()
                gyro.sample(origin)
                val landing=gripFor('=',moves(front))
                gyro.sample(origin*Quaternion.angle(X,12f)*landing.pose)
                val held=requireNotNull(gyro.matchingSetupGrip(gripFor('='),'U'))
                assertEquals(landing,held)
                var actual=randomState(rng).apply(moves(slip))
                var grip=held
                val plan=catalog.plan(actual.apply(grip.turns),method,physical=true,gyro=true,study=Study(gyroLse=true))
                assertNotEquals("SETUP",plan.first().stage)
                for(step in plan) {
                    val t=AlgorithmTrainerEngine(step.turns,true)
                    t.setGrip(grip.turns)
                    for(turn in step.turns.flatMap { it.components() }) {
                        if(turn.face in "xyz") {
                            gyro.capture()
                            gyro.sample(origin*turn.pose()*grip.pose)
                            assertTrue(gyro.gyroStep(turn,grip.pose))
                            grip=gripFor('=',grip.turns+turn)
                            assertTrue(t.input(turn))
                        } else {
                            val physical=turn.copy(face=grip.physical(turn.face))
                            val packets=if(turn.q==2) List(2){ physical.copy(q=3) } else listOf(physical)
                            for(packet in packets) {
                                actual=actual.turn(packet)
                                assertTrue(t.input(t.fromPhysical(packet)))
                            }
                        }
                    }
                    assertTrue(t.done && !t.wrong)
                    assertEquals(step.finish,actual.apply(grip.turns).centered())
                }
                assertTrue("$method $front $slip",actual.isSolved())
            }
        }
    }
}
