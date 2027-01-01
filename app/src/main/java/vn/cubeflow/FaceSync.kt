package vn.cubeflow

import kotlinx.coroutines.*

/** The transport owns the serial, so delay accepting a periodic snapshot here, before
 * publishing it to the session. A MOVE can still catch up during the grace period. */
internal class FaceSync(private val scope: CoroutineScope,private val publish: (Packet.State)->Unit) {
    var recover: (Int)->Boolean={ false }
    private var pending: Job?=null
    private var current: CubeState?=null
    private var serial=-1

    fun clear() {
        pending?.cancel()
        current=null
        serial=-1
    }
    fun turn(e: CubeMoveEvent) {
        current=current?.turn(e.move)
        serial=e.moveCnt
    }
    fun snapshot(packet: Packet.State,force: Boolean) {
        fun apply() {
            serial=packet.serial
            current=CubeState(packet.faces)
            publish(packet)
        }
        // Ignore late snapshots of a turn already superseded, including counter wrap.
        fun stale()=serial>=0 && ((packet.serial-serial) and 255)>127
        if(!force && stale()) return
        pending?.cancel()
        if(force || current==null) apply()
        else if(packet.faces!=current?.faces || serial!=packet.serial) pending=scope.launch {
            delay(300)
            if(!stale() && (packet.faces!=current?.faces || serial!=packet.serial)) {
                if(!recover(packet.serial)) apply()
            }
        }
    }
}

internal fun CubeState.singleTurnTo(faces: String): Move? {
    for(face in FACES) for(q in 1..3) {
        val move=Move(face,q)
        if(turn(move).faces==faces) return move
    }
    return null
}
