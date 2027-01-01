package vn.cubeflow

import androidx.core.graphics.toColorInt

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.core.view.WindowCompat
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.semantics.*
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
            val dark=themeDark(p.theme)
            val view=LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window,view).apply {
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
            }
            DisposableEffect(p.keepScreenOn) {
                val flag=android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if(p.keepScreenOn) window.addFlags(flag) else window.clearFlags(flag)
                onDispose { window.clearFlags(flag) }
            }
            LaunchedEffect(p.portrait) {
                requestedOrientation=if(p.portrait) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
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
                FlatTheme(p.theme) { Dashboard(session,p) }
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
    var destination by rememberSaveable { mutableIntStateOf(-1) }
    BackHandler(s.tab==1 && s.race.mode in listOf(StageMode.INSPECTION,StageMode.RUNNING)) {
        destination=s.tab
    }
    fun navigate(i: Int) {
        if(i!=s.tab && s.race.mode in listOf(StageMode.INSPECTION,StageMode.RUNNING)) destination=i
        else s.switch(i)
    }
    val stage: @Composable ()->Unit = { Stage(s,p) { colors=true } }
    val workspace: @Composable ()->Unit = {
        Column(Modifier.fillMaxSize().padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Segments(listOf(str(R.string.learn),str(R.string.solve),str(R.string.history),str(R.string.settings)),s.tab) { navigate(it) }
            key(s.tab) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    when(s.tab) {
                        0 -> LearningPanel(s,p)
                        1 -> TimerPanel(s,p)
                        2 -> HistoryPanel(s)
                        3 -> Preferences(s,p) { colors=true }
                    }
                }
                if(s.virtual && s.tab<2) Pad(s)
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
            Label(str(R.string.abandon),size=20,bold=true)
            Label(str(R.string.leave_info),size=14,color=ink.muted)
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Action(str(R.string.cancel)) { destination=-1 }
                Action(str(R.string.leave),tint=ink.bad) {
                    if(destination==s.tab) {
                        s.race.stop()
                        s.show(s.frame.state)
                    } else s.switch(destination)
                    destination=-1
                }
            }
        }
    }
    UpdateSheet(s)
    if(s.bluetoothOpen) BluetoothPanel(s,p)
    if(colors) ColorPicker(s,p) { colors=false }
}
@Composable private fun Stage(s: Session,p: Settings,colors: () -> Unit) {
    val dark=themeDark(p.theme)
    var behind by remember { mutableStateOf(false) }
    val host=LocalView.current
    val gl=remember(host) { CubeGLSurfaceView(host.context) }
    DisposableEffect(gl) {
        gl.onRear={ behind=it }
        s.bind(gl)
        onDispose { gl.onRear={}; if(s.gl===gl) s.gl=null }
    }
    LifecycleResumeEffect(gl) { gl.onResume(); onPauseOrDispose { gl.onPause() } }
    Box(Modifier.fillMaxSize().background(ink.stage)) {
        key(gl) {
            AndroidView(factory={ gl }, modifier=Modifier.fillMaxSize(),
                update={ it.style(p,dark) })
        }
        ConnectionBadge(s,Modifier.align(Alignment.TopStart).padding(start=8.dp,top=6.dp,end=if(s.frame.hint!=null) 76.dp else 8.dp))
        val g=if(s.tab==0) s.guide else s.race.guide
        val hint=s.frame.label
        if(hint!=null && s.replayFrame==null) {
            Column(Modifier.align(Alignment.TopEnd).padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Label((if(s.frame.wrong) "↶ " else "")+hint.badgeText()+(if(g?.half==true) " ½" else ""),size=16,
                    color=Color.White,bold=true,modifier=Modifier.background(if(s.frame.wrong) ink.bad else ink.blue,pill)
                        .padding(horizontal=9.dp,vertical=5.dp),mono=true)
                if(behind) Label(str(R.string.back_side),size=11,color=ink.muted,bold=true)
            }
        }
        StageControls(p,Modifier.align(Alignment.BottomCenter)) { index ->
            when(index) {
                0 -> gl.peek()
                1 -> gl.home()
                2 -> s.calibrate()
                3 -> colors()
                else -> s.data.edit { it.copy(masking=!it.masking) }
            }
        }
    }
}
@Composable private fun Pad(s: Session) {
    val group=s.padGroup
    val expanded=s.padExpanded
    Column(Modifier.fillMaxWidth().background(ink.card,tileShape).padding(4.dp),
        verticalArrangement=Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            val m=s.frame.hint
            if(m!=null) Action(str(R.string.next_move)+"  "+m.badgeText(),Modifier.weight(1f),true,
                if(s.frame.wrong) ink.bad else ink.blue) { s.data.mock.turn(m) }
            else Label(str(R.string.turn),size=13,color=ink.muted,bold=true,modifier=Modifier.weight(1f))
            if(expanded && m==null) {
                listOf("X" to X,"Y" to Y,"Z" to Z).forEach { (text,axis) ->
                    Label("↻$text",size=12,color=ink.blue,bold=true,modifier=Modifier.clickable {
                        val mock=s.data.mock
                        mock.gyro.value=Quaternion.angle(axis,15f)*mock.gyro.value
                    }.padding(vertical=11.dp))
                }
            }
            if(expanded) Action(listOf(str(R.string.pad1),str(R.string.pad2),str(R.string.pad3))[group]+" ↻") {
                s.padGroup=(group+1)%3
            }
            Action(str(if(expanded) R.string.pad_hide else R.string.pad_expand)) { s.padExpanded=!expanded }
        }
        if(expanded) {
            val faces=listOf("RULFDB","rulfdb","MESxyz")[group]
            for(q in listOf(1,3,2)) Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                faces.forEach { f ->
                    val m=Move(f,q)
                    val active=m==s.frame.hint
                    val tint=if(active && s.frame.wrong) ink.bad else if(active) ink.good else ink.blue
                    Box(Modifier.weight(1f).height(33.dp).clip(tileShape).background(tint.copy(alpha=.1f))
                        .clickable { s.data.mock.turn(m) },contentAlignment=Alignment.Center) {
                        Label(m.toString(),size=15,color=tint,bold=true,mono=true)
                    }
                }
            }
        }
    }
}
@Composable private fun Preferences(s: Session,p: Settings,colors: ()->Unit) {
    CardBox {
        Label(str(R.string.settings),size=20,bold=true)
        Segments(listOf("Tiếng Việt","English"),if(p.language=="vi") 0 else 1) { i ->
            s.data.edit { it.copy(language=if(i==0) "vi" else "en") }
        }
        Option(str(R.string.vibrate),p.vibration) { b -> s.data.edit { it.copy(vibration=b) } }
        Option(str(R.string.sound),p.sound) { b -> s.data.edit { it.copy(sound=b) } }
        Option(str(R.string.inspect),p.inspection) { b -> s.data.edit { it.copy(inspection=b) } }
        Action(str(R.string.colors),onClick=colors)
    }
    VisualPreferences(s,p)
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
            Label(str(R.string.colors),size=20,bold=true)
            Segments(listOf(str(R.string.standard),str(R.string.minions),str(R.string.custom)),p.scheme) { i ->
                s.data.edit { it.copy(scheme=i) }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                p.palette.forEachIndexed { i,h ->
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.clickable { face=i }) {
                        Box(Modifier.size(38.dp).border(if(face==i) 2.dp else 1.dp,if(face==i) ink.blue else ink.border,CircleShape)
                            .padding(4.dp).background(Color("#$h".toColorInt()),CircleShape))
                        Label(FACES[i].toString(),size=12)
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
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Color("#$h".toColorInt()))
                        .border(1.dp,ink.border,CircleShape).clickable { choose(h) })
                }
            }
            Option(str(R.string.gloss),p.gloss) { b -> s.data.edit { it.copy(gloss=b) } }
            Option(str(R.string.badge),p.badge) { b -> s.data.edit { it.copy(badge=b) } }
            Action(str(R.string.close),Modifier.fillMaxWidth(),true,onClick=close)
        }
    }
}
