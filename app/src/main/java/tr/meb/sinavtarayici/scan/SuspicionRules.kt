package tr.meb.sinavtarayici.scan

object SuspicionRules {
    private val suspiciousNameParts = listOf(
        "hotspot",
        "androidap",
        "iphone",
        "direct-",
        "galaxy",
        "redmi",
        "xiaomi",
        "huawei",
        "oppo",
        "vivo",
        "realme",
        "airpods",
        "buds",
        "headset",
        "earphone",
        "kulaklik",
        "mi band",
        "watch",
        "hidden",
        "spy",
        "camera",
        "gizli",
        "kopya",
        "exam",
        "sinav"
    )

    fun isStrongSignal(rssi: Int): Boolean = rssi >= -45

    fun matchSuspiciousName(name: String?): String? {
        if (name.isNullOrBlank()) {
            return null
        }
        val lower = name.lowercase()
        for (part in suspiciousNameParts) {
            if (lower.contains(part)) {
                return "İsim şüpheli: $part"
            }
        }
        return null
    }

    fun evaluate(
        name: String?,
        rssi: Int,
        isWifi: Boolean,
        capabilities: String? = null
    ): Pair<Boolean, String?> {
        val reasons = mutableListOf<String>()

        matchSuspiciousName(name)?.let { reasons.add(it) }

        if (isStrongSignal(rssi)) {
            reasons.add("Salon içinde güçlü sinyal ($rssi dBm)")
        }

        if (isWifi) {
            val caps = capabilities.orEmpty().uppercase()
            if (caps.contains("IBSS")) {
                reasons.add("Ad-hoc / peer ağ")
            }
            if (name.isNullOrBlank() || name == "<hidden ssid>" || name == "0x") {
                reasons.add("Gizli SSID")
            }
        } else if (name.isNullOrBlank() || name.equals("unknown", ignoreCase = true)) {
            reasons.add("İsimsiz Bluetooth cihazı")
        }

        return if (reasons.isEmpty()) {
            false to null
        } else {
            true to reasons.joinToString(" · ")
        }
    }
}
