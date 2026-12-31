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
    val advisoryNote: String
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Wi-Fi Security Diagnostics")
        appendLine("- **Connected**: $isWifiConnected")
        appendLine("- **SSID**: $ssid | **BSSID**: $bssid")
        appendLine("- **Security Protocol**: $securityType (${securityRating.name})")
        appendLine("- **Signal**: ${rssiDbm} dBm ($signalQualityLabel)")
        appendLine("- **Band / Frequency**: $bandLabel (${frequencyMhz} MHz)")
        appendLine("- **Standard**: $wifiStandard | **Link Speed**: ${linkSpeedMbps} Mbps")
        appendLine("- **IPv4**: $ipv4Address | **Gateway**: $gateway")
        appendLine("- **DNS**: ${dnsServers.joinToString(", ").ifBlank { "None" }}")
        appendLine("- **Advisory**: $advisoryNote")
    }
}

class WifiSecurityEngine(
    private val context: Context,
    private val repository: ToolkitRepository
) {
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

        // Prefer NetworkCapabilities.transportInfo on API 29+ when available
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
                    .take(20)
                    .map { sr ->
                        val apSsid = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            sr.wifiSsid?.toString()?.trim('"')?.ifBlank { "<Hidden SSID>" } ?: "<Hidden SSID>"
                        } else {
                            sr.SSID?.ifBlank { "<Hidden SSID>" } ?: "<Hidden SSID>"
                        }
                        NearbyWifiAp(
                            ssid = apSsid,
                            bssid = sr.BSSID ?: "N/A",
                            levelDbm = sr.level,
                            frequencyMhz = sr.frequency,
                            capabilities = sr.capabilities ?: "Unknown"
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
            rssi >= -55 -> "Excellent"
            rssi >= -67 -> "Good"
            rssi >= -75 -> "Fair"
            rssi > -120 -> "Weak"
            else -> "No Signal"
        }

        val bandLabel = when {
            freq in 2400..2500 -> "2.4 GHz"
            freq in 4900..5900 -> "5 GHz"
            freq in 5925..7125 -> "6 GHz"
            else -> "Unknown"
        }

        val advisory = buildString {
            if (!isWifi) {
                append("Device is not currently connected via Wi-Fi transport. ")
            }
            if (!fineGranted || !nearbyGranted) {
                append("Grant Location & Nearby Wi-Fi permissions for Android 10+ to reveal SSID/BSSID and nearby AP scan results. ")
            } else if (!locationEnabled) {
                append("System Location toggle is OFF — Android masks SSID/BSSID until Location is turned on. ")
            }
            if (secRating == CheckStatus.FAIL) {
                append("WARNING: Connected to Open or weak WEP network. Use a trusted VPN.")
            } else if (secRating == CheckStatus.PASS) {
                append("Encryption protocol ($secLabel) is strong.")
            }
        }.trim().ifBlank { "Wi-Fi telemetry active." }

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
                WifiInfo.SECURITY_TYPE_OPEN -> "Open (Unencrypted)" to CheckStatus.FAIL
                WifiInfo.SECURITY_TYPE_WEP -> "WEP (Deprecated/Broken)" to CheckStatus.FAIL
                WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_EAP, WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE,
                WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA2/WPA3 Enterprise (802.1X)" to CheckStatus.PASS
                WifiInfo.SECURITY_TYPE_OWE -> "OWE (Enhanced Open)" to CheckStatus.INFO
                else -> "Unknown (${wifiInfo.currentSecurityType})" to CheckStatus.INFO
            }
        }
        // Fallback for Android 10/11 via matching scan result capabilities if permitted
        val cap = runCatching {
            wm?.scanResults?.firstOrNull { it.BSSID.equals(bssid, ignoreCase = true) }?.capabilities
        }.getOrNull()
        if (cap != null) {
            return when {
                cap.contains("SAE") -> "WPA3-SAE" to CheckStatus.PASS
                cap.contains("WPA2") -> "WPA2" to CheckStatus.PASS
                cap.contains("WPA") -> "WPA" to CheckStatus.WARN
                cap.contains("WEP") -> "WEP" to CheckStatus.FAIL
                else -> "Open / Unencrypted" to CheckStatus.FAIL
            }
        }
        return "Protected / Requires API 31+ or Scan Perm" to CheckStatus.INFO
    }
}
