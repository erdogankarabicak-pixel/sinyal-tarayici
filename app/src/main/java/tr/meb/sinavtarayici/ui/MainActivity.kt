package tr.meb.sinavtarayici.ui

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import tr.meb.sinavtarayici.R
import tr.meb.sinavtarayici.model.DetectedDevice
import tr.meb.sinavtarayici.scan.BluetoothScanner
import tr.meb.sinavtarayici.scan.WifiScanner
import tr.meb.sinavtarayici.update.UpdateChecker

class MainActivity : AppCompatActivity() {
    private lateinit var textStatus: TextView
    private lateinit var textVersion: TextView
    private lateinit var textWifiCount: TextView
    private lateinit var textBtCount: TextView
    private lateinit var textSuspiciousCount: TextView
    private lateinit var textEmptyWifi: TextView
    private lateinit var textEmptyBt: TextView
    private lateinit var recyclerWifi: RecyclerView
    private lateinit var recyclerBluetooth: RecyclerView

    private val wifiAdapter = DeviceAdapter()
    private val btAdapter = DeviceAdapter()

    private var wifiDevices: List<DetectedDevice> = emptyList()
    private var btDevices: List<DetectedDevice> = emptyList()
    private var lastSuspiciousCount = 0
    private var updateStatusLocked = false

    private val handler = Handler(Looper.getMainLooper())

    private lateinit var wifiScanner: WifiScanner
    private lateinit var bluetoothScanner: BluetoothScanner

    private val scanTick = object : Runnable {
        override fun run() {
            wifiScanner.triggerScan()
            bluetoothScanner.restartClassicIfNeeded()
            handler.postDelayed(this, SCAN_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        textStatus = findViewById(R.id.textStatus)
        textVersion = findViewById(R.id.textVersion)
        textWifiCount = findViewById(R.id.textWifiCount)
        textBtCount = findViewById(R.id.textBtCount)
        textSuspiciousCount = findViewById(R.id.textSuspiciousCount)
        textEmptyWifi = findViewById(R.id.textEmptyWifi)
        textEmptyBt = findViewById(R.id.textEmptyBt)
        recyclerWifi = findViewById(R.id.recyclerWifi)
        recyclerBluetooth = findViewById(R.id.recyclerBluetooth)

        recyclerWifi.layoutManager = LinearLayoutManager(this)
        recyclerBluetooth.layoutManager = LinearLayoutManager(this)
        recyclerWifi.adapter = wifiAdapter
        recyclerBluetooth.adapter = btAdapter
        recyclerWifi.visibility = View.VISIBLE
        recyclerBluetooth.visibility = View.VISIBLE

        wifiScanner = WifiScanner(
            context = this,
            onDevices = { devices ->
                runOnUiThread {
                    wifiDevices = devices
                    wifiAdapter.submit(devices)
                    refreshCounts()
                    refreshEmpty()
                }
            },
            onStatus = { code ->
                runOnUiThread { applyStatusCode(code) }
            }
        )

        bluetoothScanner = BluetoothScanner(
            context = this,
            onDevices = { devices ->
                runOnUiThread {
                    btDevices = devices
                    btAdapter.submit(devices)
                    refreshCounts()
                    refreshEmpty()
                }
            },
            onStatus = { code ->
                runOnUiThread { applyStatusCode(code) }
            }
        )

        textWifiCount.text = getString(R.string.count_wifi_short, 0)
        textBtCount.text = getString(R.string.count_bt_short, 0)
        textSuspiciousCount.text = getString(R.string.count_suspicious, 0)
        textStatus.text = getString(R.string.status_scanning)
        textVersion.text = getString(R.string.version_label, installedVersionName())

        checkForUpdates()
    }

    override fun onResume() {
        super.onResume()
        startScanning()
    }

    override fun onPause() {
        stopScanning()
        super.onPause()
    }

    private fun installedVersionName(): String {
        return try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
        } catch (_: PackageManager.NameNotFoundException) {
            "?"
        }
    }

    private fun installedVersionCode(): Int {
        return try {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionCode
        } catch (_: PackageManager.NameNotFoundException) {
            0
        }
    }

    private fun checkForUpdates() {
        UpdateChecker(
            context = this,
            currentVersionCode = installedVersionCode(),
            currentVersionName = installedVersionName(),
            onStatus = { message ->
                // Güncelleme mesajını bir süre üstte tut; sonra taramaya dön
                updateStatusLocked = true
                textStatus.setTextColor(ContextCompat.getColor(this, android.R.color.white))
                textStatus.text = message
                if (message.contains("güncel", ignoreCase = true) ||
                    message.contains("hatası", ignoreCase = true) ||
                    message.contains("başarısız", ignoreCase = true) ||
                    message.contains("indirilemedi", ignoreCase = true)
                ) {
                    handler.postDelayed({
                        updateStatusLocked = false
                        textStatus.text = getString(R.string.status_scanning)
                    }, 8_000L)
                }
            }
        ).checkAsync()
    }

    private fun startScanning() {
        if (!updateStatusLocked) {
            textStatus.setTextColor(ContextCompat.getColor(this, android.R.color.white))
            textStatus.text = getString(R.string.status_scanning)
        }
        wifiScanner.start()
        bluetoothScanner.start()
        handler.removeCallbacks(scanTick)
        handler.post(scanTick)
    }

    private fun stopScanning() {
        handler.removeCallbacks(scanTick)
        wifiScanner.stop()
        bluetoothScanner.stop()
    }

    private fun refreshCounts() {
        textWifiCount.text = getString(R.string.count_wifi_short, wifiDevices.size)
        textBtCount.text = getString(R.string.count_bt_short, btDevices.size)
        val suspicious = wifiDevices.count { it.suspicious } + btDevices.count { it.suspicious }
        textSuspiciousCount.text = getString(R.string.count_suspicious, suspicious)
        if (updateStatusLocked) {
            lastSuspiciousCount = suspicious
            return
        }
        if (suspicious > lastSuspiciousCount) {
            vibrateAlert()
            textStatus.setTextColor(ContextCompat.getColor(this, R.color.status_alert))
            textStatus.text = "Şüpheli cihaz tespit edildi ($suspicious)"
        } else {
            textStatus.setTextColor(ContextCompat.getColor(this, android.R.color.white))
            textStatus.text = getString(R.string.status_scanning)
        }
        lastSuspiciousCount = suspicious
    }

    private fun refreshEmpty() {
        textEmptyWifi.visibility = if (wifiDevices.isEmpty()) View.VISIBLE else View.GONE
        textEmptyBt.visibility = if (btDevices.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun applyStatusCode(code: String) {
        if (updateStatusLocked) {
            return
        }
        when (code) {
            "wifi_off" -> textStatus.text = getString(R.string.status_wifi_off)
            "bt_off" -> textStatus.text = getString(R.string.status_bt_off)
            "bt_hint" -> {
                textStatus.setTextColor(ContextCompat.getColor(this, android.R.color.white))
                textStatus.text = getString(R.string.status_bt_hint)
            }
            "bt_scan_fail" -> textStatus.text = getString(R.string.status_bt_scan_fail)
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateAlert() {
        val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        vibrator.vibrate(400)
    }

    companion object {
        private const val SCAN_INTERVAL_MS = 8_000L
    }
}
