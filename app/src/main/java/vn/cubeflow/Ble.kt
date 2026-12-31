@file:Suppress("DEPRECATION", "MissingPermission")
package vn.cubeflow

import android.Manifest.permission.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.pm.PackageManager
import android.os.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

val permissions=if(Build.VERSION.SDK_INT>=31) arrayOf(BLUETOOTH_SCAN,BLUETOOTH_CONNECT) else arrayOf(ACCESS_FINE_LOCATION)
fun Context.permitted()=permissions.all { checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED }

private class Service(val gen: Int, service: String, command: String, notify: String) {
    val id=UUID.fromString(service)
    val write=UUID.fromString(command)
    val read=UUID.fromString(notify)
}
// docs/ble-reference/src/gan-cube-definitions.ts
private val services=listOf(
    Service(4,"00000010-0000-fff7-fff6-fff5fff4fff0","0000fff5-0000-1000-8000-00805f9b34fb","0000fff6-0000-1000-8000-00805f9b34fb"),
    Service(3,"8653000a-43e6-47b7-9cb0-5fc21d4ae340","8653000c-43e6-47b7-9cb0-5fc21d4ae340","8653000b-43e6-47b7-9cb0-5fc21d4ae340"),
    Service(2,"6e400001-b5a3-f393-e0a9-e50e24dc4179","28be4a4a-cd67-11e9-a32f-2a2ae2dbcce4","28be4cb6-cd67-11e9-a32f-2a2ae2dbcce4")
)
data class Nearby(val name: String, val address: String, val advertised: String?, val device: BluetoothDevice)
class GanBleScanner(val context: Context) {
    private var active: BluetoothLeScanner?=null
    private var callback: ScanCallback?=null
    fun stop() {
        val cb=callback
        callback=null
        if(cb!=null) runCatching { active?.stopScan(cb) }
        active=null
    }
    fun start(found: (Nearby)->Unit, failed: ()->Unit) {
        stop()
        val cb=object: ScanCallback() {
            override fun onScanFailed(errorCode: Int) { if(callback===this) failed() }
            override fun onScanResult(callbackType: Int,result: ScanResult) {
                if(callback!==this || !context.permitted()) return
                val record=result.scanRecord ?: return
                val name=record.deviceName ?: result.device.name.orEmpty()
                if(listOf("GAN","MG","AiCube").none { name.startsWith(it,true) } &&
                    record.serviceUuids.orEmpty().none { u -> services.any { it.id==u.uuid } }) return
                val data=record.manufacturerSpecificData
                val mac=(0 until data.size()).firstOrNull { data.keyAt(it) and 255 == 1 && data.valueAt(it).size>=6 }?.let {
                    data.valueAt(it).take(9).takeLast(6).reversed().joinToString(":") { v -> "%02X".format(v.toInt() and 255) }
                }
                found(Nearby(name.ifBlank { "GAN" },result.device.address,mac,result.device))
            }
        }
        callback=cb
        runCatching {
            active=context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            checkNotNull(active).startScan(cb)
        }.onFailure { failed() }
    }
}

class GanBleCubeConnection(val data: AppContainer): SmartCubeConnection {
    private val context=data.app
    private val scanner=GanBleScanner(context)
    private val handler=Handler(Looper.getMainLooper())
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    override val moves=MutableSharedFlow<CubeMoveEvent>(extraBufferCapacity=128)
    override val gyro=MutableStateFlow(Quaternion())
    override val facelets=MutableSharedFlow<String>(extraBufferCapacity=16)
    override val battery=MutableStateFlow<Int?>(null)
    override val connectionState=MutableStateFlow(ConnectionState.DISCONNECTED)
    val nearby=MutableStateFlow<List<Nearby>>(emptyList())
    val name=MutableStateFlow("GAN")
    private var gatt: BluetoothGatt?=null
    private var write: BluetoothGattCharacteristic?=null
    private var service=services.first()
    private lateinit var codec: GanCipher
    private var parser=GanProtocol(4)
    private val queue=ArrayDeque<Request>()
    private var busy=false
    private var timer: Job?=null
    private var chosen: Nearby?=null
    private var target=""
    private var fallback=false
    private fun clear() {
        timer?.cancel()
        scanner.stop()
        val old=gatt
        gatt=null
        runCatching { old?.disconnect(); old?.close() }
        write=null
        battery.value=null
        queue.clear()
        busy=false
    }
    fun disconnect() {
        target=""
        nearby.value=emptyList()
        clear()
        connectionState.value=ConnectionState.DISCONNECTED
    }
    private fun fail() {
        clear()
        connectionState.value=ConnectionState.ERROR
        if(target.isNotEmpty() && context.permitted()) timer=scope.launch { delay(8000); scan(target) }
    }
    fun scan(remembered: String="") {
        clear()
        target=remembered
        if(!context.permitted()) return fail()
        connectionState.value=ConnectionState.SCANNING
        nearby.value=emptyList()
        timer=scope.launch { delay(16000); fail() }
        scanner.start({ item ->
            if(item.address==target || item.advertised==target) connect(item)
            else if(target.isBlank()) nearby.value=(nearby.value+item).distinctBy { it.address }
        },::fail)
    }
    fun connect(item: Nearby,alternative: Boolean=false) {
        clear()
        chosen=item
        fallback=alternative
        name.value=item.name
        nearby.value=emptyList()
        connectionState.value=ConnectionState.CONNECTING
        codec=GanCipher(if(alternative) item.advertised!! else item.address)
        gatt=runCatching { item.device.connectGatt(context,false,callback,BluetoothDevice.TRANSPORT_LE) }.getOrNull()
        if(gatt==null) return fail()
        timer=scope.launch {
            delay(7500)
            if(!fallback && item.advertised!=null && item.advertised!=item.address) connect(item,true)
            else fail()
        }
    }
    fun syncSolved() {
        if(connectionState.value==ConnectionState.CONNECTED) {
            enqueue(Request.RESET)
            enqueue(Request.STATE)
        }
    }
    private fun enqueue(req: Request) {
        if(req !in queue) queue.addLast(req)
        drain()
    }
    private fun drain() {
        val c=write ?: return
        if(busy || queue.isEmpty()) return
        busy=true
        val bytes=codec.encode(command(service.gen,queue.removeFirst()))
        val kind=if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE!=0)
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok=if(Build.VERSION.SDK_INT>=33) gatt?.writeCharacteristic(c,bytes,kind)==BluetoothStatusCodes.SUCCESS
            else { c.writeType=kind; c.value=bytes; gatt?.writeCharacteristic(c)==true }
        if(!ok) fail()
    }
    private fun onMain(g: BluetoothGatt,action: ()->Unit) {
        handler.post {
            if(g===gatt) try { action() } catch(_: SecurityException) { fail() }
        }
    }
    private val callback=object: BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt,status: Int,newState: Int) = onMain(g) {
            if(status!=0 || newState!=BluetoothProfile.STATE_CONNECTED || !g.discoverServices()) fail()
        }
        override fun onServicesDiscovered(g: BluetoothGatt,status: Int) = onMain(g) {
            if(status!=0) return@onMain fail()
            service=services.firstOrNull { s -> g.getService(s.id)?.let {
                it.getCharacteristic(s.write)!=null && it.getCharacteristic(s.read)!=null
            }==true } ?: return@onMain fail()
            parser=GanProtocol(service.gen)
            val svc=g.getService(service.id)
            write=svc.getCharacteristic(service.write)
            val c=svc.getCharacteristic(service.read)
            val descriptor=c.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")) ?: return@onMain fail()
            if(!g.setCharacteristicNotification(c,true)) return@onMain fail()
            val bytes=BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            val ok=if(Build.VERSION.SDK_INT>=33) g.writeDescriptor(descriptor,bytes)==BluetoothStatusCodes.SUCCESS
                else { descriptor.value=bytes; g.writeDescriptor(descriptor) }
            if(!ok) fail()
        }
        override fun onDescriptorWrite(g: BluetoothGatt,d: BluetoothGattDescriptor,status: Int) = onMain(g) {
            if(status!=0) return@onMain fail()
            enqueue(Request.STATE)
            enqueue(Request.BATTERY)
        }
        override fun onCharacteristicWrite(g: BluetoothGatt,c: BluetoothGattCharacteristic,status: Int) = onMain(g) {
            busy=false
            if(status==0) drain() else fail()
        }
        @Deprecated("API 26-32")
        override fun onCharacteristicChanged(g: BluetoothGatt,c: BluetoothGattCharacteristic) {
            c.value?.copyOf()?.let { receive(g,it) }
        }
        override fun onCharacteristicChanged(g: BluetoothGatt,c: BluetoothGattCharacteristic,value: ByteArray) {
            receive(g,value)
        }
    }
    private fun receive(g: BluetoothGatt,value: ByteArray) = onMain(g) {
        val events=runCatching { parser.parse(codec.decode(value),SystemClock.elapsedRealtime()) }.getOrNull() ?: return@onMain
        for(e in events) when(e) {
            is Packet.State -> {
                if(connectionState.value!=ConnectionState.CONNECTED) {
                    timer?.cancel()
                    connectionState.value=ConnectionState.CONNECTED
                    target=if(fallback) chosen!!.advertised!! else chosen!!.address
                    val paired=target
                    data.edit { it.copy(mac=paired) }
                    timer=scope.launch {
                        while(isActive) {
                            delay(60000)
                            try { enqueue(Request.BATTERY) } catch(_: SecurityException) { fail() }
                        }
                    }
                }
                facelets.tryEmit(e.faces)
            }
            is Packet.Twist -> moves.tryEmit(e.event)
            is Packet.Tilt -> gyro.value=e.q.unit()
            is Packet.Power -> battery.value=e.level
            Packet.Gap -> enqueue(Request.STATE)
            Packet.Offline -> fail()
        }
    }
}
