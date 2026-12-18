package tr.meb.sinavtarayici.update

import android.app.Activity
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

class UpdateChecker(
    private val context: Context,
    private val currentVersionCode: Int,
    private val currentVersionName: String,
    private val onStatus: (String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())

    fun checkAsync() {
        handler.post { onStatus("Güncelleme kontrol ediliyor…") }
        Thread {
            try {
                val json = fetchVersionJson()
                if (json == null) {
                    handler.post {
                        onStatus("Güncelleme kontrolü başarısız (internet/SSL). Tablette Wi‑Fi açın.")
                    }
                    return@Thread
                }

                val remoteCode = json.optInt("versionCode", 0)
                val remoteName = json.optString("versionName", "")
                val apkUrl = json.optString("apkUrl", "")
                val message = json.optString("message", "Yeni sürüm hazır")

                if (remoteCode <= currentVersionCode || apkUrl.isBlank()) {
                    handler.post {
                        onStatus("Sürüm güncel: $currentVersionName — otomatik tarama sürüyor")
                    }
                    return@Thread
                }

                handler.post {
                    onStatus("Yeni sürüm $remoteName indiriliyor…")
                }

                val apkFile = downloadApk(apkUrl, remoteName)
                if (apkFile == null || !apkFile.exists() || apkFile.length() < 10_000) {
                    handler.post {
                        onStatus("APK indirilemedi. İnterneti kontrol edin.")
                    }
                    return@Thread
                }

                handler.post {
                    onStatus("Güncelleme hazır — kurulum açılıyor")
                    promptAndInstall(apkFile, remoteName, message)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
                handler.post {
                    onStatus("Güncelleme hatası: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }.start()
    }

    private fun fetchVersionJson(): JSONObject? {
        val bust = System.currentTimeMillis()
        // GitHub raw önce (jsDelivr cache gecikmeli kalabiliyor)
        val urls = listOf(
            "$UPDATE_CHECK_URL_GITHUB?t=$bust",
            "$UPDATE_CHECK_URL_JSDELIVR?t=$bust"
        )
        for (url in urls) {
            try {
                val connection = TlsHelper.openFollowingRedirects(url)
                try {
                    val code = connection.responseCode
                    if (code !in 200..299) {
                        continue
                    }
                    var body = connection.inputStream.bufferedReader().use { it.readText() }
                    // PowerShell UTF-8 BOM temizliği
                    if (body.isNotEmpty() && body[0] == '\uFEFF') {
                        body = body.substring(1)
                    }
                    return JSONObject(body)
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                Log.w(TAG, "version fetch fail: $url", e)
            }
        }
        return null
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

        val connection = TlsHelper.openFollowingRedirects(apkUrl)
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
            target.setReadable(true, false)
            return target
        } finally {
            connection.disconnect()
        }
    }

    private fun promptAndInstall(apkFile: File, versionName: String, message: String) {
        val activity = context as? Activity
        if (activity == null || activity.isFinishing) {
            installApk(apkFile)
            return
        }
        // Diyaloğu göster ve kurulum ekranını da hemen aç (unutulmasın)
        AlertDialog.Builder(activity)
            .setTitle("Yeni sürüm $versionName")
            .setMessage("$message\n\nKurulum ekranı açıldı.\nEski uygulama kapanırsa tekrar açın.\nBir kez KUR / YÜKLE’ye basın.")
            .setCancelable(false)
            .setPositiveButton("Tamam") { _, _ -> installApk(apkFile) }
            .show()
        installApk(apkFile)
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

        const val UPDATE_CHECK_URL_GITHUB =
            "https://raw.githubusercontent.com/erdogankarabicak-pixel/sinyal-tarayici/main/updates/version.json"

        const val UPDATE_CHECK_URL_JSDELIVR =
            "https://cdn.jsdelivr.net/gh/erdogankarabicak-pixel/sinyal-tarayici@main/updates/version.json"
    }
}
