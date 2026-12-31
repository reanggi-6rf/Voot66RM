package com.example.engine.security

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class SecurityHeaderCheck(
    val headerName: String,
    val present: Boolean,
    val value: String?,
    val recommendation: String
)

data class TlsCertSummary(
    val subject: String,
    val issuer: String,
    val validFrom: String,
    val validUntil: String,
    val daysRemaining: Long,
    val isExpired: Boolean,
    val isSelfSigned: Boolean,
    val signatureAlgorithm: String,
    val subjectAltNames: List<String> = emptyList()
)

data class UrlSecurityResult(
    val requestedUrl: String,
    val finalUrl: String,
    val isHttps: Boolean,
    val httpStatusCode: Int,
    val protocolVersion: String,
    val cipherSuite: String,
    val latencyMs: Long,
    val certificate: TlsCertSummary?,
    val headers: List<SecurityHeaderCheck>,
    val serverBanner: String?,
    val cookieFindings: List<String> = emptyList(),
    val grade: String,
    val score: Int,
    val findings: List<String>,
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## Audit Keamanan TLS & HTTP: $requestedUrl")
        appendLine("- **URL Akhir**: $finalUrl")
        appendLine("- **Status HTTP**: $httpStatusCode | **Skor**: $grade ($score/100)")
        appendLine("- **TLS / Cipher**: $protocolVersion / $cipherSuite")
        appendLine("- **Latensi**: ${latencyMs}ms")
        certificate?.let { cert ->
            appendLine()
            appendLine("### Sertifikat TLS X.509")
            appendLine("- **Subject**: ${cert.subject}")
            appendLine("- **Issuer**: ${cert.issuer}")
            appendLine("- **Berlaku Dari**: ${cert.validFrom}")
            appendLine("- **Kedaluwarsa**: ${cert.validUntil} (${cert.daysRemaining} hari tersisa)")
            appendLine("- **Algoritma**: ${cert.signatureAlgorithm}")
            if (cert.isSelfSigned) appendLine("- **Peringatan**: Sertifikat self-signed terdeteksi")
            if (cert.subjectAltNames.isNotEmpty()) {
                appendLine("- **SAN**: ${cert.subjectAltNames.take(8).joinToString(", ")}")
            }
        }
        appendLine()
        appendLine("### HTTP Security Headers")
        headers.forEach {
            appendLine("- **${it.headerName}**: ${if (it.present) "Ada (${it.value})" else "Tidak Ada — ${it.recommendation}"}")
        }
        if (cookieFindings.isNotEmpty()) {
            appendLine()
            appendLine("### Keamanan Cookie")
            cookieFindings.forEach { appendLine("- $it") }
        }
        if (findings.isNotEmpty()) {
            appendLine()
            appendLine("### Temuan & Penjelasan")
            findings.forEach { appendLine("- $it") }
        }
    }
}

class UrlSecurityChecker(private val repository: ToolkitRepository) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun inspectUrl(rawInput: String): UrlSecurityResult = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        val normalized = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }

        val t0 = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(normalized)
                .header("User-Agent", "HackerToolkit-SecurityAuditor/1.0")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - t0
                val finalUrl = response.request.url.toString()
                val isHttps = finalUrl.startsWith("https://", ignoreCase = true)
                val handshake = response.handshake

                val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }

                val leafCert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                val certSummary = leafCert?.let { cert ->
                    val now = Date()
                    val daysLeft = (cert.notAfter.time - now.time) / (1000L * 60 * 60 * 24)
                    val sans = runCatching {
                        cert.subjectAlternativeNames?.mapNotNull { it.getOrNull(1)?.toString() }.orEmpty()
                    }.getOrDefault(emptyList())
                    TlsCertSummary(
                        subject = cert.subjectX500Principal.name,
                        issuer = cert.issuerX500Principal.name,
                        validFrom = dateFmt.format(cert.notBefore),
                        validUntil = dateFmt.format(cert.notAfter),
                        daysRemaining = daysLeft,
                        isExpired = now.after(cert.notAfter),
                        isSelfSigned = cert.subjectX500Principal == cert.issuerX500Principal,
                        signatureAlgorithm = cert.sigAlgName,
                        subjectAltNames = sans.take(12)
                    )
                }

                val hsts = response.header("Strict-Transport-Security")
                val csp = response.header("Content-Security-Policy")
                val xfo = response.header("X-Frame-Options")
                val xcto = response.header("X-Content-Type-Options")
                val referrer = response.header("Referrer-Policy")
                val permsPolicy = response.header("Permissions-Policy")
                val coop = response.header("Cross-Origin-Opener-Policy")
                val serverBanner = response.header("Server")
                val setCookies = response.headers("Set-Cookie")

                val headerChecks = listOf(
                    SecurityHeaderCheck(
                        "Strict-Transport-Security",
                        hsts != null,
                        hsts,
                        "Aktifkan HSTS (max-age minimal 31536000) untuk mencegah serangan SSL stripping."
                    ),
                    SecurityHeaderCheck(
                        "Content-Security-Policy",
                        csp != null,
                        csp?.take(100),
                        "Terapkan CSP untuk membatasi sumber skrip dan mengurangi risiko XSS."
                    ),
                    SecurityHeaderCheck(
                        "X-Frame-Options",
                        xfo != null,
                        xfo,
                        "Atur DENY atau SAMEORIGIN untuk melindungi dari clickjacking."
                    ),
                    SecurityHeaderCheck(
                        "X-Content-Type-Options",
                        xcto != null,
                        xcto,
                        "Atur nilai 'nosniff' agar browser tidak menebak MIME type secara tidak aman."
                    ),
                    SecurityHeaderCheck(
                        "Referrer-Policy",
                        referrer != null,
                        referrer,
                        "Batasi kebocoran informasi URL asal ke domain eksternal."
                    ),
                    SecurityHeaderCheck(
                        "Permissions-Policy",
                        permsPolicy != null,
                        permsPolicy?.take(100),
                        "Batasi akses fitur browser sensitif (kamera, mic, lokasi)."
                    ),
                    SecurityHeaderCheck(
                        "Cross-Origin-Opener-Policy",
                        coop != null,
                        coop,
                        "Pisahkan browsing context (same-origin) untuk mitigasi serangan lintas origin."
                    )
                )

                val cookieFindings = mutableListOf<String>()
                setCookies.forEach { cookie ->
                    val name = cookie.substringBefore("=").trim()
                    val lower = cookie.lowercase(Locale.US)
                    val missing = mutableListOf<String>()
                    if (!lower.contains("secure")) missing += "Secure"
                    if (!lower.contains("httponly")) missing += "HttpOnly"
                    if (!lower.contains("samesite")) missing += "SameSite"
                    if (missing.isNotEmpty()) {
                        cookieFindings += "Cookie '$name' tidak memiliki flag: ${missing.joinToString(", ")}"
                    }
                }

                val findings = mutableListOf<String>()
                var score = 100
                if (!isHttps) {
                    score -= 40
                    findings += "Koneksi menggunakan HTTP tanpa enkripsi; trafik rentan disadap (MITM)."
                }
                if (certSummary?.isExpired == true) {
                    score -= 35
                    findings += "Sertifikat TLS sudah kedaluwarsa!"
                } else if (certSummary != null && certSummary.daysRemaining < 15) {
                    score -= 10
                    findings += "Sertifikat TLS akan kedaluwarsa dalam ${certSummary.daysRemaining} hari."
                }
                if (certSummary?.isSelfSigned == true) {
                    score -= 20
                    findings += "Sertifikat self-signed terdeteksi (tidak ditandatangani CA publik)."
                }
                val proto = handshake?.tlsVersion?.javaName ?: "None (Plaintext)"
                if (proto.contains("TLSv1.0") || proto.contains("TLSv1.1")) {
                    score -= 20
                    findings += "Protokol TLS lawas ($proto) digunakan; disarankan upgrade ke TLS 1.2/1.3."
                }
                headerChecks.filter { !it.present }.forEach {
                    score -= 6
                }
                if (hsts != null) {
                    val maxAge = Regex("max-age=(\\d+)", RegexOption.IGNORE_CASE).find(hsts)?.groupValues?.get(1)?.toLongOrNull()
                    if (maxAge != null && maxAge < 15_552_000L) {
                        score -= 3
                        findings += "HSTS max-age ($maxAge detik) relatif pendek; idealnya >= 31536000 (1 tahun)."
                    }
                }
                if (cookieFindings.isNotEmpty()) {
                    score -= 5
                }
                if (!serverBanner.isNullOrBlank()) {
                    findings += "Header 'Server' menampilkan informasi stack: $serverBanner (bisa disembunyikan)."
                }
                if (normalized.startsWith("http://") && isHttps) {
                    findings += "Baik: HTTP otomatis diarahkan (redirect) ke HTTPS."
                }
                if (findings.isEmpty()) {
                    findings += "Konfigurasi TLS dan header keamanan terlihat solid."
                }

                score = score.coerceIn(0, 100)
                val grade = when {
                    score >= 90 -> "A+"
                    score >= 80 -> "A"
                    score >= 70 -> "B"
                    score >= 55 -> "C"
                    score >= 40 -> "D"
                    else -> "F"
                }

                repository.logInfo("UrlChecker", "Audited $finalUrl -> HTTP ${response.code}, Grade $grade ($score)")

                UrlSecurityResult(
                    requestedUrl = rawInput,
                    finalUrl = finalUrl,
                    isHttps = isHttps,
                    httpStatusCode = response.code,
                    protocolVersion = proto,
                    cipherSuite = handshake?.cipherSuite?.javaName ?: "None",
                    latencyMs = latency,
                    certificate = certSummary,
                    headers = headerChecks,
                    serverBanner = serverBanner,
                    cookieFindings = cookieFindings,
                    grade = grade,
                    score = score,
                    findings = findings
                )
            }
        } catch (e: Exception) {
            repository.logError("UrlChecker", "Failed inspecting $normalized", e)
            UrlSecurityResult(
                requestedUrl = rawInput,
                finalUrl = normalized,
                isHttps = normalized.startsWith("https://"),
                httpStatusCode = 0,
                protocolVersion = "Error",
                cipherSuite = "None",
                latencyMs = System.currentTimeMillis() - t0,
                certificate = null,
                headers = emptyList(),
                serverBanner = null,
                grade = "ERR",
                score = 0,
                findings = listOf("Koneksi/TLS gagal: ${e.message ?: "Error tidak diketahui"}"),
                error = e.message ?: "Request failed"
            )
        }
    }
}
