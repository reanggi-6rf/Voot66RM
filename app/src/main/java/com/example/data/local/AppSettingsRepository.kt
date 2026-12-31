package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "toolkit_settings")

enum class AccentPreset(val label: String, val hex: Long) {
    CYBER_CYAN("Cyber Cyan", 0xFF00E5FF),
    MATRIX_EMERALD("Matrix Emerald", 0xFF10B981),
    ELECTRIC_VIOLET("Electric Violet", 0xFF8B5CF6),
    AMBER_PULSE("Amber Pulse", 0xFFF59E0B)
}

data class ToolkitSettings(
    val darkTheme: Boolean = true,
    val accentPreset: AccentPreset = AccentPreset.CYBER_CYAN,
    val terminalFontSizeSp: Int = 13,
    val portTimeoutMs: Int = 600,
    val dnsServer: String = "1.1.1.1",
    val autoSaveScans: Boolean = true,
    val verboseDiagnostics: Boolean = true,
    val authorizationConfirmedDefault: Boolean = false
)

class AppSettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ACCENT = stringPreferencesKey("accent_preset")
        val TERMINAL_FONT_SIZE = intPreferencesKey("terminal_font_size")
        val PORT_TIMEOUT_MS = intPreferencesKey("port_timeout_ms")
        val DNS_SERVER = stringPreferencesKey("dns_server")
        val AUTO_SAVE_SCANS = booleanPreferencesKey("auto_save_scans")
        val VERBOSE_DIAGNOSTICS = booleanPreferencesKey("verbose_diagnostics")
        val AUTH_DEFAULT = booleanPreferencesKey("auth_confirmed_default")
    }

    val settingsFlow: Flow<ToolkitSettings> = context.dataStore.data.map { prefs ->
        val accentName = prefs[Keys.ACCENT] ?: AccentPreset.CYBER_CYAN.name
        val accent = runCatching { AccentPreset.valueOf(accentName) }
            .getOrDefault(AccentPreset.CYBER_CYAN)
        ToolkitSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            accentPreset = accent,
            terminalFontSizeSp = (prefs[Keys.TERMINAL_FONT_SIZE] ?: 13).coerceIn(10, 20),
            portTimeoutMs = (prefs[Keys.PORT_TIMEOUT_MS] ?: 600).coerceIn(150, 5000),
            dnsServer = prefs[Keys.DNS_SERVER] ?: "1.1.1.1",
            autoSaveScans = prefs[Keys.AUTO_SAVE_SCANS] ?: true,
            verboseDiagnostics = prefs[Keys.VERBOSE_DIAGNOSTICS] ?: true,
            authorizationConfirmedDefault = prefs[Keys.AUTH_DEFAULT] ?: false
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit { it[Keys.ACCENT] = preset.name }
    }

    suspend fun setTerminalFontSize(sp: Int) {
        context.dataStore.edit { it[Keys.TERMINAL_FONT_SIZE] = sp.coerceIn(10, 20) }
    }

    suspend fun setPortTimeoutMs(ms: Int) {
        context.dataStore.edit { it[Keys.PORT_TIMEOUT_MS] = ms.coerceIn(150, 5000) }
    }

    suspend fun setDnsServer(dns: String) {
        context.dataStore.edit { it[Keys.DNS_SERVER] = dns }
    }

    suspend fun setAutoSaveScans(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SAVE_SCANS] = enabled }
    }

    suspend fun setVerboseDiagnostics(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VERBOSE_DIAGNOSTICS] = enabled }
    }

    suspend fun setAuthorizationDefault(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTH_DEFAULT] = enabled }
    }
}
