package vn.cubeflow

/** GL-thread queue. Each animation owns its destination stickers, even when
 * several moves arrive before Compose observes the latest frame. */
internal class TurnQueue {
    private val pending=ArrayDeque<Pair<Move,CubeState>>()
    private var destination=CubeState()
    var state=destination
        private set
    var move: Move?=null
        private set
    var progress=1f
        private set
    private var started=0L
    val size get()=pending.size+if(move==null) 0 else 1

    fun offer(next: Frame,reset: Boolean=false) {
        if(!reset && next.state==destination) return
        val turn=next.move
        if(!reset && turn!=null && destination.turn(turn)==next.state) {
            pending.addLast(turn to next.state)
        } else {
            pending.clear()
            state=next.state
            move=null
            progress=1f
        }
        destination=next.state
    }
    fun advance(now: Long,ms: Int): Boolean {
        var changed=false
        if(move!=null) {
            val speed=when(size) {
                1 -> 1f
                2 -> 1.3f
                3 -> 1.65f
                else -> (size*.55f).coerceAtMost(6f)
            }
            progress=((now-started)*speed/(ms.coerceIn(120,320)*1_000_000f)).coerceIn(0f,1f)
            if(progress<1f) return false
            move=null
            changed=true
        }
        if(pending.isNotEmpty()) {
            val (turn,end)=pending.removeFirst()
            move=turn
            state=end
            progress=0f
            started=now
            changed=true
        }
        return changed
    }
}
