package vn.cubeflow

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.*
import java.util.Locale

class MainActivity: ComponentActivity() {
    private val session by viewModels<Session>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val p by session.data.settings.collectAsStateWithLifecycle()
            val config=LocalConfiguration.current
            val localized=remember(config,p.language) {
                Configuration(config).apply { setLocale(Locale.forLanguageTag(p.language)) }
            }
            // Keep the Activity in the context chain for permissions, dialogs and window tokens.
            val ctx=remember(localized) {
                android.view.ContextThemeWrapper(this@MainActivity,R.style.AppTheme).apply {
                    applyOverrideConfiguration(localized)
                }
            }
            CompositionLocalProvider(LocalConfiguration provides localized, LocalContext provides ctx,
                androidx.activity.compose.LocalActivityResultRegistryOwner provides this@MainActivity) {
                FlatTheme { Dashboard(session,p) }
            }
        }
    }
}
// Compose dialogs create their own Android root. Carry the selected app language into it.
@Composable fun AppDialog(onDismissRequest: ()->Unit,content: @Composable ()->Unit) {
    val config=LocalConfiguration.current
    val context=LocalContext.current
    Dialog(onDismissRequest=onDismissRequest) {
        CompositionLocalProvider(LocalConfiguration provides config,LocalContext provides context) { content() }
    }
}
@Composable private fun Dashboard(s: Session,p: Settings) {
    var colors by remember { mutableStateOf(false) }
    var destination by remember { mutableIntStateOf(-1) }
    fun navigate(i: Int) {
        if(i!=s.tab && s.race.mode in listOf(StageMode.INSPECTION,StageMode.RUNNING)) destination=i
        else s.switch(i)
    }
    val stage: @Composable ()->Unit = { Stage(s,p) { colors=true } }
    val workspace: @Composable ()->Unit = {
        Column(Modifier.fillMaxSize().padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Segments(listOf(str(R.string.learn),str(R.string.solve),str(R.string.history),str(R.string.settings)),s.tab) { navigate(it) }
            key(s.tab) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    when(s.tab) {
                        0 -> LearningPanel(s,p)
                        1 -> TimerPanel(s)
                        2 -> HistoryPanel(s)
                        3 -> Preferences(s,p) { colors=true }
                    }
                    if(s.virtual && s.tab<2) Pad(s)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(ink.bg).safeDrawingPadding()) {
        if(maxWidth>=maxHeight) Row {
            Box(Modifier.weight(1f)) { stage() }
            Box(Modifier.fillMaxHeight().width(1.dp).background(ink.border))
            Box(Modifier.weight(2f)) { workspace() }
        } else Column {
            Box(Modifier.weight(.38f)) { stage() }
            Box(Modifier.fillMaxWidth().height(1.dp).background(ink.border))
            Box(Modifier.weight(.62f)) { workspace() }
        }
    }
    if(destination>=0) AppDialog(onDismissRequest={ destination=-1 }) {
        CardBox {
            Label(str(R.string.abandon),20,bold=true)
            Label(str(R.string.leave_info),14,ink.muted)
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Action(str(R.string.cancel)) { destination=-1 }
                Action(str(R.string.leave),tint=ink.bad) { s.switch(destination); destination=-1 }
            }
        }
    }
    UpdateSheet(s)
    if(s.bluetoothOpen) BluetoothPanel(s,p)
    if(colors) ColorPicker(s,p) { colors=false }
}
@Composable private fun Stage(s: Session,p: Settings,colors: () -> Unit) {
    val dark=isSystemInDarkTheme()
    val state by s.ble.connectionState.collectAsStateWithLifecycle()
    val context=LocalContext.current
    val gl=remember(context) { CubeGLSurfaceView(context) }
    DisposableEffect(gl) {
        s.gl=gl
        gl.gyro(s.live)
        onDispose { if(s.gl===gl) s.gl=null }
    }
    LifecycleResumeEffect(gl) { gl.onResume(); onPauseOrDispose { gl.onPause() } }
    Box(Modifier.fillMaxSize().background(ink.stage)) {
        key(gl) {
            AndroidView(factory={ gl }, modifier=Modifier.fillMaxSize().padding(top=if(state==ConnectionState.CONNECTED) 60.dp else 48.dp,bottom=47.dp),
                update={ it.present(s.replayFrame ?: s.frame,p,dark) })
        }
        ConnectionBadge(s,Modifier.align(Alignment.TopStart).padding(start=8.dp,top=6.dp,end=if(s.virtual) 56.dp else 8.dp))
        val g=if(s.tab==0) s.guide else s.race.guide
        if(g?.hint!=null && s.virtual) {
            Label((if(g.wrong) "↶ " else "")+g.hint.toString()+(if(g.half) " ½" else ""),16,Color.White,true,
                Modifier.align(Alignment.TopEnd).padding(9.dp)
                    .background(if(g.wrong) ink.bad else ink.blue,pill).padding(horizontal=10.dp,vertical=4.dp),mono=true)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(6.dp).background(ink.card,pill).border(1.dp,ink.border,pill)
            .horizontalScroll(rememberScrollState()).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically) {
            listOf(str(R.string.center),str(R.string.reset),str(R.string.colors)).forEachIndexed { i,name ->
                if(i>0) Box(Modifier.width(1.dp).height(15.dp).background(ink.border))
                Label(name,12,ink.blue,true, Modifier.clip(pill).clickable {
                    when(i) { 0 -> s.calibrate(); 1 -> gl.home(); else -> colors() }
                }.padding(horizontal=8.dp,vertical=13.dp))
            }
        }
    }
}
@Composable private fun Pad(s: Session) {
    var group by remember { mutableIntStateOf(0) }
    CardBox {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(str(R.string.turn),14,ink.muted,true,Modifier.weight(1f))
            listOf("X" to X,"Y" to Y,"Z" to Z).forEach { (name,axis) ->
                Label(str(R.string.tilt)+" "+name,12,ink.blue,true,Modifier.clickable {
                    val mock=s.data.mock
                    mock.gyro.value=Quaternion.angle(axis,15f)*mock.gyro.value
                }.padding(6.dp))
            }
        }
        Segments(listOf(str(R.string.pad1),str(R.string.pad2),str(R.string.pad3)),group) { group=it }
        val faces=listOf("RULFDB","rulfdb","MESxyz")[group]
        for(q in listOf(1,3,2)) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            faces.forEach { face ->
                val m=Move(face,q)
                Action(m.toString(),Modifier.weight(1f),tint=if(m!=s.frame.hint) ink.blue else if(s.frame.wrong) ink.bad else ink.good) { s.data.mock.turn(m) }
            }
        }
    }
}
@Composable private fun Preferences(s: Session,p: Settings,colors: ()->Unit) {
    CardBox {
        Label(str(R.string.settings),20,bold=true)
        Segments(listOf("Tiếng Việt","English"),if(p.language=="vi") 0 else 1) { i ->
            s.data.edit { it.copy(language=if(i==0) "vi" else "en") }
        }
        Option(str(R.string.vibrate),p.vibration) { b -> s.data.edit { it.copy(vibration=b) } }
        Option(str(R.string.sound),p.sound) { b -> s.data.edit { it.copy(sound=b) } }
        Option(str(R.string.inspect),p.inspection) { b -> s.data.edit { it.copy(inspection=b) } }
        Action(str(R.string.colors),onClick=colors)
    }
    Updates(s.data.updates)
}
@Composable private fun ColorPicker(s: Session,p: Settings,close: () -> Unit) {
    var face by remember { mutableIntStateOf(0) }
    var hex by remember(face,p.palette) { mutableStateOf(p.palette[face]) }
    fun choose(h: String) {
        val selected=face
        s.data.edit { it.copy(scheme=2,custom=it.palette.toMutableList().apply { set(selected,h) }) }
    }
    AppDialog(onDismissRequest=close) {
        CardBox(Modifier.verticalScroll(rememberScrollState())) {
            Label(str(R.string.colors),20,bold=true)
            Segments(listOf(str(R.string.standard),str(R.string.minions),str(R.string.custom)),p.scheme) { i ->
                s.data.edit { it.copy(scheme=i) }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                p.palette.forEachIndexed { i,h ->
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable { face=i }) {
                        Box(Modifier.size(38.dp).border(if(face==i) 2.dp else 1.dp,if(face==i) ink.blue else ink.border,CircleShape)
                            .padding(4.dp).background(Color(android.graphics.Color.parseColor("#$h")),CircleShape))
                        Label(FACES[i].toString(),12)
                    }
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(hex,{ hex=it.uppercase().filter { c -> c in "0123456789ABCDEF" }.take(6) },
                    Modifier.weight(1f),label={ Text("HEX") },singleLine=true)
                if(hex.length==6) Action(str(R.string.apply)) { choose(hex) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                (gan+listOf("FFFFFF","BF5AF2","FF2D55","28CCDD","151518")).forEach { h ->
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color(android.graphics.Color.parseColor("#$h")))
                        .border(1.dp,ink.border,CircleShape).clickable { choose(h) })
                }
            }
            Option(str(R.string.gloss),p.gloss) { b -> s.data.edit { it.copy(gloss=b) } }
            Option(str(R.string.badge),p.badge) { b -> s.data.edit { it.copy(badge=b) } }
            Action(str(R.string.close),Modifier.fillMaxWidth(),true,onClick=close)
        }
    }
}
