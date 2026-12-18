package tr.meb.sinavtarayici.scan

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import tr.meb.sinavtarayici.model.DetectedDevice
import tr.meb.sinavtarayici.model.DeviceKind
import java.util.concurrent.ConcurrentHashMap

class BluetoothScanner(
    private val context: Context,
    private val onDevices: (List<DetectedDevice>) -> Unit,
    private val onStatus: (String) -> Unit
) {
    private val adapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val found = ConcurrentHashMap<String, DetectedDevice>()
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false
    private var leScanning = false
    private var running = false

    @Suppress("DEPRECATION")
    private val leCallback = BluetoothAdapter.LeScanCallback { device, rssi, _ ->
        if (device != null) {
            upsert(device, rssi, "BLE")
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device =
                        intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                    val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                        .toInt()
                    if (device != null) {
                        upsert(device, if (rssi == Short.MIN_VALUE.toInt()) -70 else rssi, "Klasik")
                    }
                }

                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (!running) {
                        return
                    }
                    // Klasik tarama ~12 sn sürer; bitince BLE dene, sonra yeniden klasik.
                    startLeScan()
                    handler.postDelayed({
                        if (running) {
                            stopLeScan()
                            startClassicDiscovery()
                        }
                    }, 3_000L)
                }
            }
        }
    }

    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    fun start() {
        val bt = adapter
        if (bt == null || !bt.isEnabled) {
            onStatus("bt_off")
            return
        }
        running = true
        if (!registered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            context.registerReceiver(receiver, filter)
            registered = true
        }
        seedBondedDevices()
        stopLeScan()
        startClassicDiscovery()
        publish()
        onStatus("bt_hint")
    }

    fun stop() {
        running = false
        handler.removeCallbacksAndMessages(null)
        stopLeScan()
        adapter?.let { bt ->
            if (bt.isDiscovering) {
                bt.cancelDiscovery()
            }
        }
        if (registered) {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // already unregistered
            }
            registered = false
        }
    }

    fun restartClassicIfNeeded() {
        val bt = adapter ?: return
        if (!bt.isEnabled) {
            onStatus("bt_off")
            return
        }
        if (!running) {
            return
        }
        if (!bt.isDiscovering && !leScanning) {
            startClassicDiscovery()
        }
    }

    private fun seedBondedDevices() {
        val bt = adapter ?: return
        val bonded = try {
            bt.bondedDevices
        } catch (_: SecurityException) {
            null
        } ?: return
        for (device in bonded) {
            upsert(device, -60, "Eşleşmiş")
        }
    }

    private fun startClassicDiscovery() {
        val bt = adapter ?: return
        if (!bt.isEnabled) {
            onStatus("bt_off")
            return
        }
        stopLeScan()
        if (bt.isDiscovering) {
            bt.cancelDiscovery()
        }
        val started = bt.startDiscovery()
        if (!started) {
            onStatus("bt_scan_fail")
            // Başarısızsa BLE ile dene.
            startLeScan()
        }
    }

    @Suppress("DEPRECATION")
    private fun startLeScan() {
        val bt = adapter ?: return
        if (!bt.isEnabled || leScanning) {
            return
        }
        if (bt.isDiscovering) {
            bt.cancelDiscovery()
        }
        val ok = try {
            bt.startLeScan(leCallback)
        } catch (_: Exception) {
            false
        }
        leScanning = ok
    }

    @Suppress("DEPRECATION")
    private fun stopLeScan() {
        val bt = adapter ?: return
        if (leScanning) {
            try {
                bt.stopLeScan(leCallback)
            } catch (_: Exception) {
                // ignore
            }
            leScanning = false
        }
    }

    private fun upsert(device: BluetoothDevice, rssi: Int, source: String) {
        val address = device.address ?: return
        val name = try {
            device.name
        } catch (_: SecurityException) {
            null
        }
        val title = if (name.isNullOrBlank()) "Bilinmeyen cihaz" else name
        val (suspicious, reason) = SuspicionRules.evaluate(
            name = name,
            rssi = rssi,
            isWifi = false
        )
        val bond = when (device.bondState) {
            BluetoothDevice.BOND_BONDED -> "eşleşmiş"
            BluetoothDevice.BOND_BONDING -> "eşleşiyor"
            else -> "yeni"
        }
        val typeLabel = if (Build.VERSION.SDK_INT >= 18) {
            when (device.type) {
                BluetoothDevice.DEVICE_TYPE_LE -> "LE"
                BluetoothDevice.DEVICE_TYPE_DUAL -> "Dual"
                BluetoothDevice.DEVICE_TYPE_CLASSIC -> "Klasik"
                else -> source
            }
        } else {
            source
        }

        val existing = found[address]
        // Daha güçlü (yakın) sinyali koru; eşleşmiş cihaz zayıf RSSI ile ezmesin.
        val bestRssi = if (existing != null && existing.rssi > rssi) existing.rssi else rssi

        found[address] = DetectedDevice(
            id = "bt:$address",
            title = title,
            subtitle = "Sinyal: $bestRssi dBm · $typeLabel",
            meta = "Adres: $address · $bond" + if (reason != null) " · $reason" else "",
            rssi = bestRssi,
            kind = DeviceKind.BLUETOOTH,
            suspicious = suspicious,
            reason = reason,
            lastSeenMs = System.currentTimeMillis()
        )
        publish()
    }

    private fun publish() {
        val list = found.values.sortedByDescending { it.rssi }
        onDevices(list)
    }
}
