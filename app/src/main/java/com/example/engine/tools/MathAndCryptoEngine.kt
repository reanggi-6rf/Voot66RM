package com.example.engine.tools

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.PI
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object MathAndCryptoEngine {

    // Real MessageDigest hashing
    fun computeHash(input: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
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
