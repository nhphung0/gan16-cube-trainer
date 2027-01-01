@file:Suppress("DEPRECATION")
package vn.cubeflow

import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.provider.Settings as AndroidSettings
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.serialization.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl

@Serializable data class Asset(val name: String,val size: Long,
    @SerialName("browser_download_url") val url: String,val digest: String?=null)
@Serializable data class Release(@SerialName("tag_name") val tag: String,val body: String?=null,
    val assets: List<Asset>,val draft: Boolean=false,val prerelease: Boolean=false) {
    val apk get() = assets.singleOrNull { it.name=="CubeFlow-$tag.apk" && it.size in 1L..250_000_000L }
}
fun newer(tag: String,installed: String): Boolean {
    fun parse(s: String): List<Int>? {
        val parts=s.removePrefix("v").split(".")
        if(parts.size!=3 || parts.any { it.isEmpty() || !it.all(Char::isDigit) }) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }
    val a=parse(tag) ?: return false
    val b=parse(installed) ?: return false
    return a.indices.firstOrNull { a[it]!=b[it] }?.let { a[it]>b[it] } ?: false
}
class UpdateProvider: FileProvider()
class GitHubUpdateManager(private val data: AppContainer) {
    private val app=data.app
    private val owner=BuildConfig.GITHUB_OWNER
    private val repo=BuildConfig.GITHUB_REPO
    private val client=OkHttpClient.Builder().followSslRedirects(false).build()
    private val file get()=File(app.cacheDir,"updates/CubeFlow.apk")
    var available by mutableStateOf<Release?>(null)
    var checking by mutableStateOf(false)
    var message by mutableIntStateOf(0)
    var progress by mutableFloatStateOf(-1f)
    var pending by mutableStateOf(false)
    fun checkNow(manual: Boolean) {
        if(checking || progress>=0) return
        if(owner.startsWith("<") || repo.startsWith("<")) {
            if(manual) message=R.string.unconfigured
            return
        }
        checking=true
        data.scope.launch {
            try {
                val now=System.currentTimeMillis()
                if(!manual && now-data.read().lastCheck in 0L until 21600000L) return@launch
                data.edit { it.copy(lastCheck=now) }
                val release=withContext(Dispatchers.IO) {
                    val req=requestBuilder("https://api.github.com/repos/$owner/$repo/releases/latest")
                        .header("Accept","application/vnd.github+json").build()
                    client.newCall(req).execute().use {
                        require(it.isSuccessful)
                        json.decodeFromString<Release>(it.body!!.string())
                    }
                }
                message=0
                if(!release.draft && !release.prerelease && newer(release.tag,BuildConfig.VERSION_NAME)) {
                    require(release.apk!=null)
                    available=release
                } else if(manual) message=R.string.latest
            } catch(e: Exception) {
                if(manual) message=R.string.update_failed
            } finally { checking=false }
        }
    }
    private fun requestBuilder(url: String)=okhttp3.Request.Builder().url(url).header("User-Agent","CubeFlow-Android")
    fun download() {
        val release=available ?: return
        val asset=release.apk ?: return
        if(progress>=0) return
        progress=0f
        message=0
        data.scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val url=asset.url.toHttpUrl()
                    require(url.isHttps && url.host=="github.com" &&
                        url.encodedPath=="/$owner/$repo/releases/download/${release.tag}/${asset.name}")
                    val part=File(file.parentFile,"update.part")
                    part.parentFile!!.mkdirs()
                    try {
                        val hash=MessageDigest.getInstance("SHA-256")
                        client.newCall(requestBuilder(asset.url).build()).execute().use { response ->
                            require(response.isSuccessful)
                            val input=response.body!!.byteStream()
                            val buffer=ByteArray(65536)
                            var count=0L
                            part.outputStream().use { output ->
                                while(true) {
                                    val n=input.read(buffer)
                                    if(n<0) break
                                    count+=n
                                    require(count<=asset.size)
                                    hash.update(buffer,0,n)
                                    output.write(buffer,0,n)
                                    progress=count.toFloat()/asset.size
                                }
                            }
                            require(count==asset.size)
                        }
                        asset.digest?.let { expected ->
                            val hex=hash.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                            require(expected=="sha256:$hex")
                        }
                        require(part.renameTo(file))
                        verify(release)
                    } finally { part.delete() }
                }
                install()
            } catch(e: Exception) {
                file.delete()
                message=R.string.update_failed
            } finally { progress=-1f }
        }
    }
    private fun verify(release: Release) {
        val pm=app.packageManager
        val next=checkNotNull(pm.getPackageArchiveInfo(file.path,PackageManager.GET_SIGNATURES))
        val current=pm.getPackageInfo(app.packageName,PackageManager.GET_SIGNATURES)
        require(next.packageName==app.packageName && next.versionCode>current.versionCode)
        require(next.versionName==release.tag.removePrefix("v"))
        require(!next.signatures.isNullOrEmpty() && next.signatures!!.toSet()==current.signatures!!.toSet())
    }
    fun install() {
        try {
            if(!app.packageManager.canRequestPackageInstalls()) {
                pending=true
                message=R.string.allow_install
                app.startActivity(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,("package:"+app.packageName).toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            }
            pending=false
            val uri=FileProvider.getUriForFile(app,app.packageName+".updates",file)
            app.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            available=null
            message=0
        } catch(e: Exception) {
            pending=false
            message=R.string.update_failed
        }
    }
    fun dismiss() {
        if(progress<0) { available=null; pending=false; message=0 }
    }
}
