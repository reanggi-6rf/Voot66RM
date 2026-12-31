package com.example.engine.learn

data class LearningQuiz(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class LearningModule(
    val id: String,
    val title: String,
    val category: String,
    val readMinutes: Int,
    val summary: String,
    val keyConcepts: List<String>,
    val practicalChecklist: List<String>,
    val recommendedCommand: String?,
    val quiz: LearningQuiz
)

object LearningCenterData {
    val modules: List<LearningModule> = listOf(
        LearningModule(
            id = "ethics_scope",
            title = "Authorized Scope & Ethical Testing",
            category = "Governance",
            readMinutes = 4,
            summary = "Understand legal boundaries, Rules of Engagement (RoE), and responsible disclosure before running any network or host audit.",
            keyConcepts = listOf(
                "Written Authorization: Always obtain explicit permission from the asset owner before scanning external IPs or corporate networks.",
                "Least-Intrusive Probing: Start with passive checks (DNS, TLS cert, HTTP headers) before active TCP port checks.",
                "Data Minimization: Never collect, store, or share user credentials or private traffic."
            ),
            practicalChecklist = listOf(
                "Verify target hostname/IP belongs to your lab, localhost, or authorized scope.",
                "Confirm scan timeout and rate limits to avoid disrupting production services.",
                "Document timestamps and scope in your exported security report."
            ),
            recommendedCommand = "sysinfo",
            quiz = LearningQuiz(
                question = "What must be verified before scanning a server's TCP ports?",
                options = listOf(
                    "Explicit ownership or written authorization for that target",
                    "Only that the server responds to HTTP",
                    "Using the largest possible thread count"
                ),
                correctIndex = 0,
                explanation = "Active port probing against third-party systems without authorization violates law and ethical security standards."
            )
        ),
        LearningModule(
            id = "tls_headers",
            title = "TLS Certificates & HTTP Security Headers",
            category = "Web Security",
            readMinutes = 5,
            summary = "Learn how HTTPS handshakes, X.509 certificate chains, HSTS, CSP, and X-Frame-Options protect users from interception and XSS.",
            keyConcepts = listOf(
                "TLS 1.3 & Cipher Suites: Modern TLS eliminates weak CBC/RC4 ciphers and provides forward secrecy.",
                "HSTS (Strict-Transport-Security): Forces clients to use HTTPS, preventing SSL-stripping downgrade attacks.",
                "CSP & X-Content-Type-Options: Mitigate Cross-Site Scripting (XSS) and MIME-sniffing exploits."
            ),
            practicalChecklist = listOf(
                "Run URL Security Checker on your own domain.",
                "Confirm certificate validity days remaining > 30 days.",
                "Verify HSTS, CSP, and X-Frame-Options are present."
            ),
            recommendedCommand = "urlcheck https://example.com",
            quiz = LearningQuiz(
                question = "Which HTTP response header instructs browsers never to downgrade a site to plaintext HTTP?",
                options = listOf(
                    "X-Powered-By",
                    "Strict-Transport-Security (HSTS)",
                    "Cache-Control"
                ),
                correctIndex = 1,
                explanation = "HSTS enforces HTTPS connections and blocks SSL-stripping downgrade attempts."
            )
        ),
        LearningModule(
            id = "dns_doh",
            title = "DNS Resolution & DNS-over-HTTPS (DoH)",
            category = "Network Security",
            readMinutes = 4,
            summary = "Explore how domain names resolve via A/AAAA/MX/TXT/NS records and how DoH encrypts queries against on-path spoofing.",
            keyConcepts = listOf(
                "Record Types: A/AAAA map hostnames to IPs, MX routes mail, TXT carries SPF/DMARC domain verification.",
                "Plaintext UDP/53 Risk: Traditional DNS queries can be observed or spoofed on untrusted public Wi-Fi.",
                "DNS-over-HTTPS (DoH): Wraps DNS queries inside TLS to protect query confidentiality and integrity."
            ),
            practicalChecklist = listOf(
                "Inspect A, AAAA, MX, and TXT records in the DNS Lookup tool.",
                "Compare system resolver output vs Cloudflare/Google DoH records.",
                "Check SPF/DMARC TXT records on your organization domain."
            ),
            recommendedCommand = "dns example.com",
            quiz = LearningQuiz(
                question = "Which DNS record type commonly stores SPF and domain ownership verification policies?",
                options = listOf("TXT", "PTR", "MX"),
                correctIndex = 0,
                explanation = "TXT records hold arbitrary text strings including SPF, DKIM, and DMARC policies."
            )
        ),
        LearningModule(
            id = "wifi_hardening",
            title = "Wi-Fi Encryption & Android 10+ Privacy",
            category = "Wireless",
            readMinutes = 5,
            summary = "Compare Open, WEP, WPA2-PSK, and WPA3-SAE security protocols and understand why Android 10+ gates SSID/BSSID behind Location permissions.",
            keyConcepts = listOf(
                "WPA3-SAE: Replaces 4-way handshake PSK with Simultaneous Authentication of Equals, resisting offline dictionary attacks.",
                "Open & WEP Risks: Traffic on open networks without OWE/VPN is exposed to local eavesdropping.",
                "Android 10+ Location Gate: Because Wi-Fi BSSIDs can infer physical location, Android requires Fine Location / Nearby Wi-Fi permission."
            ),
            practicalChecklist = listOf(
                "Verify your router uses WPA2-AES or WPA3-SAE.",
                "Disable WPS and remote WAN administration on your gateway.",
                "Use the Wi-Fi Security tool to verify active signal and link security."
            ),
            recommendedCommand = "wifi",
            quiz = LearningQuiz(
                question = "Why does Android 10+ require Location permission to read Wi-Fi SSID and BSSID?",
                options = listOf(
                    "To boost antenna transmit power",
                    "Because nearby Wi-Fi BSSIDs can reveal the user's physical location",
                    "To bypass router passwords"
                ),
                correctIndex = 1,
                explanation = "Wi-Fi access point MAC addresses (BSSIDs) map to physical coordinates, so Android treats them as location-sensitive telemetry."
            )
        ),
        LearningModule(
            id = "android_appsec",
            title = "Android App Sandbox & Manifest Hardening",
            category = "Mobile Security",
            readMinutes = 6,
            summary = "Inspect how Android isolates apps with Linux UIDs, SELinux, signing certificates, and why debuggable or exported components create risk.",
            keyConcepts = listOf(
                "App Sandbox & SELinux: Each app runs under a unique Linux UID enforced by SELinux policies.",
                "android:debuggable & allowBackup: Debuggable builds permit debugger attachment; allowBackup can leak private preferences.",
                "Exported IPC Components: Activities, Services, and ContentProviders exported without permissions can be invoked by other apps."
            ),
            practicalChecklist = listOf(
                "Run App Security Analyzer on your installed or test APK.",
                "Ensure production APKs have debuggable=false and cleartextTraffic=false.",
                "Minimize dangerous runtime permissions (least privilege)."
            ),
            recommendedCommand = null,
            quiz = LearningQuiz(
                question = "Which manifest flag allows a debugger to attach to an Android app process?",
                options = listOf(
                    "android:debuggable=\"true\"",
                    "android:supportsRtl=\"true\"",
                    "android:hardwareAccelerated=\"true\""
                ),
                correctIndex = 0,
                explanation = "Release builds must always keep android:debuggable=false to prevent unauthorized JDWP inspection."
            )
        ),
        LearningModule(
            id = "linux_shell",
            title = "Android POSIX / Toybox Shell Essentials",
            category = "Linux Environment",
            readMinutes = 4,
            summary = "Use the built-in Android /system/bin/sh and Toybox environment for file checksums, interface inspection, and workspace scripting.",
            keyConcepts = listOf(
                "Toybox on Android: Modern Android ships Toybox providing standard POSIX utilities (ls, grep, sha256sum, ip, ps, df).",
                "App Sandbox Scope: Unprivileged apps operate inside their private UID sandbox without root access.",
                "Shell Scripting: Save repeatable audit scripts inside linux_env/scripts/ and execute them across terminal sessions."
            ),
            practicalChecklist = listOf(
                "Run 'tools' in the Terminal to list available system binaries.",
                "Execute 'sh ../scripts/sys_check.sh' in your workspace.",
                "Verify file integrity using 'sha256sum <filename>'."
            ),
            recommendedCommand = "tools",
            quiz = LearningQuiz(
                question = "Which utility bundle provides standard Linux CLI tools inside modern Android /system/bin?",
                options = listOf("Toybox", "DirectX", "Systemd-init"),
                correctIndex = 0,
                explanation = "Android uses Toybox in /system/bin to provide lightweight BSD-licensed POSIX command-line tools."
            )
        )
    )
}
