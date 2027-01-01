package vn.cubeflow

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

// Port of poliva/smartcube-web-bluetooth at docs/ble-reference (MIT).
// Each overlapping 16-byte block starts with a fresh IV, including on 20-byte packets.
class GanCipher(mac: String) {
    private val salt=mac.split(':','-').map { it.toInt(16) }.reversed()
    init { require(salt.size==6 && salt.all { it in 0..255 }) }
    private fun parameters(hex: String) = hex.chunked(2).mapIndexed { i,b ->
        ((b.toInt(16)+(salt.getOrNull(i) ?: 0))%255).toByte()
    }.toByteArray()
    private val key=SecretKeySpec(parameters("01024228319116072005185442111253"),"AES")
    private val iv=IvParameterSpec(parameters("11033228210176272095781432120243"))
    private val cipher=Cipher.getInstance("AES/CBC/NoPadding")
    fun encode(bytes: ByteArray) = transform(bytes,Cipher.ENCRYPT_MODE)
    fun decode(bytes: ByteArray) = transform(bytes,Cipher.DECRYPT_MODE)
    @Synchronized private fun transform(bytes: ByteArray,mode: Int): ByteArray {
        require(bytes.size in 16..32)
        val out=bytes.copyOf()
        fun block(i: Int) {
            cipher.init(mode,key,iv)
            cipher.doFinal(out,i,16).copyInto(out,i)
        }
        if(mode==Cipher.DECRYPT_MODE && out.size>16) block(out.size-16)
        block(0)
        if(mode==Cipher.ENCRYPT_MODE && out.size>16) block(out.size-16)
        return out
    }
}

// GAN puts its address in reverse order at the end of the first 9 advertisement bytes.
internal fun ganAddress(company: Int,data: ByteArray): String? {
    if(company and 255 != 1 || data.size<6) return null
    val bytes=data.take(9).takeLast(6)
    if(bytes.all { it==0.toByte() } || bytes.all { it==(-1).toByte() }) return null
    return bytes.asReversed().joinToString(":") { "%02X".format(it.toInt() and 255) }
}

// Same coordinate frame as afedotov/gan-cube-sample. A zero packet has no orientation.
internal fun Quaternion.ganToScene(): Quaternion? =
    if(x*x+y*y+z*z+w*w < .00001f) null else Quaternion(x,z,-y,w).unit()

enum class Request { STATE, BATTERY, RESET }
fun command(gen: Int, cmd: Request): ByteArray {
    val hex=when(gen) {
        2 -> listOf("04","09","0A05397700000123456789AB")
        3 -> listOf("6801","6807","680505397700000123456789AB")
        4 -> listOf("DD0400ED","DD0400EF","D20D05397700000123456789AB")
        else -> error("GAN $gen")
    }[cmd.ordinal]
    return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray().copyOf(if(gen==3) 16 else 20)
}
sealed interface Packet {
    data class Twist(val event: CubeMoveEvent): Packet
    data class State(val faces: String,val serial: Int): Packet
    data class Tilt(val q: Quaternion): Packet
    data class Power(val level: Int): Packet
    data object Gap: Packet
    data object Offline: Packet
}
internal val corners=listOf(listOf(8,9,20),listOf(6,18,38),listOf(0,36,47),listOf(2,45,11),
    listOf(29,26,15),listOf(27,44,24),listOf(33,53,42),listOf(35,17,51))
internal val edges=listOf(listOf(5,10),listOf(7,19),listOf(3,37),listOf(1,46),listOf(32,16),listOf(28,25),
    listOf(30,43),listOf(34,52),listOf(23,12),listOf(21,41),listOf(50,39),listOf(48,14))
private class Bits(val raw: ByteArray) {
    fun read(start: Int,n: Int=8): Int {
        var value=0
        for (i in start until start+n) value=value*2+((raw[i/8].toInt() shr (7-i%8)) and 1)
        return value
    }
    fun le(start: Int,bytes: Int=2)=(0 until bytes).sumOf { read(start+8*it).toLong() shl (it*8) }
    fun pose(start: Int): Packet.Tilt {
        fun component(i: Int): Float {
            val r=read(start+i*16,16)
            return (r and 32767)/32767f*(if (r>=32768) -1 else 1)
        }
        return Packet.Tilt(Quaternion(component(1),component(2),component(3),component(0)))
    }
    fun state(offset: Int,serial: Int,gen: Int): Packet.State {
        val result=solvedFaces.toCharArray()
        fun unpack(map: List<List<Int>>,perm: Int,ori: Int,pSize: Int,oSize: Int) {
            val n=map.size
            val k=map[0].size
            val indices=MutableList(n-1) { read(offset+perm+it*pSize,pSize) }
            val orientation=MutableList(n-1) { read(offset+ori+it*oSize,oSize) }
            indices+=n*(n-1)/2-indices.sum()
            orientation+=(k-orientation.sum()%k)%k
            require(indices.sorted()==map.indices.toList() && orientation.all { it<k })
            for(i in map.indices) for(j in 0 until k)
                result[map[i][(j+orientation[i])%k]]=FACES[map[indices[i]][j]/9]
        }
        unpack(corners,0,21,3,2)
        val e=if(gen==2) 35 else 37
        unpack(edges,e,e+44,4,1)
        return Packet.State(result.concatToString(),serial)
    }
}
class GanProtocol(private val gen: Int) {
    private var last=-1
    private var stamp=0L
    private var host=0L
    private var epoch=0L
    fun confirmState(packet: Packet.State) { last=packet.serial }
    fun parse(bytes: ByteArray, now: Long): List<Packet> {
        if(bytes.size<16) return emptyList()
        val b=Bits(bytes)
        if(gen==3 && (b.read(0)!=0x55 || b.read(16)==0)) return emptyList()
        val type=when(gen) { 2 -> b.read(0,4); 3 -> b.read(8); else -> b.read(0) }
        val out=mutableListOf<Packet>()
        fun state(off: Int,serial: Int) {
            val decoded=b.state(off,serial,gen)
            // Periodic FACELETS can precede the MOVE with this serial.
            if(last<0) confirmState(decoded)
            out+=decoded
        }
        fun battery(level: Int) { if (level in 0..100) out+=Packet.Power(level) }
        fun gap() {
            last=-1
            if(Packet.Gap !in out) out+=Packet.Gap
        }
        fun turn(offset: Int) {
            val t=b.le(offset,4)
            val serial=b.le(offset+32).toInt()
            val dir=b.read(offset+48,2)
            val face=listOf(2,32,8,1,16,4).indexOf(b.read(offset+50,6))
            val diff=(serial-last) and 255
            if(last>=0 && diff==0) return
            if(last<0 || diff!=1 || dir>1 || face<0) return gap()
            if(stamp-t>0x80000000L) epoch+=0x100000000L
            stamp=t
            last=serial
            out+=Packet.Twist(CubeMoveEvent(Move(FACES[face],1+dir*2),epoch+t,serial))
        }
        when(gen) {
            2 -> when(type) {
                1 -> out+=b.pose(4)
                2 -> {
                    val serial=b.read(4)
                    val diff=(serial-last) and 255
                    if(last<0 || diff>7 || bytes.size<20) gap() else {
                        for(i in diff-1 downTo 0) {
                            val face=b.read(12+5*i,4)
                            if(face>5) { gap(); break }
                            val elapsed=b.read(47+16*i,16)
                            stamp+=if(elapsed==0) now-host else elapsed.toLong()
                            last=(serial-i) and 255
                            out+=Packet.Twist(CubeMoveEvent(Move(FACES[face],1+2*b.read(16+5*i,1)),stamp,last))
                        }
                        host=now
                    }
                }
                4 -> state(12,b.read(4))
                9 -> battery(b.read(8))
                13 -> out+=Packet.Offline
            }
            3 -> when(type) {
                1 -> turn(24)
                2 -> if(bytes.size>=17) state(40,b.le(24).toInt())
                16 -> battery(b.read(24))
                17 -> out+=Packet.Offline
            }
            4 -> when(type) {
                1 -> {
                    var off=0
                    while(off+72<=bytes.size*8 && b.read(off)==1) {
                        turn(off+16)
                        off+=72
                    }
                }
                0xed -> state(32,b.le(16).toInt())
                0xec -> out+=b.pose(16)
                0xef -> if(b.read(8) in 1 until bytes.size-1) battery(b.read(8+b.read(8)*8))
                0xea -> out+=Packet.Offline
            }
        }
        return out
    }
}
