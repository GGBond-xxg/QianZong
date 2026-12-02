package com.qianzong.app.data

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qianzong.app.BuildConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

object ProjectLinks {
    const val REPOSITORY="https://github.com/GGBond-xxg/QianZong"
    const val RELEASES="$REPOSITORY/releases/latest"
    const val API="https://api.github.com/repos/GGBond-xxg/QianZong/releases/latest"
}
data class AppRelease(val version:String,val notes:String,val url:String,val size:Long,val sha256:String)
object ReleaseParser {
    fun version(value:String):List<Long>?=Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)$").matchEntire(value)?.groupValues?.drop(1)?.map {it.toLongOrNull()?:return null}
    fun newer(candidate:String,current:String):Boolean {
        val a=version(candidate)?:return false;val b=version(current)?:return false
        for(i in 0..2) if(a[i]!=b[i]) return a[i]>b[i]
        return false
    }
    fun parse(json:JSONObject):AppRelease {
        require(!json.optBoolean("draft") && !json.optBoolean("prerelease")) {"update_invalid"}
        val tag=json.getString("tag_name");require(version(tag)!=null) {"update_invalid"}
        val version=tag.removePrefix("v")
        val assets=json.getJSONArray("assets")
        val apk=(0 until assets.length()).map {assets.getJSONObject(it)}.firstOrNull {it.optString("name")=="qianzong-$version.apk"}?:error("update_no_apk")
        val url=apk.getString("browser_download_url")
        require(url=="${ProjectLinks.REPOSITORY}/releases/download/$tag/qianzong-$version.apk") {"update_invalid"}
        val digest=apk.optString("digest").removePrefix("sha256:").lowercase()
        require(digest.matches(Regex("[0-9a-f]{64}"))) {"update_checksum_missing"}
        val size=apk.getLong("size");require(size in 1..150_000_000) {"update_invalid"}
        return AppRelease(version,json.optString("body").take(16000),url,size,digest)
    }
    fun validDownloadHost(url:String):Boolean=runCatching {
        val uri=URI(url)
        uri.scheme=="https" && uri.userInfo==null && uri.port in listOf(-1,443) &&
            uri.host in setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","api.github.com")
    }.getOrDefault(false)
}

open class GitHubUpdates {
    private fun open(url:String):HttpsURLConnection {
        var next=url
        repeat(6) {
            require(ReleaseParser.validDownloadHost(next)) {"update_invalid"}
            val connection=URI(next).toURL().openConnection() as HttpsURLConnection
            connection.connectTimeout=12000;connection.readTimeout=20000;connection.instanceFollowRedirects=false
            connection.setRequestProperty("User-Agent","QianZong/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("Accept",if(next.startsWith("https://api.github.com/")) "application/vnd.github+json" else "application/octet-stream")
            try {
                val code=connection.responseCode
                if(code in listOf(301,302,303,307,308)) {
                    next=URI(next).resolve(connection.getHeaderField("Location")?:error("update_invalid")).toString()
                    connection.disconnect()
                } else {
                    check(code==200) {when(code) {404->"update_unpublished";403,429->"update_rate_limit";else->"update_network"}}
                    return connection
                }
            } catch(e:Exception) {connection.disconnect();throw e}
        }
        error("update_invalid")
    }
    open suspend fun latest():AppRelease=withContext(Dispatchers.IO) {
        val connection=open(ProjectLinks.API)
        try {
            val bytes=connection.inputStream.use {it.readBytesLimited(1_000_000)}
            ReleaseParser.parse(JSONObject(bytes.toString(Charsets.UTF_8)))
        } finally {connection.disconnect()}
    }
    suspend fun download(context:Context,release:AppRelease,progress:(Int)->Unit):File=withContext(Dispatchers.IO) {
        val folder=File(context.cacheDir,"updates").apply {mkdirs()}
        val partial=File(folder,"update.part");val apk=File(folder,"update.apk")
        val connection=open(release.url)
        try {
            val digest=MessageDigest.getInstance("SHA-256");var received=0L;var previous=-1
            connection.inputStream.use {input->partial.outputStream().use {output->
                val buffer=ByteArray(65536)
                while(true) {
                    currentCoroutineContext().ensureActive()
                    val read=input.read(buffer);if(read<0) break
                    received+=read;require(received<=release.size) {"update_invalid"}
                    digest.update(buffer,0,read);output.write(buffer,0,read)
                    val percent=(received*100/release.size).toInt()
                    if(percent!=previous) {progress(percent);previous=percent}
                }
            }}
            require(received==release.size && digest.digest().joinToString("") {"%02x".format(it)}==release.sha256) {"update_checksum_failed"}
            validateApk(context,partial,release.version)
            if(apk.exists()) check(apk.delete()) {"update_invalid"}
            check(partial.renameTo(apk)) {"update_invalid"}
            apk
        } finally {connection.disconnect();partial.delete()}
    }
    @Suppress("DEPRECATION") fun validateApk(context:Context,file:File,version:String) {
        val pm=context.packageManager
        val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val incoming=pm.getPackageArchiveInfo(file.path,flags)?:error("update_invalid")
        val installed=pm.getPackageInfo(context.packageName,flags)
        fun code(info:android.content.pm.PackageInfo)=if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()
        require(incoming.packageName==context.packageName && incoming.versionName==version && code(incoming)>code(installed)) {"update_invalid"}
        fun signatures(info:android.content.pm.PackageInfo)=
            (if(Build.VERSION.SDK_INT>=28) info.signingInfo?.apkContentsSigners else info.signatures)?.map {it.toCharsString()}?.toSet().orEmpty()
        require(signatures(incoming).isNotEmpty() && signatures(incoming)==signatures(installed)) {"update_signature_failed"}
    }
    private fun java.io.InputStream.readBytesLimited(limit:Int):ByteArray {
        val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
        while(true) {val read=read(buffer);if(read<0) break;require(output.size()+read<=limit) {"update_invalid"};output.write(buffer,0,read)}
        return output.toByteArray()
    }
}
data class AppUpdateState(val checking:Boolean=false,val downloading:Boolean=false,val progress:Int=0,
    val release:AppRelease?=null,val checked:Boolean=false,val error:String?=null,val apk:File?=null)
class AppUpdateViewModel @JvmOverloads constructor(app:Application,private val client:GitHubUpdates=GitHubUpdates()):AndroidViewModel(app) {
    private val preferences=app.getSharedPreferences("app-updates",Context.MODE_PRIVATE)
    private val mutable=MutableStateFlow(AppUpdateState());val state=mutable.asStateFlow()
    private var job:Job?=null
    fun check(manual:Boolean=true) {
        if(job?.isActive==true) return
        mutable.value=AppUpdateState(checking=true)
        job=viewModelScope.launch {
            try {val latest=client.latest();mutable.value=AppUpdateState(release=latest.takeIf {
                ReleaseParser.newer(it.version,BuildConfig.VERSION_NAME) && (manual || it.version!=preferences.getString("ignored_version",null))
            },checked=true)}
            catch(e:CancellationException) {throw e}
            catch(e:Exception) {mutable.value=AppUpdateState(error=e.message?.takeIf {it.startsWith("update_")}?:"update_network")}
        }
    }
    fun download() {
        if(job?.isActive==true) return
        val release=mutable.value.release?:return
        mutable.value=mutable.value.copy(downloading=true,error=null,progress=0,apk=null)
        job=viewModelScope.launch {
            try {
                val apk=client.download(getApplication(),release) {percent->mutable.value=mutable.value.copy(progress=percent)}
                mutable.value=mutable.value.copy(downloading=false,apk=apk)
            } catch(e:CancellationException) {mutable.value=mutable.value.copy(downloading=false);throw e}
            catch(e:Exception) {mutable.value=mutable.value.copy(downloading=false,error=e.message?.takeIf {it.startsWith("update_")}?:"update_network")}
        }
    }
    fun cancel() {job?.cancel()}
    /** Ignore clears the badge; an explicit version check can still offer it. */
    fun ignore() {
        mutable.value.release?.let {preferences.edit().putString("ignored_version",it.version).apply()}
        cancel()
        mutable.value=AppUpdateState(checked=true)
    }
    fun install(context:Context) {
        val file=mutable.value.apk?:return
        val release=mutable.value.release?:return
        client.validateApk(context,file,release.version)
        val uri=FileProvider.getUriForFile(context,"${context.packageName}.updates",file)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }
}
