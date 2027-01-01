package vn.cubeflow

import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    private val fixture=File(System.getProperty("cubeflow.root"), "docs/ble-reference/captures").listFiles()!!.first { "GAN16ui" in it.name }
    private val doc=json.parseToJsonElement(fixture.readText()).jsonObject
    private val cipher=GanCipher(doc.getValue("device").jsonObject.str("mac"))
    private fun JsonObject.str(key: String) = getValue(key).jsonPrimitive.content
    private fun packets()=doc.getValue("traffic").jsonArray.map { it.jsonObject }.filter { it.str("op")=="notify" }.map {
        val bytes=it.str("data").chunked(2).map { b -> b.toInt(16).toByte() }.toByteArray()
        val raw=cipher.decode(bytes)
        assertArrayEquals(bytes,cipher.encode(raw))
        raw
    }
    @Test fun replayGan16() {
        val protocol=GanProtocol(4)
        // Recorder starts collecting public events only after its connection probe.
        val pre=doc.getValue("traffic").jsonArray.map { it.jsonObject }
            .takeWhile { it["data"]?.jsonPrimitive?.content!="connected" }.count { it.str("op")=="notify" }
        val decoded=packets().map { protocol.parse(it,0) }
        assertEquals(solvedFaces,decoded.take(pre).flatten().filterIsInstance<Packet.State>().single().faces)
        val result=decoded.drop(pre).flatten()
        val events=doc.getValue("events").jsonArray.map { it.jsonObject.getValue("event").jsonObject }
        fun eventsOf(type: String)=events.filter { it.str("type")==type }
        val turns=result.filterIsInstance<Packet.Twist>().map { it.event }
        assertEquals(eventsOf("MOVE").map { it.str("move") },turns.map { it.move.toString() })
        assertEquals(eventsOf("MOVE").map { it.str("cubeTimestamp").toLong() },turns.map { it.time })
        assertEquals(eventsOf("MOVE").map { it.str("serial").toInt() },turns.map { it.moveCnt })
        assertEquals(eventsOf("BATTERY").map { it.str("batteryLevel").toInt() },result.filterIsInstance<Packet.Power>().map { it.level })
        assertEquals(eventsOf("FACELETS").map { it.str("facelets") },result.filterIsInstance<Packet.State>().map { it.faces })
        val gyro=result.filterIsInstance<Packet.Tilt>()
        assertEquals(eventsOf("GYRO").size,gyro.size)
        eventsOf("GYRO").forEachIndexed { i,evt ->
            val q=json.decodeFromJsonElement<Quaternion>(evt.getValue("quaternion"))
            assertEquals(q,gyro[i].q)
        }
    }
    @Test fun gan16FullFaceAndGyroSync() {
        val protocol=GanProtocol(4)
        var cube=CubeState()
        var snapshots=0
        var reference: Quaternion?=null
        var poses=0
        for(packet in packets().flatMap { protocol.parse(it,0) }) when(packet) {
            is Packet.Twist -> cube=cube.turn(packet.event.move)
            is Packet.State -> {
                assertEquals(54,packet.faces.length)
                assertEquals(cube.faces,packet.faces)
                snapshots++
            }
            is Packet.Tilt -> {
                val pose=requireNotNull(packet.q.ganToScene())
                if(reference==null) reference=pose.inverse()
                val calibrated=pose.roomPose(reference)
                if(poses++==0) assertEquals(1f,calibrated.similarity(Quaternion()),.00001f)
                assertEquals(1f,calibrated.similarity(calibrated),.00001f)
            }
            Packet.Gap -> fail("Unexpected gap")
            else -> Unit
        }
        assertTrue(snapshots>=28 && poses>=271)
        assertNull(Quaternion(0f,0f,0f,0f).ganToScene())
        assertEquals(1f,Quaternion.angle(Z,90f).ganToScene()!!.similarity(Quaternion.angle(Y,90f)),.00001f)
        assertEquals(1f,Quaternion.angle(Y,90f).ganToScene()!!.similarity(Quaternion.angle(Z,-90f)),.00001f)
    }
    @Test fun gan16WristBeforeRightTurn() {
        fun at(t: Int): Quaternion {
            val event=doc.getValue("events").jsonArray.first { it.jsonObject.str("t")==t.toString() }
            return json.decodeFromJsonElement<Quaternion>(event.jsonObject.getValue("event").jsonObject
                .getValue("quaternion")).ganToScene()!!
        }
        // Actual samples preceding R. At this heading, right-multiplying
        // the calibration would make a wrist tilt about X appear on Z.
        val delta=at(24589).roomPose(at(23733).inverse())
        assertEquals(-.247f,delta.x,.003f)
        assertEquals(-.036f,delta.y,.003f)
        assertEquals(.041f,delta.z,.003f)
    }
    @Test fun roomFrameFromGan16() {
        val events=doc.getValue("events").jsonArray.map { it.jsonObject.getValue("event").jsonObject }
        val poses=events.filter { it.str("type")=="GYRO" }
        assertEquals(271,poses.size)
        val actual=json.decodeFromJsonElement<Quaternion>(poses.first().getValue("quaternion")).ganToScene()!!
        assertTrue(actual.similarity(Quaternion.angle(Y,-60f))>.999f)
        for(origin in listOf(actual,Quaternion.angle(Y,-60f),Quaternion.angle(Y,-90f),Quaternion.angle(Z,180f))) {
            for(move in moves("x x' x2 y y' y2 z z' z2")) {
                val sensor=GyroReference()
                assertTrue(sensor.sample(origin))
                assertEquals(origin,sensor.anchor)
                assertEquals(origin.inverse(),sensor.offset)
                val room=Quaternion.angle(move.axis,-90f*move.q)
                val next=origin*room
                assertFalse(sensor.gyroStep(move))
                assertFalse(sensor.sample(next))
                assertTrue(sensor.goal(move).similarity(next)>.999f)
                assertTrue(sensor.gyroStep(move))
                assertTrue(sensor.anchor.similarity(next)>.999f)
                val sample=next.roomPose(sensor.offset)
                assertTrue(sample.similarity(room)>.999f)
                assertEquals(CubeState().turn(move),CubeState().apply(sample.grip()))
                sensor.center()
                assertTrue(sensor.live.roomPose(sensor.offset).similarity(Quaternion())>.999f)
                assertEquals(sample,sample.roomPose(sensor.offset,replaying=true))
            }
        }
    }
    @Test fun snapshotBeforeMoveDoesNotConsumeSerial() {
        val all=packets()
        val first=all.first { it[0]==0xed.toByte() }
        val turn=all.first { it[0]==1.toByte() }
        val protocol=GanProtocol(4)
        val initial=protocol.parse(first,0).single() as Packet.State
        val future=first.copyOf()
        future[2]=(initial.serial+1).toByte()
        protocol.parse(future,1)
        assertTrue(protocol.parse(turn,2).first() is Packet.Twist)
        assertTrue(protocol.parse(turn,3).isEmpty())
    }
    @Test fun advertisedAddress() {
        val bytes=byteArrayOf(1,2,3,6,5,4,3,2,1,7)
        assertEquals("01:02:03:04:05:06",ganAddress(0x1201,bytes))
        assertNull(ganAddress(2,bytes))
        assertNull(ganAddress(1,ByteArray(6)))
        assertNull(ganAddress(1,ByteArray(3)))
    }
    @Test fun replayGen2() {
        val captures=requireNotNull(fixture.parentFile).listFiles()!!.filter { "gan-gen2" in it.name }
        assertEquals(3,captures.size)
        for(f in captures) {
            val data=json.parseToJsonElement(f.readText()).jsonObject
            val key=GanCipher(data.getValue("device").jsonObject.str("mac"))
            val p=GanProtocol(2)
            val actual=data.getValue("traffic").jsonArray.map { it.jsonObject }
                .filter { it.str("op")=="notify" }
                .flatMap {
                    val decoded=key.decode(it.str("data").chunked(2).map { hex -> hex.toInt(16).toByte() }.toByteArray())
                    p.parse(decoded,it.str("t").toLong())
                }
            val expected=data.getValue("events").jsonArray.map { it.jsonObject.getValue("event").jsonObject }
            assertEquals(f.name,expected.filter { it.str("type")=="MOVE" }.map { it.str("move") },
                actual.filterIsInstance<Packet.Twist>().map { it.event.move.toString() })
            assertEquals(expected.first { it.str("type")=="FACELETS" }.str("facelets"),
                actual.filterIsInstance<Packet.State>().first().faces)
            assertEquals(expected.last { it.str("type")=="BATTERY" }.str("batteryLevel").toInt(),
                actual.filterIsInstance<Packet.Power>().last().level)
        }
    }
    @Test fun gen3ResetAndCounterWrap() {
        val state=ByteArray(20)
        fun setBits(at: Int,n: Int,value: Int) {
            for(i in 0 until n) {
                val index=(at+i)/8
                val bit=(value shr (n-1-i)) and 1
                state[index]=(state[index].toInt() or (bit shl (7-(at+i)%8))).toByte()
            }
        }
        setBits(0,8,0x55)
        setBits(8,8,2)
        setBits(16,8,14)
        setBits(24,8,255)
        repeat(7) { setBits(40+it*3,3,it) }
        repeat(11) { setBits(77+it*4,4,it) }
        val p=GanProtocol(3)
        assertEquals(Packet.State(solvedFaces,255),p.parse(state,0).single())
        val turn=byteArrayOf(0x55,1,7,42,0,0,0,0,1,0x60).copyOf(20)
        assertEquals(Packet.Twist(CubeMoveEvent(Move('R',3),42,256)),p.parse(turn,0).single())
        assertEquals(16,command(3,Request.RESET).size)
        assertEquals(20,command(4,Request.RESET).size)
    }
    @Test fun gapNeedsSnapshot() {
        val protocol=GanProtocol(4)
        val all=packets()
        val initial=all.first { it[0]==0xed.toByte() }
        val moves=all.filter { it[0]==1.toByte() }
        protocol.parse(initial,0)
        val beyondHistory=moves[1].copyOf().apply { this[6]=(this[6]+20).toByte() }
        assertTrue(protocol.parse(beyondHistory,1).contains(Packet.Gap))
        protocol.parse(initial,2)
        assertTrue(protocol.parse(moves[0],3).first() is Packet.Twist)
        assertTrue(protocol.parse(moves[0],4).isEmpty())
    }
}
