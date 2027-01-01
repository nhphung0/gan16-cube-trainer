package vn.cubeflow

import org.junit.Assert.*
import org.junit.Test

class HistoryPacketTest {
    private fun live(gen: Int,serial: Int,stamp: Int): ByteArray {
        val bytes=ByteArray(20)
        val base=if(gen==3) 3 else 2
        (if(gen==3) byteArrayOf(0x55,1,7) else byteArrayOf(1,7)).copyInto(bytes)
        repeat(4) { bytes[base+it]=(stamp ushr (8*it)).toByte() }
        bytes[base+4]=serial.toByte()
        bytes[base+5]=(serial shr 8).toByte()
        bytes[base+6]=32 // R
        return bytes
    }
    private fun history(gen: Int,start: Int,turns: Int): ByteArray {
        val bytes=if(gen==3) byteArrayOf(0x55,6,2) else byteArrayOf(0xD1.toByte(),2)
        return (bytes+byteArrayOf(start.toByte(),turns.toByte())).copyOf(if(gen==3) 16 else 20)
    }
    @Test fun gen3And4InterpolateWithoutDuplicates() {
        for(gen in 3..4) {
            val p=GanProtocol(gen)
            p.confirmState(Packet.State(solvedFaces,0))
            assertEquals(1,p.parse(live(gen,1,100),20).size)
            assertTrue(p.parse(live(gen,3,300),220).isEmpty())
            assertEquals(HistoryWindow(3,2),p.window)
            val cmd=p.window!!.command(gen)
            assertEquals(if(gen==3) 16 else 20,cmd.size)
            val prefix=if(gen==3) byteArrayOf(0x68,3) else byteArrayOf(0xd1.toByte(),4)
            assertArrayEquals(prefix+byteArrayOf(3,0,2,0),cmd.copyOf(6))
            assertTrue(p.parse(live(gen,4,400),320).isEmpty())
            val reply=history(gen,3,0xa3) // R, U inverse
            val events=p.parse(reply,340).filterIsInstance<Packet.Twist>().map { it.event }
            assertEquals(moves("U' R R"),events.map { it.move })
            assertEquals(listOf(2,3,4),events.map { it.moveCnt })
            assertEquals(listOf(200L,300L,400L),events.map { it.time })
            assertNull(p.window)
            assertTrue(p.parse(reply,341).isEmpty())
            assertTrue(p.parse(live(gen,2,200),342).isEmpty())
        }
    }
    @Test fun historyNeverCrossesSerialBoundary() {
        for(gen in 3..4) {
            val p=GanProtocol(gen)
            p.confirmState(Packet.State(solvedFaces,253))
            p.parse(live(gen,254,100),10)
            p.parse(live(gen,257,400),310)
            assertEquals(HistoryWindow(255,2),p.window)
            val before=p.parse(history(gen,255,0x2a),311)
            assertEquals(255,(before.single() as Packet.Twist).event.moveCnt)
            assertEquals(HistoryWindow(1,2),p.window)
            val after=p.parse(history(gen,1,0xa6),312).filterIsInstance<Packet.Twist>()
            assertEquals(listOf(256,257),after.map { it.event.moveCnt })
            assertEquals(moves("F R"),after.map { it.event.move })
            assertNull(p.window)
            p.confirmState(Packet.State(solvedFaces,255))
            assertFalse(p.missed(0))
            assertTrue(p.missed(1))
            assertEquals(HistoryWindow(1,2),p.window)
            assertEquals(2,p.parse(history(gen,1,0xa2),500).size)
        }
    }
    @Test fun lateLivePacketFillsGapBeforeHistoryReply() {
        val p=GanProtocol(4)
        p.confirmState(Packet.State(solvedFaces,10))
        assertTrue(p.parse(live(4,12,300),40).isEmpty())
        val request=requireNotNull(p.window)
        val turns=p.parse(live(4,11,200),60).filterIsInstance<Packet.Twist>()
        assertEquals(listOf(11,12),turns.map { it.event.moveCnt })
        assertNull(p.window)
        assertTrue(p.parse(history(4,request.start,0xa2),120).isEmpty())
    }

    @Test fun validationAndModels() {
        for(gen in 2..4) {
            assertFalse(validateDecrypted(gen,ByteArray(15)))
            assertFalse(validateDecrypted(gen,ByteArray(20)))
        }
        for(type in listOf(1,2,4,5,9)) {
            val invalid=ByteArray(20) { if(type==1) 0 else -1 }.apply { this[0]=(type shl 4).toByte() }
            assertFalse(validateDecrypted(2,invalid))
            assertTrue(GanProtocol(2).parse(invalid,10).isEmpty())
        }
        for(gen in 3..4) {
            val bad=live(gen,12,50).apply { this[if(gen==3) 9 else 8]=63 }
            assertFalse(validateDecrypted(gen,bad))
        }
        assertTrue(isGan251Device("GAN251ui-CC"))
        assertTrue(isGan251Device("GANic251_0123"))
        assertFalse(isGan251Device("GAN16ui_FF89"))
        val address="01:02:03:04:05:06"
        val plain=command(2,Request.STATE)
        val encoded=GanCipher(address,"AiCube-123").encode(plain)
        assertFalse(encoded.contentEquals(GanCipher(address).encode(plain)))
        assertArrayEquals(plain,GanCipher(address,"AiCube").decode(encoded))
    }
}
