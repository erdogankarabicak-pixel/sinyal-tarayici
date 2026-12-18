package tr.meb.sinavtarayici.model

enum class DeviceKind {
    WIFI,
    BLUETOOTH
}

data class DetectedDevice(
    val id: String,
    val title: String,
    val subtitle: String,
    val meta: String,
    val rssi: Int,
    val kind: DeviceKind,
    val suspicious: Boolean,
    val reason: String?,
    val lastSeenMs: Long
)
