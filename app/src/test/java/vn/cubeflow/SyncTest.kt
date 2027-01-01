package vn.cubeflow

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SyncTest {
    @Test fun earlyOrLateSnapshotKeepsLesson()=runBlocking {
        val lesson=AlgorithmTrainerEngine(moves("R U"))
        val updates=mutableListOf<Packet.State>()
        val sync=FaceSync(this) { updates+=it }
        val initial=CubeState()
        val r=Move('R')
        val after=initial.turn(r)
        sync.snapshot(Packet.State(initial.faces,255),true)
        sync.snapshot(Packet.State(after.faces,0),false)
        assertEquals(1,updates.size)
        sync.turn(CubeMoveEvent(r,30,0))
        lesson.input(r)
        sync.snapshot(Packet.State(initial.faces,255),false)
        delay(350)
        assertEquals(1,updates.size)
        assertEquals(Move('U'),lesson.next)
        val u=Move('U')
        val end=after.turn(u)
        sync.snapshot(Packet.State(end.faces,1),false)
        assertEquals(1,updates.size)
        delay(350)
        assertEquals(2,updates.size)
        val missing=after.singleTurnTo(updates.last().faces)
        assertEquals(u,missing)
        assertTrue(lesson.input(requireNotNull(missing)))
        assertTrue(lesson.done)
        sync.snapshot(Packet.State(initial.faces,4),true)
        assertEquals(3,updates.size)
        assertNull(initial.singleTurnTo(end.faces))
    }
    @Test fun rapidTurnsSurviveHintChanges() {
        val q=TurnQueue()
        var state=CubeState()
        val seq=moves("R U R' U' x2 M E S L F D B")
        val frames=seq.map { m ->
            state=state.turn(m)
            Frame(state,m)
        }
        q.offer(frames.first())
        assertTrue(q.advance(0,200))
        assertFalse(q.advance(50_000_000,200))
        assertEquals(.25f,q.progress,.001f)
        q.offer(frames.first().copy(move=null,hint=Move('B'),wrong=true,focus=setOf("FR")))
        assertFalse(q.advance(60_000_000,200))
        assertEquals(.30f,q.progress,.001f)
        frames.drop(1).forEach { q.offer(it) }
        assertEquals(seq.size,q.size)
        for((i,frame) in frames.withIndex()) {
            assertEquals(frame.move,q.move)
            assertEquals(frame.state,q.state)
            assertTrue(q.advance((i+1)*250_000_000L,200))
        }
        assertNull(q.move)
        assertEquals(state,q.state)
        assertEquals(0,q.size)
    }
    @Test fun defaultsAndAxisOverrides() {
        val settings=json.decodeFromString<Settings>("{}")
        assertTrue(settings.keepScreenOn)
        assertFalse(settings.centerFourU)
        val pose=Quaternion.angle(X,90f)
        assertEquals(pose,pose.axes(settings.gyroAxes))
        assertTrue(pose.inverse().similarity(pose.axes(1))>.999f)
        assertTrue(Quaternion.angle(Y,90f).similarity(Quaternion.angle(Z,90f).axes(8))>.999f)
    }
}
