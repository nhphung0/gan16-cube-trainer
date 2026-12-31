package vn.cubeflow

import kotlinx.coroutines.flow.*

data class CubeMoveEvent(val move: Move, val time: Long, val moveCnt: Int)
enum class ConnectionState { DISCONNECTED, SCANNING, CONNECTING, CONNECTED, ERROR }
interface SmartCubeConnection {
    val moves: Flow<CubeMoveEvent>
    val gyro: Flow<Quaternion>
    val facelets: Flow<String>
    val battery: StateFlow<Int?>
    val connectionState: StateFlow<ConnectionState>
}
class MockGanCubeConnection : SmartCubeConnection {
    override val moves = MutableSharedFlow<CubeMoveEvent>(extraBufferCapacity = 128)
    override val gyro = MutableStateFlow(Quaternion())
    override val facelets = MutableSharedFlow<String>(extraBufferCapacity = 4)
    override val battery = MutableStateFlow<Int?>(100)
    override val connectionState = MutableStateFlow(ConnectionState.CONNECTED)
    private var serial = 0
    fun turn(move: Move) = moves.tryEmit(CubeMoveEvent(move, android.os.SystemClock.elapsedRealtime(), ++serial))
}
