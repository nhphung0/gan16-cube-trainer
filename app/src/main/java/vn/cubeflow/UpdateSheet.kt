package vn.cubeflow

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource as str
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable fun Updates(u: GitHubUpdateManager) {
    CardBox {
        Label("CubeFlow  "+BuildConfig.VERSION_NAME,18,bold=true)
        if(!u.checking) Action(str(R.string.check_updates)) { u.checkNow(true) }
        else LinearProgressIndicator(Modifier.fillMaxWidth())
        if(u.message!=0 && u.available==null) Label(str(u.message),14,ink.muted)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun UpdateSheet(s: Session) {
    val u=s.data.updates
    LaunchedEffect(Unit) { if(!s.requestedUpdate) { s.requestedUpdate=true; u.checkNow(false) } }
    val release=u.available ?: return
    LifecycleResumeEffect(Unit) {
        if(u.pending && s.data.app.packageManager.canRequestPackageInstalls()) u.install()
        onPauseOrDispose { }
    }
    ModalBottomSheet(onDismissRequest=u::dismiss,containerColor=ink.card,
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange={ it!=SheetValue.Hidden || u.progress<0 })) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Label("CubeFlow "+release.tag,20,bold=true)
            Label(decimal(release.apk!!.size/1048576.0)+" MB",13,ink.muted)
            Label(release.body.orEmpty(),15)
            if(u.message!=0) Label(str(u.message),14,ink.warn)
            if(u.progress>=0) {
                LinearProgressIndicator(progress={ u.progress },modifier=Modifier.fillMaxWidth())
                Label((u.progress*100).toInt().toString()+"%",14)
            } else {
                Action(str(R.string.install),Modifier.fillMaxWidth(),true) {
                    if(u.pending) u.install() else u.download()
                }
                Action(str(R.string.cancel),Modifier.fillMaxWidth(),onClick=u::dismiss)
            }
        }
    }
}
