package com.example.engine.tools

import android.util.Base64
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

data class FileHashResult(
    val md5: String,
    val sha1: String,
    val sha256: String,
    val bytesProcessed: Long
)

data class PasswordStrengthResult(
    val length: Int,
    val poolSize: Int,
    val poolEntropyBits: Double,
    val shannonEntropyBits: Double,
    val scorePercent: Int,
    val label: String,
    val estimatedCrackTimeOffline: String,
    val suggestions: List<String>
)

object MathAndCryptoEngine {

    // Real MessageDigest hashing
    fun computeHash(input: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    // Real streaming file hashing (MD5, SHA-1, SHA-256) in a single pass
    fun computeStreamHashes(inputStream: InputStream): FileHashResult {
        val md5 = MessageDigest.getInstance("MD5")
        val sha1 = MessageDigest.getInstance("SHA-1")
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        var totalBytes = 0L

        inputStream.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                md5.update(buffer, 0, read)
                sha1.update(buffer, 0, read)
                sha256.update(buffer, 0, read)
                totalBytes += read
            }
        }

        return FileHashResult(
            md5 = md5.digest().joinToString("") { "%02x".format(it) },
            sha1 = sha1.digest().joinToString("") { "%02x".format(it) },
            sha256 = sha256.digest().joinToString("") { "%02x".format(it) },
            bytesProcessed = totalBytes
        )
    }

    // Real entropy-based password strength analyzer (defensive tool only)
    fun analyzePasswordStrength(password: String): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(
                length = 0,
                poolSize = 0,
                poolEntropyBits = 0.0,
                shannonEntropyBits = 0.0,
                scorePercent = 0,
                label = "Kosong",
                estimatedCrackTimeOffline = "Instan",
                suggestions = listOf("Masukkan password untuk menghitung entropi.")
            )
        }

        val hasLower = password.any { it.isLowerCase() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }

        var pool = 0
        if (hasLower) pool += 26
        if (hasUpper) pool += 26
        if (hasDigit) pool += 10
        if (hasSymbol) pool += 33
        if (pool == 0) pool = 26

        val log2 = { x: Double -> ln(x) / ln(2.0) }
        val poolEntropy = password.length * log2(pool.toDouble())

        val freq = password.groupingBy { it }.eachCount()
        var shannonPerChar = 0.0
        val lenD = password.length.toDouble()
        freq.values.forEach { count ->
            val p = count / lenD
            shannonPerChar -= p * log2(p)
        }
        val shannonTotal = shannonPerChar * lenD

        val tips = mutableListOf<String>()
        if (password.length < 12) tips += "Gunakan minimal 12–16 karakter."
        if (!hasUpper) tips += "Tambahkan huruf kapital (A-Z)."
        if (!hasLower) tips += "Tambahkan huruf kecil (a-z)."
        if (!hasDigit) tips += "Tambahkan angka (0-9)."
        if (!hasSymbol) tips += "Tambahkan simbol (!@#\$% dll.)."

        val hasRepeat = Regex("(.)\\1{2,}").containsMatchIn(password)
        val penalty = if (hasRepeat) {
            tips += "Hindari karakter berulang berurutan (mis. 'aaa', '111')."
            10.0
        } else 0.0

        val lower = password.lowercase()
        val hasCommonSeq = listOf("1234", "abcd", "qwerty", "password", "admin", "letmein").any { it in lower }
        val seqPenalty = if (hasCommonSeq) {
            tips += "Hindari pola umum seperti '1234', 'qwerty', atau 'password'."
            18.0
        } else 0.0

        val effectiveEntropy = (minOf(poolEntropy, shannonTotal * 1.35) - penalty - seqPenalty).coerceAtLeast(0.0)
        val score = ((effectiveEntropy / 96.0) * 100.0).toInt().coerceIn(0, 100)

        val label = when {
            effectiveEntropy < 28 -> "Sangat Lemah"
            effectiveEntropy < 40 -> "Lemah"
            effectiveEntropy < 60 -> "Sedang"
            effectiveEntropy < 80 -> "Kuat"
            else -> "Sangat Kuat"
        }

        // Offline fast hash estimate at 10^10 guesses/sec (worst-case conservative estimate)
        val seconds = if (effectiveEntropy >= 100.0) Double.MAX_VALUE
        else 2.0.pow(effectiveEntropy - 1.0) / 1e10
        val crackTime = formatDuration(seconds)

        if (tips.isEmpty()) tips += "Kombinasi dan entropi password sudah sangat baik."

        return PasswordStrengthResult(
            length = password.length,
            poolSize = pool,
            poolEntropyBits = poolEntropy,
            shannonEntropyBits = shannonTotal,
            scorePercent = score,
            label = label,
            estimatedCrackTimeOffline = crackTime,
            suggestions = tips
        )
    }

    private fun formatDuration(seconds: Double): String = when {
        seconds < 1.0 -> "< 1 detik"
        seconds < 60.0 -> "${seconds.toInt()} detik"
        seconds < 3600.0 -> "${(seconds / 60).toInt()} menit"
        seconds < 86400.0 -> "${(seconds / 3600).toInt()} jam"
        seconds < 31_536_000.0 -> "${(seconds / 86400).toInt()} hari"
        seconds < 31_536_000.0 * 1_000 -> "${(seconds / 31_536_000.0).toInt()} tahun"
        seconds < 31_536_000.0 * 1_000_000 -> "${(seconds / (31_536_000.0 * 1_000)).toInt()} ribu tahun"
        seconds < 31_536_000.0 * 1_000_000_000 -> "${(seconds / (31_536_000.0 * 1_000_000)).toInt()} juta tahun"
        else -> "> 1 miliar tahun"
    }

    // Real Base64 encode/decode (uses java.util.Base64 fallback or android.util.Base64 safely)
    fun base64Encode(input: String): String {
        return runCatching {
            Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }.getOrElse {
            java.util.Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))
        }
    }

    fun base64Decode(input: String): Result<String> = runCatching {
        val clean = input.trim()
        val decoded = runCatching {
            Base64.decode(clean, Base64.DEFAULT)
        }.getOrElse {
            java.util.Base64.getDecoder().decode(clean)
        }
        String(decoded, Charsets.UTF_8)
    }

    // Real SecureRandom cryptographic password generator
    fun generatePassword(
        length: Int,
        useUpper: Boolean,
        useLower: Boolean,
        useDigits: Boolean,
        useSymbols: Boolean
    ): String {
        val pool = buildString {
            if (useUpper) append("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
            if (useLower) append("abcdefghijklmnopqrstuvwxyz")
            if (useDigits) append("0123456789")
            if (useSymbols) append("!@#\$%^&*()-_=+[]{}<>?")
        }.ifEmpty { "abcdefghijklmnopqrstuvwxyz0123456789" }

        val rng = SecureRandom()
        return buildString(length.coerceIn(4, 128)) {
            repeat(length.coerceIn(4, 128)) {
                append(pool[rng.nextInt(pool.length)])
            }
        }
    }

    fun generateHexToken(bytesCount: Int): String {
        val bytes = ByteArray(bytesCount.coerceIn(4, 64))
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    // Real Recursive-Descent Mathematical Expression Evaluator
    fun evaluateExpression(expression: String): Result<Double> = runCatching {
        val clean = expression.replace("×", "*").replace("÷", "/").replace(" ", "")
        require(clean.isNotEmpty()) { "Ekspresi kosong" }
        object {
            var pos = -1
            var ch = 0

            fun nextChar() {
                ch = if (++pos < clean.length) clean[pos].code else -1
            }

            fun eat(charToEat: Int): Boolean {
                while (ch == ' '.code) nextChar()
                if (ch == charToEat) {
                    nextChar()
                    return true
                }
                return false
            }

            fun parse(): Double {
                nextChar()
                val x = parseExpression()
                if (pos < clean.length) error("Karakter tak terduga: '${ch.toChar()}'")
                return x
            }

            fun parseExpression(): Double {
                var x = parseTerm()
                while (true) {
                    x = when {
                        eat('+'.code) -> x + parseTerm()
                        eat('-'.code) -> x - parseTerm()
                        else -> return x
                    }
                }
            }

            fun parseTerm(): Double {
                var x = parseFactor()
                while (true) {
                    x = when {
                        eat('*'.code) -> x * parseFactor()
                        eat('/'.code) -> {
                            val d = parseFactor()
                            require(d != 0.0) { "Pembagian dengan nol" }
                            x / d
                        }
                        eat('%'.code) -> x % parseFactor()
                        else -> return x
                    }
                }
            }

            fun parseFactor(): Double {
                if (eat('+'.code)) return parseFactor()
                if (eat('-'.code)) return -parseFactor()
                var x: Double
                val startPos = pos
                when {
                    eat('('.code) -> {
                        x = parseExpression()
                        if (!eat(')'.code)) error("Tanda kurung ')' hilang")
                    }
                    (ch in '0'.code..'9'.code) || ch == '.'.code -> {
                        while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                        x = clean.substring(startPos, pos).toDouble()
                    }
                    ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code -> {
                        while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                        val name = clean.substring(startPos, pos).lowercase()
                        when (name) {
                            "pi" -> x = PI
                            "e" -> x = E
                            else -> {
                                x = parseFactor()
                                x = when (name) {
                                    "sqrt" -> sqrt(x)
                                    "sin" -> sin(Math.toRadians(x))
                                    "cos" -> cos(Math.toRadians(x))
                                    "tan" -> tan(Math.toRadians(x))
                                    "log" -> log10(x)
                                    "ln" -> ln(x)
                                    "abs" -> abs(x)
                                    else -> error("Fungsi tidak dikenal: $name")
                                }
                            }
                        }
                    }
                    else -> error("Ekspresi tidak valid di posisi $pos")
                }
                if (eat('^'.code)) x = x.pow(parseFactor())
                return x
            }
        }.parse()
    }

    // Real Unit Converter
    enum class UnitCategory(val label: String, val units: List<Pair<String, Double>>) {
        LENGTH(
            "Panjang",
            listOf("mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0, "in" to 0.0254, "ft" to 0.3048, "mi" to 1609.344)
        ),
        WEIGHT(
            "Berat",
            listOf("mg" to 0.000001, "g" to 0.001, "kg" to 1.0, "ton" to 1000.0, "oz" to 0.0283495, "lb" to 0.453592)
        ),
        DATA(
            "Data",
            listOf("B" to 1.0, "KB" to 1024.0, "MB" to 1024.0 * 1024, "GB" to 1024.0 * 1024 * 1024, "TB" to 1024.0 * 1024 * 1024 * 1024)
        ),
        TIME(
            "Waktu",
            listOf("ms" to 0.001, "s" to 1.0, "min" to 60.0, "hour" to 3600.0, "day" to 86400.0)
        ),
        SPEED(
            "Kecepatan",
            listOf("m/s" to 1.0, "km/h" to 1.0 / 3.6, "mph" to 0.44704, "knot" to 0.514444)
        )
    }

    fun convertUnit(value: Double, category: UnitCategory, fromUnit: String, toUnit: String): Double {
        val fromFactor = category.units.first { it.first == fromUnit }.second
        val toFactor = category.units.first { it.first == toUnit }.second
        return (value * fromFactor) / toFactor
    }

    fun convertTemperature(value: Double, from: String, to: String): Double {
        val celsius = when (from) {
            "F" -> (value - 32.0) * 5.0 / 9.0
            "K" -> value - 273.15
            else -> value
        }
        return when (to) {
            "F" -> celsius * 9.0 / 5.0 + 32.0
            "K" -> celsius + 273.15
            else -> celsius
        }
    }
}
