package com.pipocket.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pipocket.app.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "pi_pocket_prefs")

@Serializable
data class PairedHostRecord(
    val hostId: String,
    val hostName: String,
    val relayUrl: String,
    val roomToken: String,
    val hostPublicKeySpkiBase64: String,
    val localPrivateKeyPkcs8Base64: String,
    val localPublicKeySpkiBase64: String,
    val peerId: String,
)

@Serializable
data class PersistedSettings(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val fontSize: String = FontSizeMode.MD.name,
    val codeWrap: Boolean = false,
    val thinkingPolicy: String = ExpandPolicy.LIVE_ONLY.name,
    val toolPolicy: String = ExpandPolicy.ALWAYS_COLLAPSED.name,
    val skillPolicy: String = ExpandPolicy.ALWAYS_COLLAPSED.name,
    val subagentPolicy: String = ExpandPolicy.LIVE_ONLY.name,
    val showJumpRail: Boolean = true,
    val defaultApprovalGate: Boolean = false,
    val autoScroll: Boolean = true,
    val enterToSend: Boolean = true,
    val customUpdateUrl: String = "",
) {
    fun toAppSettings(): AppSettings = AppSettings(
        themeMode = runCatching { ThemeMode.valueOf(themeMode) }.getOrDefault(ThemeMode.SYSTEM),
        fontSize = runCatching { FontSizeMode.valueOf(fontSize) }.getOrDefault(FontSizeMode.MD),
        codeWrap = codeWrap,
        thinkingPolicy = runCatching { ExpandPolicy.valueOf(thinkingPolicy) }.getOrDefault(ExpandPolicy.LIVE_ONLY),
        toolPolicy = runCatching { ExpandPolicy.valueOf(toolPolicy) }.getOrDefault(ExpandPolicy.ALWAYS_COLLAPSED),
        skillPolicy = runCatching { ExpandPolicy.valueOf(skillPolicy) }.getOrDefault(ExpandPolicy.ALWAYS_COLLAPSED),
        subagentPolicy = runCatching { ExpandPolicy.valueOf(subagentPolicy) }.getOrDefault(ExpandPolicy.LIVE_ONLY),
        showJumpRail = showJumpRail,
        defaultApprovalGate = defaultApprovalGate,
        autoScroll = autoScroll,
        enterToSend = enterToSend,
        customUpdateUrl = customUpdateUrl,
    )

    companion object {
        fun from(s: AppSettings) = PersistedSettings(
            themeMode = s.themeMode.name,
            fontSize = s.fontSize.name,
            codeWrap = s.codeWrap,
            thinkingPolicy = s.thinkingPolicy.name,
            toolPolicy = s.toolPolicy.name,
            skillPolicy = s.skillPolicy.name,
            subagentPolicy = s.subagentPolicy.name,
            showJumpRail = s.showJumpRail,
            defaultApprovalGate = s.defaultApprovalGate,
            autoScroll = s.autoScroll,
            enterToSend = s.enterToSend,
            customUpdateUrl = s.customUpdateUrl,
        )
    }
}

class AppStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private val KEY_SETTINGS = stringPreferencesKey("settings_json")
        private val KEY_HOSTS = stringPreferencesKey("hosts_json")
        private val KEY_ACTIVE_HOST = stringPreferencesKey("active_host_id")
        private val KEY_FAVORITES = stringPreferencesKey("favorites_json")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        prefs[KEY_SETTINGS]?.let {
            runCatching { json.decodeFromString<PersistedSettings>(it).toAppSettings() }.getOrNull()
        } ?: AppSettings()
    }

    val hostsFlow: Flow<List<PairedHostRecord>> = context.dataStore.data.map { prefs ->
        prefs[KEY_HOSTS]?.let {
            runCatching { json.decodeFromString<List<PairedHostRecord>>(it) }.getOrNull()
        } ?: emptyList()
    }

    val activeHostIdFlow: Flow<String?> = context.dataStore.data.map { it[KEY_ACTIVE_HOST] }

    val favoritesFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_FAVORITES]?.let {
            runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SETTINGS] = json.encodeToString(PersistedSettings.from(settings))
        }
    }

    suspend fun saveHost(record: PairedHostRecord) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_HOSTS]?.let {
                runCatching { json.decodeFromString<List<PairedHostRecord>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = current.filterNot { it.hostId == record.hostId } + record
            prefs[KEY_HOSTS] = json.encodeToString(updated)
            prefs[KEY_ACTIVE_HOST] = record.hostId
        }
    }

    suspend fun setActiveHost(hostId: String) {
        context.dataStore.edit { it[KEY_ACTIVE_HOST] = hostId }
    }

    suspend fun toggleFavorite(path: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITES]?.let {
                runCatching { json.decodeFromString<List<String>>(it) }.getOrNull()
            } ?: emptyList()
            val updated = if (path in current) current - path else current + path
            prefs[KEY_FAVORITES] = json.encodeToString(updated)
        }
    }
}
