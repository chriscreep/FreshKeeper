package com.example.freshkeeper_app

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * Gestiona la comprobación, descarga, verificación SHA-256 e instalación de
 * actualizaciones desde GitHub Releases (chriscreep/FreshKeeper).
 */
object AppUpdater {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/chriscreep/FreshKeeper/releases/latest"

    private val executor by lazy { Executors.newSingleThreadExecutor() }
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    data class UpdateInfo(
        val remoteVersionCode: Long?,
        val remoteVersionName: String,
        val apkUrl: String,
        val apkName: String,
        val changelog: String,
        val expectedSha256: String?,
        val isUpdateAvailable: Boolean
    )

    fun getCurrentVersionName(context: Context): String {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    fun getCurrentVersionCode(context: Context): Long {
        return try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            PackageInfoCompat.getLongVersionCode(info)
        } catch (_: Exception) {
            1L
        }
    }

    fun checkForUpdate(
        context: Context,
        onResult: (Result<UpdateInfo>) -> Unit
    ) {
        val appContext = context.applicationContext
        val localCode = getCurrentVersionCode(appContext)
        val localName = getCurrentVersionName(appContext)

        executor.execute {
            try {
                val connection = openConnectionFollowingRedirects(
                    initialUrl = LATEST_RELEASE_URL,
                    acceptHeader = "application/vnd.github+json"
                )
                val code = connection.responseCode
                if (code == 404) {
                    connection.disconnect()
                    throw IllegalStateException("Aún no hay Releases publicadas en GitHub.")
                }
                if (code !in 200..299) {
                    connection.disconnect()
                    throw IllegalStateException("Error HTTP $code al consultar GitHub Releases.")
                }

                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()

                val info = parseLatestReleaseJson(
                    jsonText = body,
                    localVersionCode = localCode,
                    localVersionName = localName
                )
                mainHandler.post { onResult(Result.success(info)) }
            } catch (e: Exception) {
                mainHandler.post { onResult(Result.failure(e)) }
            }
        }
    }

    internal fun parseLatestReleaseJson(
        jsonText: String,
        localVersionCode: Long,
        localVersionName: String
    ): UpdateInfo {
        val json = JSONObject(jsonText)
        val tagName = json.optString("tag_name", "").trim()
        if (tagName.isBlank()) {
            throw IllegalStateException("La Release no contiene un tag_name válido.")
        }

        val releaseBody = json.optString("body", "").trim()
        val assets = json.optJSONArray("assets")
            ?: throw IllegalStateException("La Release no contiene archivos adjuntos.")

        var apkUrl = ""
        var apkName = ""
        var assetDigestSha256: String? = null

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val contentType = asset.optString("content_type", "")
            val downloadUrl = asset.optString("browser_download_url", "")

            val isApk = name.endsWith(".apk", ignoreCase = true) ||
                contentType.equals("application/vnd.android.package-archive", ignoreCase = true)

            if (isApk && downloadUrl.isNotBlank()) {
                apkUrl = downloadUrl
                apkName = name
                assetDigestSha256 = extractSha256FromDigest(asset.optString("digest", ""))
                break
            }
        }

        if (apkUrl.isBlank()) {
            throw IllegalStateException("No se encontró ningún archivo .apk adjunto en la Release.")
        }

        val remoteCode = extractVersionCodeFromBody(releaseBody)
        val bodySha256 = extractSha256FromBody(releaseBody)
        val expectedSha256 = assetDigestSha256 ?: bodySha256

        val isNewer = isRemoteVersionNewer(
            remoteTagName = tagName,
            remoteVersionCode = remoteCode,
            localVersionName = localVersionName,
            localVersionCode = localCodeOrDefault(localVersionCode)
        )

        val changelog = releaseBody.ifBlank { "Mejoras y correcciones en FreshKeeper $tagName." }

        return UpdateInfo(
            remoteVersionCode = remoteCode,
            remoteVersionName = tagName,
            apkUrl = apkUrl,
            apkName = apkName,
            changelog = changelog,
            expectedSha256 = expectedSha256,
            isUpdateAvailable = isNewer
        )
    }

    private fun localCodeOrDefault(code: Long): Long = if (code > 0L) code else 1L

    internal fun extractVersionCodeFromBody(body: String): Long? {
        if (body.isBlank()) return null
        val match = Regex("""(?i)\bversionCode\s*[:=]\s*(\d+)""").find(body)
        return match?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    internal fun extractSha256FromDigest(digest: String?): String? {
        if (digest.isNullOrBlank()) return null
        val match = Regex("""(?i)^sha256:([0-9a-f]{64})$""").find(digest.trim())
        return match?.groupValues?.getOrNull(1)?.lowercase()
    }

    internal fun extractSha256FromBody(body: String): String? {
        if (body.isBlank()) return null
        val match = Regex("""(?i)\bsha-?256\s*[:=]\s*([0-9a-f]{64})\b""").find(body)
        return match?.groupValues?.getOrNull(1)?.lowercase()
    }

    internal fun isRemoteVersionNewer(
        remoteTagName: String,
        remoteVersionCode: Long?,
        localVersionName: String,
        localVersionCode: Long
    ): Boolean {
        if (remoteVersionCode != null) {
            return remoteVersionCode > localVersionCode
        }
        return compareSemanticVersions(remoteTagName, localVersionName) > 0
    }

    internal fun compareSemanticVersions(remote: String, local: String): Int {
        val rParts = parseVersionParts(remote)
        val lParts = parseVersionParts(local)
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun parseVersionParts(version: String): List<Int> {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        val numericPrefix = cleaned.substringBefore("-").substringBefore("+")
        return numericPrefix.split(".")
            .mapNotNull { part -> part.trim().toIntOrNull() }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        expectedSha256: String?,
        onProgress: (Int) -> Unit,
        onComplete: (Result<File>) -> Unit
    ) {
        val appContext = context.applicationContext
        executor.execute {
            try {
                val updatesDir = File(appContext.cacheDir, "updates")
                if (!updatesDir.exists()) updatesDir.mkdirs()

                val targetFile = File(updatesDir, "FreshKeeper-update.apk")
                val tempFile = File(updatesDir, "FreshKeeper-update.apk.tmp")
                if (tempFile.exists()) tempFile.delete()

                val connection = openConnectionFollowingRedirects(
                    initialUrl = apkUrl,
                    acceptHeader = "application/octet-stream"
                )
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    connection.disconnect()
                    throw IllegalStateException("Error HTTP $responseCode al descargar el APK.")
                }

                val totalBytes = connection.contentLengthLong
                var downloaded = 0L
                var lastReportedPercent = -1
                val digest = MessageDigest.getInstance("SHA-256")

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val percent = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                if (percent != lastReportedPercent) {
                                    lastReportedPercent = percent
                                    mainHandler.post { onProgress(percent) }
                                }
                            }
                        }
                        output.flush()
                    }
                }
                connection.disconnect()

                if (tempFile.length() == 0L) {
                    tempFile.delete()
                    throw IllegalStateException("El archivo descargado está vacío.")
                }

                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (!expectedSha256.isNullOrBlank() &&
                    !actualSha256.equals(expectedSha256.trim(), ignoreCase = true)
                ) {
                    tempFile.delete()
                    throw IllegalStateException(
                        "Verificación SHA-256 fallida. El APK descargado no coincide con el hash oficial."
                    )
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                mainHandler.post { onComplete(Result.success(targetFile)) }
            } catch (e: Exception) {
                mainHandler.post { onComplete(Result.failure(e)) }
            }
        }
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun openConnectionFollowingRedirects(
        initialUrl: String,
        acceptHeader: String
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "FreshKeeper-Android-Updater")
            }
            val status = conn.responseCode
            if (status == HttpURLConnection.HTTP_MOVED_PERM ||
                status == HttpURLConnection.HTTP_MOVED_TEMP ||
                status == HttpURLConnection.HTTP_SEE_OTHER ||
                status == 307 || status == 308
            ) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) {
                    throw IllegalStateException("Redirección sin destino")
                }
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Demasiadas redirecciones al conectar con GitHub")
    }
}
