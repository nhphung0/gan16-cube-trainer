package vn.cubeflow

import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable fun ConnectionBadge(s: Session,modifier: Modifier) {
    val ble=s.ble
    val state by ble.connectionState.collectAsStateWithLifecycle()
    val name by ble.name.collectAsStateWithLifecycle()
    val power by ble.battery.collectAsStateWithLifecycle()
    val synced by ble.synced.collectAsStateWithLifecycle()
    val gyro by ble.gyroActive.collectAsStateWithLifecycle()
    val connected=state==ConnectionState.CONNECTED
    val title=when(state) {
        ConnectionState.DISCONNECTED -> str(R.string.connect_gan)
        ConnectionState.SCANNING -> str(R.string.scanning)
        ConnectionState.CONNECTING -> str(R.string.connecting)
        ConnectionState.CONNECTED -> name
        ConnectionState.ERROR -> str(R.string.ble_failed)
    }
    val accent=when(state) {
        ConnectionState.DISCONNECTED -> ink.blue
        ConnectionState.CONNECTED -> ink.good
        else -> ink.warn
    }
    Column(modifier.clip(tileShape).background(ink.card).border(1.dp,ink.border,tileShape)
        .clickable { s.bluetoothOpen=true }.heightIn(min=42.dp).padding(horizontal=10.dp,vertical=6.dp),
        verticalArrangement=Arrangement.Center) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(8.dp).background(accent,CircleShape))
            Label(title,size=13,color=if(connected) ink.text else accent,bold=true,modifier=Modifier.weight(1f,fill=false),lines=1)
            if(connected) Label(str(R.string.power_label)+" "+(power?.let { "$it%" } ?: "—"),size=12,
                color=if((power ?: 100)<=15) ink.bad else ink.muted,lines=1)
            Label("›",size=16,color=ink.blue,bold=true)
        }
        if(connected) Label(str(if(synced) R.string.face_status else R.string.face_wait)+"  ·  "+
            str(if(gyro) R.string.gyro_on else R.string.gyro_wait),size=12,color=ink.muted,lines=1)
    }
}

@Composable fun BluetoothPanel(s: Session,p: Settings) {
    val context=LocalContext.current
    val ble=s.ble
    val devices by ble.nearby.collectAsStateWithLifecycle()
    val state by ble.connectionState.collectAsStateWithLifecycle()
    val generation by ble.generation.collectAsStateWithLifecycle()
    val synced by ble.synced.collectAsStateWithLifecycle()
    val name by ble.name.collectAsStateWithLifecycle()
    val power by ble.battery.collectAsStateWithLifecycle()
    val connected=state==ConnectionState.CONNECTED
    val locked=s.race.mode in listOf(StageMode.INSPECTION,StageMode.RUNNING) || s.replayFrame!=null
    var problem by remember(state) { mutableStateOf<Int?>(null) }
    var confirm by remember(state) { mutableStateOf(false) }
    fun scan() {
        problem=runCatching { context.scanProblem() }.getOrElse { R.string.permissions }
        if(problem==null && !locked) s.scan()
    }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { scan() }
    fun close() { s.bluetoothOpen=false }
    AppDialog(onDismissRequest=::close) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Label(if(connected) name else str(R.string.connect_gan),size=19,bold=true,modifier=Modifier.weight(1f))
                Action(str(R.string.close)) { close() }
            }
            if(connected) {
                Label("Gen $generation  ·  "+str(R.string.power_label)+" "+(power?.let { "$it%" } ?: "—"),size=14,color=ink.muted)
                if(synced) UnfoldedNet(s.frame.state.faces,p,Modifier.width(180.dp)) else Label(str(R.string.face_wait),size=14,color=ink.warn)
                Label(str(R.string.gyro_help),size=14,color=ink.blue,bold=true)
                GyroStatus(s,p,locked)
            }
            if(locked) {
                Label(str(R.string.ble_busy),size=14,color=ink.warn)
                return@CardBox
            }
            if(!connected) {
                Label(str(R.string.pair_steps),size=14,color=ink.muted)
                val status=problem ?: when(state) {
                    ConnectionState.SCANNING -> R.string.scanning
                    ConnectionState.CONNECTING -> R.string.connecting
                    ConnectionState.ERROR -> R.string.scan_error
                    else -> null
                }
                if(status!=null) Label(str(status),size=14,color=if(problem!=null || state==ConnectionState.ERROR) ink.warn else ink.blue)
                if(problem!=null && problem!=R.string.ble_missing) Action(str(R.string.device_settings)) {
                    val intent=when(problem) {
                        R.string.ble_off -> Intent(SystemSettings.ACTION_BLUETOOTH_SETTINGS)
                        R.string.location_off -> Intent(SystemSettings.ACTION_LOCATION_SOURCE_SETTINGS)
                        else -> Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,("package:"+context.packageName).toUri())
                    }
                    runCatching { context.startActivity(intent) }
                }
                devices.forEach { item ->
                    Action(item.name+"  ·  "+item.address,Modifier.fillMaxWidth(),true) { ble.connect(item) }
                }
                if(state!=ConnectionState.CONNECTING && state!=ConnectionState.SCANNING)
                    Action(str(R.string.scan),Modifier.fillMaxWidth(),true) {
                        if(context.permitted()) scan() else ask.launch(permissions)
                    }
            } else {
                Action(str(R.string.read_faces),Modifier.fillMaxWidth(),true) { ble.readFaces() }
                Action(str(R.string.center),Modifier.fillMaxWidth()) { s.calibrate() }
            }
            if(!s.virtual) Action(str(R.string.virtual),Modifier.fillMaxWidth()) { s.simulate(); close() }
            if(connected || s.virtual) {
                if(!confirm) Action(str(R.string.sync),tint=ink.warn) {
                    if(s.virtual) { s.reset(); close() } else confirm=true
                } else {
                    Label(str(R.string.sync_info),size=14,color=ink.warn)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Action(str(R.string.cancel)) { confirm=false }
                        Action(str(R.string.sync),tint=ink.bad) { s.reset(); confirm=false }
                    }
                }
            }
        }
    }
}

@Composable private fun GyroStatus(s: Session,p: Settings,locked: Boolean) {
    val active by s.ble.gyroActive.collectAsStateWithLifecycle()
    if(!active) {
        Label(str(R.string.gyro_wait),size=13,color=ink.muted)
        return
    }
    val q by s.calibrated.collectAsStateWithLifecycle()
    val tilt=Math.toDegrees(kotlin.math.acos((1f-2f*(q.x*q.x+q.z*q.z)).coerceIn(-1f,1f).toDouble()))
    Label("qx %+.3f   qy %+.3f\nqz %+.3f   qw %+.3f".format(java.util.Locale.US,q.x,q.y,q.z,q.w),
        size=13,color=ink.text,mono=true)
    Label(str(R.string.gyro_tilt,tilt),size=13,color=ink.muted)
    if(!locked) {
        var adjust by remember { mutableStateOf(false) }
        Action(str(R.string.gyro_axes)) { adjust=!adjust }
        if(adjust) {
            Label(str(R.string.gyro_axes_help),size=13,color=ink.muted)
            listOf("X","Y","Z","Y ↔ Z").forEachIndexed { i,axis ->
                val flag=1 shl i
                Option(if(i==3) axis else str(R.string.invert_axis,axis),p.gyroAxes and flag!=0) {
                    s.changeAxes(p.gyroAxes xor flag)
                }
            }
            Action(str(R.string.gan_default)) { s.changeAxes(0) }
        }
    }
}
