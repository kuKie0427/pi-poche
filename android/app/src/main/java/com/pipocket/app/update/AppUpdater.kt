package com.pipocket.app.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.pipocket.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val hasUpdate: Boolean,
)

object AppUpdater {
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(customFeedUrl: String?): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val feedUrl = customFeedUrl?.trim().orEmpty()
            if (feedUrl.isNotEmpty()) {
                val req = Request.Builder().url(feedUrl).build()
                val body = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    resp.body?.string() ?: error("空响应")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val versionName = obj["versionName"]?.jsonPrimitive?.contentOrNull ?: "0.0.0"
                val versionCode = obj["versionCode"]?.jsonPrimitive?.intOrNull ?: 0
                val apkUrl = obj["apkUrl"]?.jsonPrimitive?.contentOrNull ?: error("缺少 apkUrl")
                val notes = obj["notes"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val isNewer = versionCode > BuildConfig.VERSION_CODE || compareSemver(versionName, BuildConfig.VERSION_NAME) > 0
                ReleaseInfo(versionName = versionName, apkUrl = apkUrl, notes = notes, hasUpdate = isNewer)
            } else {
                val apiUrl = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
                val req = Request.Builder()
                    .url(apiUrl)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "pi-poche-android/${BuildConfig.VERSION_NAME}")
                    .build()
                val body = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
                    resp.body?.string() ?: error("空响应")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.contentOrNull?.removePrefix("v") ?: "0.0.0"
                val notes = obj["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val apkUrl = obj["assets"]?.jsonArray
                    ?.map { it.jsonObject }
                    ?.firstOrNull { (it["name"]?.jsonPrimitive?.contentOrNull ?: "").endsWith(".apk") }
                    ?.get("browser_download_url")?.jsonPrimitive?.contentOrNull
                    ?: error("该 Release 未附带 APK 文件")
                ReleaseInfo(
                    versionName = tag,
                    apkUrl = apkUrl,
                    notes = notes,
                    hasUpdate = compareSemver(tag, BuildConfig.VERSION_NAME) > 0,
                )
            }
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(outDir, "pi-poche-update.apk")

            val req = Request.Builder().url(apkUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
                val body = resp.body ?: error("空安装包")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var downloaded = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0) {
                                onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    private fun compareSemver(a: String, b: String): Int {
        val pa = a.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
