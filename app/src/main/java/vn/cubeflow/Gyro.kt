package vn.cubeflow

/** All writes are on the main thread. Commit the inverse and anchor before publishing a sample. */
internal class GyroReference {
    var live=Quaternion()
        private set
    var offset=Quaternion()
        private set
    var anchor=Quaternion()
        private set
    private var first=true
    fun sample(pose: Quaternion): Boolean {
        live=pose
        if(!first) return false
        center()
        return true
    }
    fun center() {
        first=false
        offset=live.inverse()
        capture()
    }
    fun capture() { anchor=live }
    fun align(held: Quaternion) {
        first=false
        offset=held*live.inverse()
        capture()
    }
    // IMU samples include the startup heading on the left. Express the
    // requested hand-axis rotation in the cube's local axes before applying it.
    fun goal(next: Move,held: Quaternion=Quaternion())=
        anchor*held.inverse()*Quaternion.angle(next.axis,-90f*next.q)*held
    fun gyroStep(next: Move,held: Quaternion=Quaternion()): Boolean {
        val target=goal(next,held)
        if(live.similarity(target)<=.94f) return false
        anchor=target
        return true
    }

    // Only a center-placement step allows a free choice of front face.
    fun matchingSetupGrip(held: Grip,targetBottom: Char): Grip? {
        val origin=anchor*held.pose.inverse()
        return allGrips.firstOrNull {
            it.bottom==targetBottom && live.similarity(origin*it.pose)>.94f
        }
    }
}

// Optional per-firmware remap, after ganToScene. The normal GAN profile is identity.
internal fun Quaternion.axes(flags: Int): Quaternion {
    val a=if(flags and 8!=0) Quaternion(x,z,-y,w) else this
    return Quaternion(if(flags and 1!=0) -a.x else a.x,
        if(flags and 2!=0) -a.y else a.y,if(flags and 4!=0) -a.z else a.z,w)
}

internal fun Quaternion.roomPose(offset: Quaternion,replaying: Boolean=false)=
    if(replaying) this else offset*this

internal fun Quaternion.grip()=allGrips.maxBy { similarity(it.pose) }.turns
