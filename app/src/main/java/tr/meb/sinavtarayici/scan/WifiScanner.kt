package tr.meb.sinavtarayici.scan

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import tr.meb.sinavtarayici.model.DetectedDevice
import tr.meb.sinavtarayici.model.DeviceKind

class WifiScanner(
    private val context: Context,
    private val onDevices: (List<DetectedDevice>) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val wifiManager =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                return
            }
            publishResults()
        }
    }

    fun isWifiEnabled(): Boolean = wifiManager.isWifiEnabled

    fun start() {
        if (!wifiManager.isWifiEnabled) {
            onStatus("wifi_off")
            return
        }
        if (!registered) {
            context.registerReceiver(
                receiver,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            )
            registered = true
        }
        triggerScan()
    }

    fun stop() {
        if (registered) {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // already unregistered
            }
            registered = false
        }
    }

    fun triggerScan() {
        if (!wifiManager.isWifiEnabled) {
            onStatus("wifi_off")
            return
        }
        @Suppress("DEPRECATION")
        val started = wifiManager.startScan()
        if (!started) {
            // Bazı cihazlarda false döner; yine de mevcut sonuçları göster.
            publishResults()
        }
    }

    private fun publishResults() {
        @Suppress("DEPRECATION")
        val results: List<ScanResult> = wifiManager.scanResults ?: emptyList()
        val now = System.currentTimeMillis()
        val devices = results
            .map { result ->
                val ssid = result.SSID?.ifBlank { "<gizli SSID>" } ?: "<gizli SSID>"
                val (suspicious, reason) = SuspicionRules.evaluate(
                    name = ssid,
                    rssi = result.level,
                    isWifi = true,
                    capabilities = result.capabilities
                )
                val freq = if (Build.VERSION.SDK_INT >= 21) {
                    "${result.frequency} MHz"
                } else {
                    "${result.frequency} MHz"
                }
                DetectedDevice(
                    id = "wifi:${result.BSSID}",
                    title = ssid,
                    subtitle = "Sinyal: ${result.level} dBm",
                    meta = "BSSID: ${result.BSSID} · $freq" +
                        if (reason != null) " · $reason" else "",
                    rssi = result.level,
                    kind = DeviceKind.WIFI,
                    suspicious = suspicious,
                    reason = reason,
                    lastSeenMs = now
                )
            }
            .sortedByDescending { it.rssi }
        onDevices(devices)
    }
}
