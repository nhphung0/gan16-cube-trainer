package vn.cubeflow

// GAN Gen3/4 history uses odd starting serials and two turns per byte, newest first.
// See docs/ble-reference/src/gan-cube-protocol.ts (MIT).
internal data class HistoryWindow(val start: Int,val count: Int) {
    fun command(gen: Int): ByteArray {
        require(gen==3 || gen==4)
        val header=if(gen==3) byteArrayOf(0x68,3) else byteArrayOf(0xD1.toByte(),4)
        return (header+byteArrayOf(start.toByte(),0,count.toByte(),0)).copyOf(if(gen==3) 16 else 20)
    }
}

internal class GanHistory {
    private val buffered=mutableMapOf<Int,CubeMoveEvent>()
    private var last=-1
    val needsState get()=last<0
    private var high=-1
    private var previous: Long?=null
    private var received=0L
    private fun distance(serial: Int)=(serial-last) and 255
    fun reset(serial: Int,now: Long=0L) {
        received=now
        last=serial
        high=serial
        buffered.clear()
        previous=null
    }
    fun missed(serial: Int): Boolean {
        if(last<0 || distance(serial) !in 1..16 || (serial and 255)==0) return false
        if(distance(serial)>distance(high)) high=serial
        return true
    }
    val window: HistoryWindow? get() {
        val depth=buffered.values.minOfOrNull { distance(it.moveCnt) } ?: distance(high)
        if(last<0 || depth==0) return null
        val first=(last+1) and 255
        // Split at 255. Reading beyond it returns spurious D moves on some firmware.
        val head=first+depth-1
        val end=(if(buffered.isEmpty()) head else head-1).coerceIn(first,255) or 1
        return HistoryWindow(end,end-(first and 254)+1)
    }
    fun live(event: CubeMoveEvent,now: Long,out: MutableList<Packet>) {
        val d=distance(event.moveCnt)
        if(last>=0 && (d==0 || d>127)) return
        if(last<0 || d>17) {
            reset(-1)
            out+=Packet.Gap
            return
        }
        if(d>distance(high)) high=event.moveCnt
        buffered[event.moveCnt and 255]=event
        flush(now,out)
    }
    fun history(b: Bits,offset: Int,length: Int,now: Long,out: MutableList<Packet>) {
        val request=window ?: return
        if(length<2 || offset+8*length>b.raw.size*8) return
        val start=b.read(offset)
        if(start!=request.start) return
        val count=minOf((length-1)*2,request.count)
        for(i in 0 until count) {
            val serial=start-i
            val d=distance(serial)
            if(d !in 1..distance(high) || serial in buffered) continue
            val face=listOf(1,5,3,0,4,2).indexOf(b.read(offset+8+4*i,3))
            if(face<0) continue
            val m=Move(FACES[face],1+2*b.read(offset+11+4*i,1))
            buffered[serial]=CubeMoveEvent(m,-1,(last+d) and 65535)
        }
        flush(now,out)
    }
    private fun flush(now: Long,out: MutableList<Packet>) {
        val estimatedEnd=(previous ?: 0L)+(now-received).coerceAtLeast(1)
        while(last>=0 && distance(high)>0) {
            val key=(last+1) and 255
            val next=buffered[key] ?: break
            val prev=previous
            val time=if(next.time>=0) next.time else {
                val after=buffered.values.filter { it.time>=0 }.minByOrNull { distance(it.moveCnt) }
                // Only interpolate between device timestamps. For a trailing loss
                // use elapsed host time since the last known packet as an estimate.
                val n=after?.let { distance(it.moveCnt) } ?: distance(high)
                val end=after?.time ?: estimatedEnd
                val start=prev ?: (end-(now-received).coerceIn(1,end.coerceAtLeast(1))).coerceAtLeast(0)
                start+(end-start)/n
            }
            val emitted=next.copy(time=maxOf(time,prev ?: 0))
            buffered.remove(key)
            previous=emitted.time
            if(next.time>=0 || key==(high and 255)) received=now
            last=emitted.moveCnt
            out+=Packet.Twist(emitted)
        }
    }
}
