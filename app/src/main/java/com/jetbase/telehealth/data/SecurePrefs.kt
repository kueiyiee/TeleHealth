package com.jetbase.telehealth.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.teleHealthDataStore by preferencesDataStore(name = "telehealth_prefs")

data class UserAppPreferences(
    val darkModeOverride: Boolean? = null,
    val notificationsEnabled: Boolean = true,
    val geofencingConsentGranted: Boolean = false,
    val sosCountdownSeconds: Int = Config.DEFAULT_SOS_COUNTDOWN_SECONDS
)

/**
 * Manages client-only preferences via DataStore and protects sensitive local tokens/cache
 * using an AES-GCM key stored in the hardware-backed Android Keystore.
 */
class SecurePrefs(private val context: Context) {

    private val darkModeKey = booleanPreferencesKey("dark_mode_override")
    private val hasDarkOverrideKey = booleanPreferencesKey("has_dark_override")
    private val notificationsKey = booleanPreferencesKey("notifications_enabled")
    private val geofenceConsentKey = booleanPreferencesKey("geofencing_consent")
    private val sosCountdownKey = intPreferencesKey("sos_countdown_seconds")

    private val encryptedPrefs by lazy {
        context.applicationContext.getSharedPreferences("telehealth_keystore_vault", Context.MODE_PRIVATE)
    }

    val preferencesFlow: Flow<UserAppPreferences> = context.teleHealthDataStore.data.map { prefs ->
        val hasOverride = prefs[hasDarkOverrideKey] ?: false
        UserAppPreferences(
            darkModeOverride = if (hasOverride) prefs[darkModeKey] else null,
            notificationsEnabled = prefs[notificationsKey] ?: true,
            geofencingConsentGranted = prefs[geofenceConsentKey] ?: false,
            sosCountdownSeconds = (prefs[sosCountdownKey] ?: Config.DEFAULT_SOS_COUNTDOWN_SECONDS).coerceIn(3, 15)
        )
    }

    suspend fun setDarkModeOverride(enabled: Boolean?) {
        context.teleHealthDataStore.edit { prefs ->
            if (enabled == null) {
                prefs[hasDarkOverrideKey] = false
                prefs.remove(darkModeKey)
            } else {
                prefs[hasDarkOverrideKey] = true
                prefs[darkModeKey] = enabled
            }
        }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.teleHealthDataStore.edit { prefs ->
            prefs[notificationsKey] = enabled
        }
    }

    suspend fun setGeofencingConsent(granted: Boolean) {
        context.teleHealthDataStore.edit { prefs ->
            prefs[geofenceConsentKey] = granted
        }
    }

    suspend fun setSosCountdownSeconds(seconds: Int) {
        context.teleHealthDataStore.edit { prefs ->
            prefs[sosCountdownKey] = seconds.coerceIn(3, 15)
        }
    }

    fun putEncryptedString(key: String, plaintext: String) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + cipherBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(cipherBytes, 0, combined, 1 + iv.size, cipherBytes.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            encryptedPrefs.edit().putString(key, encoded).apply()
        }
    }

    fun getEncryptedString(key: String): String? {
        return runCatching {
            val encoded = encryptedPrefs.getString(key, null) ?: return null
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLength = combined[0].toInt()
            val iv = combined.copyOfRange(1, 1 + ivLength)
            val cipherBytes = combined.copyOfRange(1 + ivLength, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun clearEncryptedVault() {
        encryptedPrefs.edit().clear().apply()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "telehealth_aes_gcm_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
