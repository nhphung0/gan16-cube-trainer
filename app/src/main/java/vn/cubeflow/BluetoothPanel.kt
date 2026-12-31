package vn.cubeflow

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable fun BluetoothPanel(s: Session) {
    val ble=s.ble
    val devices by ble.nearby.collectAsStateWithLifecycle()
    val state by ble.connectionState.collectAsStateWithLifecycle()
    var denied by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        denied=!s.data.app.permitted()
        if(!denied) s.scan()
    }
    CardBox {
        Label("Bluetooth",20,bold=true)
        val info=when(state) {
            ConnectionState.DISCONNECTED -> R.string.pair_info
            ConnectionState.SCANNING -> R.string.scanning
            ConnectionState.CONNECTING -> R.string.connecting
            ConnectionState.CONNECTED -> R.string.paired
            ConnectionState.ERROR -> R.string.scan_error
        }
        Label(str(if(denied) R.string.permissions else info),14,ink.muted)
        devices.forEach { item ->
            Action(item.name+"  ·  "+item.address) { ble.connect(item) }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(state!=ConnectionState.CONNECTED) Action(str(R.string.scan),Modifier.weight(1f),true) {
                if(s.data.app.permitted()) { denied=false; s.scan() } else ask.launch(permissions)
            }
            if(!s.virtual) Action(str(R.string.virtual),Modifier.weight(1f)) { s.simulate() }
        }
        if(state==ConnectionState.CONNECTED || s.virtual) {
            if(!confirm) Action(str(R.string.sync)) { if(s.virtual) s.reset() else confirm=true }
            else {
                Label(str(R.string.sync_info),14,ink.warn)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Action(str(R.string.cancel)) { confirm=false }
                    Action(str(R.string.sync)) { s.reset(); confirm=false }
                }
            }
        }
    }
}
