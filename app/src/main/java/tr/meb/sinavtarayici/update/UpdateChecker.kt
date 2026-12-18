package tr.meb.sinavtarayici.update

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

class UpdateChecker(
    private val context: Context,
    private val currentVersionCode: Int,
    private val onStatus: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())

    fun checkAsync() {
        Thread {
            try {
                val json = fetchJson(UPDATE_CHECK_URL) ?: return@Thread
                val remoteCode = json.optInt("versionCode", 0)
                val remoteName = json.optString("versionName", "")
                val apkUrl = json.optString("apkUrl", "")
                val message = json.optString("message", "Yeni sürüm hazır")

                if (remoteCode <= currentVersionCode || apkUrl.isBlank()) {
                    return@Thread
                }

                handler.post {
                    onStatus("Yeni sürüm var: $remoteName — indiriliyor…")
                }

                val apkFile = downloadApk(apkUrl, remoteName)
                if (apkFile == null || !apkFile.exists() || apkFile.length() < 10_000) {
                    handler.post { onStatus("Güncelleme indirilemedi") }
                    return@Thread
                }

                handler.post {
                    onStatus("Güncelleme hazır — kurulum açılıyor")
                    promptAndInstall(apkFile, remoteName, message)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
            }
        }.start()
    }

    private fun fetchJson(url: String): JSONObject? {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 12_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            if (connection.responseCode !in 200..299) {
                return null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadApk(apkUrl: String, versionName: String): File? {
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val target = File(dir, "Sinyal-Tarayici-update-$versionName.apk")
        if (target.exists()) {
            target.delete()
        }

        val connection = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 120_000
            requestMethod = "GET"
            instanceFollowRedirects = true
        }
        try {
            if (connection.responseCode !in 200..299) {
                return null
            }
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) {
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            // Package installer'ın okuyabilmesi için
            target.setReadable(true, false)
            return target
        } finally {
            connection.disconnect()
        }
    }

    private fun promptAndInstall(apkFile: File, versionName: String, message: String) {
        AlertDialog.Builder(context)
            .setTitle("Güncelleme hazır")
            .setMessage("Sürüm $versionName\n\n$message\n\nKurulum ekranı açılacak. Bir kez Kur’a basın.")
            .setCancelable(false)
            .setPositiveButton("Kur") { _, _ -> installApk(apkFile) }
            .setNegativeButton("Sonra", null)
            .show()
    }

    private fun installApk(apkFile: File) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.fromFile(apkFile), "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    companion object {
        private const val TAG = "UpdateChecker"

        /** Tabletin kontrol ettiği sürüm dosyası (GitHub). */
        const val UPDATE_CHECK_URL =
            "https://raw.githubusercontent.com/erdogankarabicak-pixel/sinyal-tarayici/main/updates/version.json"
    }
}
