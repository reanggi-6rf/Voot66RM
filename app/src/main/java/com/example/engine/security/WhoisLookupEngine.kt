package com.example.engine.security

import com.example.data.local.ToolkitRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class WhoisResult(
    val query: String,
    val queryType: String, // DOMAIN or IP
    val handle: String,
    val name: String,
    val country: String,
    val status: List<String>,
    val events: Map<String, String>,
    val nameservers: List<String>,
    val registrar: String,
    val sourceUrl: String,
    val latencyMs: Long,
    val error: String? = null
) {
    fun toMarkdownReport(): String = buildString {
        appendLine("## WHOIS / RDAP Lookup: $query ($queryType)")
        if (error != null) {
            appendLine("- **Error**: $error")
            return@buildString
        }
        appendLine("- **Sumber**: $sourceUrl (${latencyMs}ms)")
        if (handle.isNotBlank()) appendLine("- **Handle / Range**: $handle")
        if (name.isNotBlank()) appendLine("- **Nama / Organisasi**: $name")
        if (registrar.isNotBlank()) appendLine("- **Registrar**: $registrar")
        if (country.isNotBlank()) appendLine("- **Negara**: $country")
        if (status.isNotEmpty()) appendLine("- **Status**: ${status.joinToString(", ")}")
        if (events.isNotEmpty()) {
            appendLine("- **Tanggal Penting**:")
            events.forEach { (k, v) -> appendLine("  - $k: $v") }
        }
        if (nameservers.isNotEmpty()) {
            appendLine("- **Nameservers**: ${nameservers.joinToString(", ")}")
        }
    }
}

class WhoisLookupEngine(private val repository: ToolkitRepository) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun lookup(rawTarget: String): WhoisResult = withContext(Dispatchers.IO) {
        val target = rawTarget.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        val t0 = System.currentTimeMillis()

        if (target.isBlank()) {
            return@withContext WhoisResult(
                query = rawTarget,
                queryType = "UNKNOWN",
                handle = "",
                name = "",
                country = "",
                status = emptyList(),
                events = emptyMap(),
                nameservers = emptyList(),
                registrar = "",
                sourceUrl = "",
                latencyMs = 0,
                error = "Target domain atau IP tidak boleh kosong."
            )
        }

        val isIp = target.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) || target.contains(":")
        val queryType = if (isIp) "IP" else "DOMAIN"
        val encoded = URLEncoder.encode(target, "UTF-8")
        val url = if (isIp) "https://rdap.org/ip/$encoded" else "https://rdap.org/domain/$encoded"

        try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "HackerToolkit-SecurityAuditor/1.0")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val latency = System.currentTimeMillis() - t0
                if (!resp.isSuccessful) {
                    val errMsg = "RDAP HTTP ${resp.code}: ${resp.message}"
                    repository.logWarn("Whois", "$target -> $errMsg")
                    return@withContext WhoisResult(
                        query = target,
                        queryType = queryType,
                        handle = "",
                        name = "",
                        country = "",
                        status = emptyList(),
                        events = emptyMap(),
                        nameservers = emptyList(),
                        registrar = "",
                        sourceUrl = url,
                        latencyMs = latency,
                        error = errMsg
                    )
                }
                val body = resp.body?.string().orEmpty()
                val parsed = parseRdapJson(target, queryType, url, latency, body)
                repository.logInfo("Whois", "Resolved RDAP $target in ${latency}ms")
                parsed
            }
        } catch (e: Exception) {
            repository.logError("Whois", "RDAP lookup failed for $target", e)
            WhoisResult(
                query = target,
                queryType = queryType,
                handle = "",
                name = "",
                country = "",
                status = emptyList(),
                events = emptyMap(),
                nameservers = emptyList(),
                registrar = "",
                sourceUrl = url,
                latencyMs = System.currentTimeMillis() - t0,
                error = "${e.javaClass.simpleName}: ${e.message}"
            )
        }
    }

    companion object {
        fun parseRdapJson(
            query: String,
            queryType: String,
            sourceUrl: String,
            latencyMs: Long,
            rawJson: String
        ): WhoisResult {
            val json = JSONObject(rawJson)
            val handle = json.optString("handle", "")
                .ifBlank {
                    val start = json.optString("startAddress", "")
                    val end = json.optString("endAddress", "")
                    if (start.isNotBlank() && end.isNotBlank()) "$start - $end" else ""
                }
            val name = json.optString("ldhName", "")
                .ifBlank { json.optString("name", "") }
            val country = json.optString("country", "")

            val statusList = mutableListOf<String>()
            val statusArr = json.optJSONArray("status")
            if (statusArr != null) {
                for (i in 0 until statusArr.length()) {
                    statusList += statusArr.optString(i)
                }
            }

            val eventsMap = linkedMapOf<String, String>()
            val eventsArr = json.optJSONArray("events")
            if (eventsArr != null) {
                for (i in 0 until eventsArr.length()) {
                    val ev = eventsArr.optJSONObject(i) ?: continue
                    val action = ev.optString("eventAction", "")
                    val date = ev.optString("eventDate", "")
                    if (action.isNotBlank() && date.isNotBlank()) {
                        eventsMap[action] = date
                    }
                }
            }

            val nsList = mutableListOf<String>()
            val nsArr = json.optJSONArray("nameservers")
            if (nsArr != null) {
                for (i in 0 until nsArr.length()) {
                    val ns = nsArr.optJSONObject(i)?.optString("ldhName", "").orEmpty()
                    if (ns.isNotBlank()) nsList += ns
                }
            }

            var registrar = ""
            val entities = json.optJSONArray("entities")
            if (entities != null) {
                for (i in 0 until entities.length()) {
                    val ent = entities.optJSONObject(i) ?: continue
                    val rolesArr = ent.optJSONArray("roles")
                    val roles = buildList {
                        if (rolesArr != null) {
                            for (j in 0 until rolesArr.length()) add(rolesArr.optString(j))
                        }
                    }
                    if ("registrar" in roles || registrar.isBlank()) {
                        val vcard = ent.optJSONArray("vcardArray")?.optJSONArray(1)
                        if (vcard != null) {
                            for (k in 0 until vcard.length()) {
                                val row = vcard.optJSONArray(k) ?: continue
                                if (row.optString(0) == "fn") {
                                    val fn = row.optString(3, "")
                                    if (fn.isNotBlank()) {
                                        registrar = fn
                                        break
                                    }
                                }
                            }
                        }
                        if (registrar.isBlank()) {
                            registrar = ent.optString("handle", "")
                        }
                    }
                }
            }

            return WhoisResult(
                query = query,
                queryType = queryType,
                handle = handle,
                name = name,
                country = country,
                status = statusList.filter { it.isNotBlank() },
                events = eventsMap,
                nameservers = nsList,
                registrar = registrar,
                sourceUrl = sourceUrl,
                latencyMs = latencyMs
            )
        }
    }
}
