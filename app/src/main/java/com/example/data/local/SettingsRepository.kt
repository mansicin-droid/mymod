package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.SipTransport
import com.example.data.security.SecretCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aramaDataStore: DataStore<Preferences> by preferencesDataStore(name = "arama_settings")

class SettingsRepository(private val context: Context) {
  private object Keys {
    val tailscaleApiTokenEnc = stringPreferencesKey("tailscale_api_token_enc")
    val selectedExitNodeName = stringPreferencesKey("selected_exit_node_name")
    val exitNodeHost = stringPreferencesKey("exit_node_host")
    val exitNodePort = intPreferencesKey("exit_node_port")
    val expectedCountry = stringPreferencesKey("expected_country")
    val sipDomain = stringPreferencesKey("sip_domain")
    val sipPort = intPreferencesKey("sip_port")
    val sipTransport = stringPreferencesKey("sip_transport")
    val sipUsername = stringPreferencesKey("sip_username")
    val sipPasswordEnc = stringPreferencesKey("sip_password_enc")
    val callerId = stringPreferencesKey("caller_id")
    val lastSavedAtMs = longPreferencesKey("last_saved_at_ms")
  }

  val settingsFlow: Flow<AppSettings> = context.aramaDataStore.data.map { prefs ->
    val transportStr = prefs[Keys.sipTransport] ?: SipTransport.UDP.name
    val transport = runCatching { SipTransport.valueOf(transportStr) }.getOrDefault(SipTransport.UDP)
    AppSettings(
      tailscaleApiToken = SecretCipher.decrypt(prefs[Keys.tailscaleApiTokenEnc].orEmpty()),
      selectedExitNodeName = prefs[Keys.selectedExitNodeName].orEmpty(),
      exitNodeHost = prefs[Keys.exitNodeHost].orEmpty(),
      exitNodePort = prefs[Keys.exitNodePort] ?: 443,
      expectedCountry = prefs[Keys.expectedCountry] ?: "RU",
      sipDomain = prefs[Keys.sipDomain] ?: "sip.exolve.ru",
      sipPort = prefs[Keys.sipPort] ?: 5060,
      sipTransport = transport,
      sipUsername = prefs[Keys.sipUsername].orEmpty(),
      sipPassword = SecretCipher.decrypt(prefs[Keys.sipPasswordEnc].orEmpty()),
      callerId = prefs[Keys.callerId].orEmpty(),
      lastSavedAtMs = prefs[Keys.lastSavedAtMs] ?: 0L,
    )
  }

  suspend fun saveSettings(settings: AppSettings) {
    val encryptedPassword = SecretCipher.encrypt(settings.sipPassword)
    val encryptedToken = SecretCipher.encrypt(settings.tailscaleApiToken)
    context.aramaDataStore.edit { prefs ->
      prefs[Keys.tailscaleApiTokenEnc] = encryptedToken
      prefs[Keys.selectedExitNodeName] = settings.selectedExitNodeName.trim()
      prefs[Keys.exitNodeHost] = settings.exitNodeHost.trim()
      prefs[Keys.exitNodePort] = settings.exitNodePort.coerceIn(1, 65535)
      prefs[Keys.expectedCountry] = settings.expectedCountry.trim().uppercase().ifBlank { "RU" }
      prefs[Keys.sipDomain] = settings.sipDomain.trim().ifBlank { "sip.exolve.ru" }
      prefs[Keys.sipPort] = settings.sipPort.coerceIn(1, 65535)
      prefs[Keys.sipTransport] = settings.sipTransport.name
      prefs[Keys.sipUsername] = settings.sipUsername.trim()
      prefs[Keys.sipPasswordEnc] = encryptedPassword
      prefs[Keys.callerId] = settings.callerId.trim()
      prefs[Keys.lastSavedAtMs] = System.currentTimeMillis()
    }
  }

  suspend fun saveTailscaleToken(token: String) {
    val encrypted = SecretCipher.encrypt(token.trim())
    context.aramaDataStore.edit { prefs ->
      prefs[Keys.tailscaleApiTokenEnc] = encrypted
      prefs[Keys.lastSavedAtMs] = System.currentTimeMillis()
    }
  }

  suspend fun selectExitNode(host: String, displayName: String) {
    context.aramaDataStore.edit { prefs ->
      prefs[Keys.exitNodeHost] = host.trim()
      prefs[Keys.selectedExitNodeName] = displayName.trim()
      prefs[Keys.lastSavedAtMs] = System.currentTimeMillis()
    }
  }

  suspend fun saveSipQuick(domain: String, username: String, password: String) {
    val encryptedPassword = SecretCipher.encrypt(password)
    context.aramaDataStore.edit { prefs ->
      prefs[Keys.sipDomain] = domain.trim().ifBlank { "sip.exolve.ru" }
      prefs[Keys.sipUsername] = username.trim()
      prefs[Keys.sipPasswordEnc] = encryptedPassword
      prefs[Keys.lastSavedAtMs] = System.currentTimeMillis()
    }
  }
}
