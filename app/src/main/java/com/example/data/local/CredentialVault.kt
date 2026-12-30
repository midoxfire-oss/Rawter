package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.routerDataStore by preferencesDataStore(name = "router_pro_prefs")

data class RouterConfig(
    val gatewayIp: String = "",
    val port: Int = 80,
    val useHttps: Boolean = false,
    val routerType: RouterType = RouterType.WEB_ONLY,
    val username: String = "admin",
    val hasPassword: Boolean = false,
    val pollingSeconds: Int = 30,
    val autoCutEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val completedHardeningIds: Set<String> = emptySet(),
    val routerName: String = "",
    val wifiSsid: String = "",
    val hasWifiPassword: Boolean = false,
    /** Last centrally fetched support number (digits only), cached for offline. */
    val centralSupportPhone: String = "",
) {
    val baseUrl: String
        get() {
            val scheme = if (useHttps) "https" else "http"
            val defaultPort = if (useHttps) 443 else 80
            val portSuffix = if (port == defaultPort || port <= 0) "" else ":$port"
            return "$scheme://${gatewayIp.trim()}$portSuffix"
        }
}

class CredentialVault(private val context: Context) {

    private object Keys {
        val GATEWAY_IP = stringPreferencesKey("gateway_ip")
        val PORT = intPreferencesKey("port")
        val USE_HTTPS = booleanPreferencesKey("use_https")
        val ROUTER_TYPE = stringPreferencesKey("router_type")
        val USERNAME = stringPreferencesKey("username")
        val PASSWORD_CT = stringPreferencesKey("password_ct")
        val PASSWORD_IV = stringPreferencesKey("password_iv")
        val POLLING_SECONDS = intPreferencesKey("polling_seconds")
        val AUTO_CUT_ENABLED = booleanPreferencesKey("auto_cut_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val HARDENING_IDS = stringSetPreferencesKey("hardening_ids")
        val ROUTER_NAME = stringPreferencesKey("router_name")
        val WIFI_SSID = stringPreferencesKey("wifi_ssid")
        val WIFI_PASSWORD_CT = stringPreferencesKey("wifi_password_ct")
        val WIFI_PASSWORD_IV = stringPreferencesKey("wifi_password_iv")
        // New key on purpose: ignores any number typed in the old editable 1.0.3 field.
        val CENTRAL_SUPPORT_PHONE = stringPreferencesKey("central_support_phone")
    }

    val configFlow: Flow<RouterConfig> = context.routerDataStore.data.map { prefs ->
        RouterConfig(
            gatewayIp = prefs[Keys.GATEWAY_IP].orEmpty(),
            port = prefs[Keys.PORT] ?: 80,
            useHttps = prefs[Keys.USE_HTTPS] ?: false,
            routerType = runCatching {
                RouterType.valueOf(prefs[Keys.ROUTER_TYPE] ?: RouterType.WEB_ONLY.name)
            }.getOrDefault(RouterType.WEB_ONLY),
            username = prefs[Keys.USERNAME] ?: "admin",
            hasPassword = !prefs[Keys.PASSWORD_CT].isNullOrEmpty(),
            pollingSeconds = prefs[Keys.POLLING_SECONDS] ?: 30,
            autoCutEnabled = prefs[Keys.AUTO_CUT_ENABLED] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            completedHardeningIds = prefs[Keys.HARDENING_IDS] ?: emptySet(),
            routerName = prefs[Keys.ROUTER_NAME].orEmpty(),
            wifiSsid = prefs[Keys.WIFI_SSID].orEmpty(),
            hasWifiPassword = !prefs[Keys.WIFI_PASSWORD_CT].isNullOrEmpty(),
            centralSupportPhone = prefs[Keys.CENTRAL_SUPPORT_PHONE].orEmpty(),
        )
    }

    suspend fun saveConnection(
        gatewayIp: String,
        port: Int,
        useHttps: Boolean,
        routerType: RouterType,
        username: String,
        passwordOrNullIfUnchanged: String?,
    ) {
        val encrypted = passwordOrNullIfUnchanged?.let { encrypt(it) }
        context.routerDataStore.edit { prefs ->
            prefs[Keys.GATEWAY_IP] = gatewayIp.trim()
            prefs[Keys.PORT] = port.coerceIn(1, 65535)
            prefs[Keys.USE_HTTPS] = useHttps
            prefs[Keys.ROUTER_TYPE] = routerType.name
            prefs[Keys.USERNAME] = username.trim()
            if (encrypted != null) {
                prefs[Keys.PASSWORD_CT] = encrypted.first
                prefs[Keys.PASSWORD_IV] = encrypted.second
            }
        }
    }

    suspend fun clearPassword() {
        context.routerDataStore.edit { prefs ->
            prefs.remove(Keys.PASSWORD_CT)
            prefs.remove(Keys.PASSWORD_IV)
        }
    }

    suspend fun readPassword(): String {
        val prefs = context.routerDataStore.data.first()
        val ct = prefs[Keys.PASSWORD_CT] ?: return ""
        val iv = prefs[Keys.PASSWORD_IV] ?: return ""
        return decrypt(ct, iv)
    }

    suspend fun setPollingSeconds(seconds: Int) {
        context.routerDataStore.edit { it[Keys.POLLING_SECONDS] = seconds }
    }

    suspend fun setAutoCutEnabled(enabled: Boolean) {
        context.routerDataStore.edit { it[Keys.AUTO_CUT_ENABLED] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.routerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    /** Caches the centrally fetched support number; null clears the cache. */
    suspend fun cacheCentralSupportPhone(digits: String?) {
        context.routerDataStore.edit { prefs ->
            if (digits.isNullOrBlank()) prefs.remove(Keys.CENTRAL_SUPPORT_PHONE)
            else prefs[Keys.CENTRAL_SUPPORT_PHONE] = digits
        }
    }

    suspend fun toggleHardeningItem(id: String) {
        context.routerDataStore.edit { prefs ->
            val current = prefs[Keys.HARDENING_IDS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(id)) current.remove(id)
            prefs[Keys.HARDENING_IDS] = current
        }
    }

    suspend fun saveNetworkIdentity(
        routerName: String,
        routerUsername: String,
        routerPasswordOrNull: String?,
        wifiSsid: String,
        wifiPasswordOrNull: String?,
    ) {
        val encRouterPw = routerPasswordOrNull?.let { encrypt(it) }
        val encWifiPw = wifiPasswordOrNull?.let { encrypt(it) }
        context.routerDataStore.edit { prefs ->
            prefs[Keys.ROUTER_NAME] = routerName.trim()
            if (routerUsername.isNotBlank()) prefs[Keys.USERNAME] = routerUsername.trim()
            prefs[Keys.WIFI_SSID] = wifiSsid.trim()
            if (encRouterPw != null) {
                prefs[Keys.PASSWORD_CT] = encRouterPw.first
                prefs[Keys.PASSWORD_IV] = encRouterPw.second
            }
            if (encWifiPw != null) {
                prefs[Keys.WIFI_PASSWORD_CT] = encWifiPw.first
                prefs[Keys.WIFI_PASSWORD_IV] = encWifiPw.second
            }
        }
    }

    suspend fun readWifiPassword(): String {
        val prefs = context.routerDataStore.data.first()
        val ct = prefs[Keys.WIFI_PASSWORD_CT] ?: return ""
        val iv = prefs[Keys.WIFI_PASSWORD_IV] ?: return ""
        return decrypt(ct, iv)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGen.generateKey()
    }

    private fun encrypt(plain: String): Pair<String, String> {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(ct, Base64.NO_WRAP) to Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun decrypt(ctBase64: String, ivBase64: String): String = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(128, Base64.decode(ivBase64, Base64.NO_WRAP))
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        String(cipher.doFinal(Base64.decode(ctBase64, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrDefault("")

    companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "routerpro_cred_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
