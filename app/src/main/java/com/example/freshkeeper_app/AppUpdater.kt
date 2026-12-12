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
import java.util.concurrent.Executors

/**
 * Gestiona la comprobación, descarga e instalación de actualizaciones desde la rama
 * `produccion` del repositorio de FreshKeeper en GitHub.
 */
object AppUpdater {

    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/chriscreep/FreshKeeper/produccion/release/version.json"
    private const val DEFAULT_APK_URL =
        "https://raw.githubusercontent.com/chriscreep/FreshKeeper/produccion/release/FreshKeeper.apk"

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    data class UpdateInfo(
        val remoteVersionCode: Long,
        val remoteVersionName: String,
        val apkUrl: String,
        val changelog: String,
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
        val localCode = getCurrentVersionCode(context.applicationContext)
        executor.execute {
            try {
                val connection = openConnectionFollowingRedirects(VERSION_JSON_URL)
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code al consultar versión en GitHub")
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()

                val json = JSONObject(body)
                val remoteCode = json.optLong("versionCode", 1L)
                val remoteName = json.optString("versionName", "1.0")
                val apkUrl = json.optString("apkUrl", DEFAULT_APK_URL).ifBlank { DEFAULT_APK_URL }
                val changelog = json.optString("changelog", "Mejoras y correcciones en FreshKeeper.")

                val info = UpdateInfo(
                    remoteVersionCode = remoteCode,
                    remoteVersionName = remoteName,
                    apkUrl = apkUrl,
                    changelog = changelog,
                    isUpdateAvailable = remoteCode > localCode
                )
                mainHandler.post { onResult(Result.success(info)) }
            } catch (e: Exception) {
                mainHandler.post { onResult(Result.failure(e)) }
            }
        }
    }

    fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit,
        onComplete: (Result<File>) -> Unit
    ) {
        val appContext = context.applicationContext
        executor.execute {
            try {
                val updatesDir = File(appContext.cacheDir, "updates")
                if (!updatesDir.exists()) updatesDir.mkdirs()

                val targetFile = File(updatesDir, "FreshKeeper.apk")
                val tempFile = File(updatesDir, "FreshKeeper.apk.tmp")
                if (tempFile.exists()) tempFile.delete()

                val connection = openConnectionFollowingRedirects(apkUrl)
                val responseCode = connection.responseCode
                if (responseCode !in 200..299) {
                    throw IllegalStateException("Error HTTP $responseCode al descargar el APK")
                }

                val totalBytes = connection.contentLengthLong
                var downloaded = 0L
                var lastReportedPercent = -1

                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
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
                    throw IllegalStateException("El archivo descargado está vacío")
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

    private fun openConnectionFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(5) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 12_000
                readTimeout = 25_000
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
