package com.example.engine.security

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.cert.X509Certificate
import java.util.Date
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
    val signatureAlgorithm: String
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
    val grade: String,
    val score: Int,
    val findings: List<String>,
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## URL & TLS Security Audit: $requestedUrl")
        appendLine("- **Final URL**: $finalUrl")
        appendLine("- **HTTP Status**: $httpStatusCode | **Grade**: $grade ($score/100)")
        appendLine("- **TLS / Cipher**: $protocolVersion / $cipherSuite")
        appendLine("- **Latency**: ${latencyMs}ms")
        certificate?.let { cert ->
            appendLine()
            appendLine("### TLS Certificate")
            appendLine("- **Subject**: ${cert.subject}")
            appendLine("- **Issuer**: ${cert.issuer}")
            appendLine("- **Valid Until**: ${cert.validUntil} (${cert.daysRemaining} days left)")
            appendLine("- **Algorithm**: ${cert.signatureAlgorithm}")
        }
        appendLine()
        appendLine("### HTTP Security Headers")
        headers.forEach {
            appendLine("- **${it.headerName}**: ${if (it.present) "Present (${it.value})" else "Missing — ${it.recommendation}"}")
        }
        if (findings.isNotEmpty()) {
            appendLine()
            appendLine("### Findings")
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

                val leafCert = handshake?.peerCertificates?.firstOrNull() as? X509Certificate
                val certSummary = leafCert?.let { cert ->
                    val now = Date()
                    val daysLeft = (cert.notAfter.time - now.time) / (1000L * 60 * 60 * 24)
                    TlsCertSummary(
                        subject = cert.subjectX500Principal.name,
                        issuer = cert.issuerX500Principal.name,
                        validFrom = cert.notBefore.toString(),
                        validUntil = cert.notAfter.toString(),
                        daysRemaining = daysLeft,
                        isExpired = now.after(cert.notAfter),
                        signatureAlgorithm = cert.sigAlgName
                    )
                }

                val hsts = response.header("Strict-Transport-Security")
                val csp = response.header("Content-Security-Policy")
                val xfo = response.header("X-Frame-Options")
                val xcto = response.header("X-Content-Type-Options")
                val referrer = response.header("Referrer-Policy")
                val permsPolicy = response.header("Permissions-Policy")
                val serverBanner = response.header("Server")

                val headerChecks = listOf(
                    SecurityHeaderCheck(
                        "Strict-Transport-Security",
                        hsts != null,
                        hsts,
                        "Enable HSTS to prevent SSL stripping attacks."
                    ),
                    SecurityHeaderCheck(
                        "Content-Security-Policy",
                        csp != null,
                        csp?.take(80),
                        "Define CSP to mitigate XSS and injection."
                    ),
                    SecurityHeaderCheck(
                        "X-Frame-Options",
                        xfo != null,
                        xfo,
                        "Set DENY or SAMEORIGIN to block clickjacking."
                    ),
                    SecurityHeaderCheck(
                        "X-Content-Type-Options",
                        xcto != null,
                        xcto,
                        "Set 'nosniff' to prevent MIME-type confusion."
                    ),
                    SecurityHeaderCheck(
                        "Referrer-Policy",
                        referrer != null,
                        referrer,
                        "Restrict referrer leakage across origins."
                    ),
                    SecurityHeaderCheck(
                        "Permissions-Policy",
                        permsPolicy != null,
                        permsPolicy?.take(80),
                        "Restrict powerful browser APIs."
                    )
                )

                val findings = mutableListOf<String>()
                var score = 100
                if (!isHttps) {
                    score -= 40
                    findings += "Connection is unencrypted HTTP; traffic can be intercepted."
                }
                if (certSummary?.isExpired == true) {
                    score -= 35
                    findings += "TLS certificate is expired."
                } else if (certSummary != null && certSummary.daysRemaining < 15) {
                    score -= 10
                    findings += "TLS certificate expires soon (${certSummary.daysRemaining} days)."
                }
                val proto = handshake?.tlsVersion?.javaName ?: "None (Plaintext)"
                if (proto.contains("TLSv1.0") || proto.contains("TLSv1.1")) {
                    score -= 20
                    findings += "Legacy TLS protocol ($proto) negotiated."
                }
                headerChecks.filter { !it.present }.forEach {
                    score -= 7
                }
                if (!serverBanner.isNullOrBlank()) {
                    findings += "Server header discloses technology stack: $serverBanner"
                }
                if (normalized.startsWith("http://") && isHttps) {
                    findings += "HTTP automatically redirected to HTTPS (good practice)."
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
                findings = listOf("Connection failed: ${e.message ?: "Unknown network/TLS error"}"),
                error = e.message ?: "Request failed"
            )
        }
    }
}
