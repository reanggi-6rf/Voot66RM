package com.example.engine.security

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address

data class NearbyWifiAp(
    val ssid: String,
    val bssid: String,
    val levelDbm: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val securityLabel: String,
    val isWeakSecurity: Boolean,
    val capabilities: String
)

data class WifiDiagnosticsResult(
    val isWifiConnected: Boolean,
    val hasLocationPermission: Boolean,
    val hasNearbyWifiPermission: Boolean,
    val isLocationServiceEnabled: Boolean,
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val signalQualityLabel: String,
    val frequencyMhz: Int,
    val channel: Int,
    val bandLabel: String,
    val linkSpeedMbps: Int,
    val txLinkSpeedMbps: Int?,
    val rxLinkSpeedMbps: Int?,
    val wifiStandard: String,
    val securityType: String,
    val securityRating: CheckStatus,
    val ipv4Address: String,
    val gateway: String,
    val dnsServers: List<String>,
    val nearbyAps: List<NearbyWifiAp>,
    val securityWarning: String?,
    val advisoryNote: String
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Audit Keamanan Wi-Fi")
        appendLine("- **Terhubung Wi-Fi**: $isWifiConnected")
        appendLine("- **SSID**: $ssid | **BSSID**: $bssid")
        appendLine("- **Keamanan**: $securityType (${securityRating.name})")
        appendLine("- **Sinyal**: ${rssiDbm} dBm ($signalQualityLabel)")
        appendLine("- **Band / Frekuensi / Channel**: $bandLabel • ${frequencyMhz} MHz • Channel ${if (channel > 0) channel else "-"}")
        appendLine("- **Standar**: $wifiStandard | **Link Speed**: ${linkSpeedMbps} Mbps")
        appendLine("- **IPv4**: $ipv4Address | **Gateway**: $gateway")
        appendLine("- **DNS**: ${dnsServers.joinToString(", ").ifBlank { "None" }}")
        if (!securityWarning.isNullOrBlank()) {
            appendLine("- **PERINGATAN**: $securityWarning")
        }
        appendLine("- **Catatan**: $advisoryNote")
    }
}

class WifiSecurityEngine(
    private val context: Context,
    private val repository: ToolkitRepository
) {
    companion object {
        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5895 -> (freqMhz - 5000) / 5
            freqMhz == 5935 -> 2
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }

        fun classifyCapabilities(capabilities: String): Pair<String, Boolean> {
            val upper = capabilities.uppercase()
            return when {
                upper.contains("SAE") -> "WPA3" to false
                upper.contains("WPA2") -> "WPA2" to false
                upper.contains("WPA") -> "WPA (Lama)" to true
                upper.contains("WEP") -> "WEP (Rentan!)" to true
                else -> "Terbuka (Tanpa Sandi!)" to true
            }
        }
    }

    fun hasRequiredPermissions(): Boolean {
        val fineLocation = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearbyWifi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return fineLocation && nearbyWifi
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    suspend fun inspectWifi(): WifiDiagnosticsResult = withContext(Dispatchers.IO) {
        val fineGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val nearbyGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        val locationEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm?.isLocationEnabled == true
        } else {
            true
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        val transportWifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            caps?.transportInfo as? WifiInfo
        } else {
            null
        }
        val wifiInfo: WifiInfo? = transportWifiInfo ?: runCatching { wm?.connectionInfo }.getOrNull()

        val rawSsid = wifiInfo?.ssid?.trim('"') ?: "<unknown ssid>"
        val rawBssid = wifiInfo?.bssid ?: "02:00:00:00:00:00"
        val rssi = wifiInfo?.rssi ?: -127
        val freq = wifiInfo?.frequency ?: 0
        val channel = frequencyToChannel(freq)
        val linkSpeed = wifiInfo?.linkSpeed ?: 0

        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo?.txLinkSpeedMbps?.takeIf { it > 0 }
        } else null
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            wifiInfo?.rxLinkSpeedMbps?.takeIf { it > 0 }
        } else null

        val standard = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiInfo != null) {
            when (wifiInfo.wifiStandard) {
                android.net.wifi.ScanResult.WIFI_STANDARD_LEGACY -> "802.11a/b/g (Legacy)"
                android.net.wifi.ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                android.net.wifi.ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                android.net.wifi.ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
                android.net.wifi.ScanResult.WIFI_STANDARD_11BE -> "Wi-Fi 7 (802.11be)"
                else -> "Unknown"
            }
        } else {
            if (freq >= 5000) "802.11ac/n (5 GHz+)" else if (freq > 0) "802.11n/g (2.4 GHz)" else "N/A"
        }

        val (secLabel, secRating) = resolveSecurityType(wifiInfo, wm, rawBssid)

        val ipv4 = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address }
            ?.let { "${it.address.hostAddress}/${it.prefixLength}" }
            ?: "Unavailable"

        val gateway = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway != null }
            ?.gateway?.hostAddress ?: "Unavailable"

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()

        val nearbyAps = if (fineGranted && nearbyGranted && locationEnabled && wm != null) {
            runCatching {
                wm.scanResults.orEmpty()
                    .sortedByDescending { it.level }
                    .take(25)
                    .map { sr ->
                        val apSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            sr.wifiSsid?.toString()?.trim('"')?.ifBlank { "<Hidden SSID>" } ?: "<Hidden SSID>"
                        } else {
                            sr.SSID?.ifBlank { "<Hidden SSID>" } ?: "<Hidden SSID>"
                        }
                        val apCap = sr.capabilities ?: "Unknown"
                        val (apSec, isWeak) = classifyCapabilities(apCap)
                        NearbyWifiAp(
                            ssid = apSsid,
                            bssid = sr.BSSID ?: "N/A",
                            levelDbm = sr.level,
                            frequencyMhz = sr.frequency,
                            channel = frequencyToChannel(sr.frequency),
                            securityLabel = apSec,
                            isWeakSecurity = isWeak,
                            capabilities = apCap
                        )
                    }
            }.getOrElse {
                repository.logWarn("WifiEngine", "ScanResults read failed: ${it.message}")
                emptyList()
            }
        } else {
            emptyList()
        }

        val signalLabel = when {
            rssi >= -55 -> "Sangat Kuat"
            rssi >= -67 -> "Baik"
            rssi >= -75 -> "Cukup"
            rssi > -120 -> "Lemah"
            else -> "Tidak Ada Sinyal"
        }

        val bandLabel = when {
            freq in 2400..2500 -> "2.4 GHz"
            freq in 4900..5900 -> "5 GHz"
            freq in 5925..7125 -> "6 GHz"
            else -> "Unknown"
        }

        val warningMsg = when {
            !isWifi -> null
            secLabel.contains("Open", true) || secLabel.contains("Terbuka", true) ->
                "BAHAYA: Wi-Fi ini TERBUKA tanpa enkripsi! Siapa pun di sekitar dapat menyadap trafik HTTP/DNS. Segera aktifkan WPA2/WPA3 di router atau gunakan VPN tepercaya."
            secLabel.contains("WEP", true) ->
                "BAHAYA: Protokol WEP sudah usang dan sangat mudah dipecahkan! Segera ganti keamanan router ke WPA2-AES atau WPA3-SAE."
            secRating == CheckStatus.WARN ->
                "PERINGATAN: Protokol keamanan lama ($secLabel) terdeteksi. Disarankan upgrade router ke WPA2/WPA3."
            else -> null
        }

        val advisory = buildString {
            if (!isWifi) {
                append("Perangkat saat ini tidak terhubung ke jaringan Wi-Fi. ")
            }
            if (!fineGranted || !nearbyGranted) {
                append("Berikan izin Lokasi & Perangkat Wi-Fi di Sekitar (Android 10+) untuk menampilkan SSID, BSSID, dan daftar AP sekitar. ")
            } else if (!locationEnabled) {
                append("Layanan Lokasi sistem sedang MATI — Android menyembunyikan SSID/BSSID sampai Lokasi diaktifkan. ")
            }
            if (secRating == CheckStatus.PASS) {
                append("Protokol enkripsi ($secLabel) tergolong aman.")
            }
        }.trim().ifBlank { "Telemetri Wi-Fi aktif." }

        WifiDiagnosticsResult(
            isWifiConnected = isWifi,
            hasLocationPermission = fineGranted,
            hasNearbyWifiPermission = nearbyGranted,
            isLocationServiceEnabled = locationEnabled,
            ssid = rawSsid,
            bssid = rawBssid,
            rssiDbm = rssi,
            signalQualityLabel = signalLabel,
            frequencyMhz = freq,
            channel = channel,
            bandLabel = bandLabel,
            linkSpeedMbps = linkSpeed,
            txLinkSpeedMbps = txSpeed,
            rxLinkSpeedMbps = rxSpeed,
            wifiStandard = standard,
            securityType = secLabel,
            securityRating = secRating,
            ipv4Address = ipv4,
            gateway = gateway,
            dnsServers = dnsServers,
            nearbyAps = nearbyAps,
            securityWarning = warningMsg,
            advisoryNote = advisory
        )
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun resolveSecurityType(
        wifiInfo: WifiInfo?,
        wm: WifiManager?,
        bssid: String
    ): Pair<String, CheckStatus> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && wifiInfo != null) {
            return when (wifiInfo.currentSecurityType) {
                WifiInfo.SECURITY_TYPE_OPEN -> "Open (Tanpa Enkripsi)" to CheckStatus.FAIL
                WifiInfo.SECURITY_TYPE_WEP -> "WEP (Usang / Rentan)" to CheckStatus.FAIL
                WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_EAP, WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA2/WPA3 Enterprise (802.1X)" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_OWE -> "OWE (Enhanced Open)" to CheckStatus.INFO
                else -> "Unknown (${wifiInfo.currentSecurityType})" to CheckStatus.INFO
            }
        }
        val cap = runCatching {
            wm?.scanResults?.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }?.capabilities
        }.getOrNull()
        if (cap != null) {
            return when {
                cap.contains("SAE") -> "WPA3-SAE" to CheckStatus.PASS
                cap.contains("WPA2") -> "WPA2" to CheckStatus.PASS
                cap.contains("WPA") -> "WPA (Lama)" to CheckStatus.WARN
                cap.contains("WEP") -> "WEP (Usang / Rentan)" to CheckStatus.FAIL
                else -> "Open / Tanpa Enkripsi" to CheckStatus.FAIL
            }
        }
        return "Perlu API 31+ atau Izin Scan Wi-Fi" to CheckStatus.INFO
    }
}
