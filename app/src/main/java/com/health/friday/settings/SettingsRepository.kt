package com.health.friday.settings

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.health.friday.shared.FridayDefaults
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SettingsRepository(
    context: Context
) {

    private val prefs =
        context.applicationContext.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

    fun getApiKey(): String {
        val encCiphertext = prefs.getString(KEY_API_CIPHERTEXT, null)
        val encIv = prefs.getString(KEY_API_IV, null)
        if (!encCiphertext.isNullOrBlank() && !encIv.isNullOrBlank()) {
            val decrypted = runCatching { decryptApiKey(encIv, encCiphertext) }.getOrNull()
            if (decrypted != null) {
                return decrypted.trim()
            }
        }

        val legacyPlain = prefs.getString(KEY_API_LEGACY, "")?.trim().orEmpty()
        if (legacyPlain.isNotEmpty()) {
            // Migrate plaintext API key into Android Keystore-backed storage when available.
            if (tryPersistEncryptedApiKey(legacyPlain)) {
                prefs.edit().remove(KEY_API_LEGACY).apply()
            }
        }
        return legacyPlain
    }

    fun saveApiKey(key: String) {
        val clean = key.trim()
        if (clean.isEmpty()) {
            prefs.edit()
                .remove(KEY_API_LEGACY)
                .remove(KEY_API_CIPHERTEXT)
                .remove(KEY_API_IV)
                .apply()
            return
        }

        if (tryPersistEncryptedApiKey(clean)) {
            prefs.edit().remove(KEY_API_LEGACY).apply()
        } else {
            // JVM unit-test environment fallback where AndroidKeyStore is unavailable.
            prefs.edit().putString(KEY_API_LEGACY, clean).apply()
        }
    }

    fun getModel(): String {
        val model = prefs.getString(KEY_MODEL, "")?.trim().orEmpty()
        return if (model.isEmpty()) DEFAULT_MODEL else model
    }

    fun saveModel(model: String) {
        prefs.edit().putString(KEY_MODEL, model.trim()).apply()
    }

    fun isLocalLlmEnabled(): Boolean {
        return prefs.getBoolean(KEY_LOCAL_LLM, true)
    }

    fun saveLocalLlmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_LLM, enabled).apply()
    }

    fun getCustomLocalModelPath(): String? {
        return prefs.getString(KEY_CUSTOM_LOCAL_MODEL_PATH, null)?.takeIf { it.isNotBlank() }
    }

    fun saveCustomLocalModelPath(path: String?) {
        if (path.isNullOrBlank()) {
            prefs.edit().remove(KEY_CUSTOM_LOCAL_MODEL_PATH).apply()
        } else {
            prefs.edit().putString(KEY_CUSTOM_LOCAL_MODEL_PATH, path.trim()).apply()
        }
    }

    fun hasPromptedForLocalModel(): Boolean {
        return prefs.getBoolean(KEY_PROMPTED_LOCAL_MODEL, false)
    }

    fun savePromptedForLocalModel(prompted: Boolean) {
        prefs.edit().putBoolean(KEY_PROMPTED_LOCAL_MODEL, prompted).apply()
    }

    fun isSleepGuardEnabled(): Boolean {
        return prefs.getBoolean(KEY_SLEEP_GUARD_ENABLED, true)
    }

    fun saveSleepGuardEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SLEEP_GUARD_ENABLED, enabled).apply()
    }

    fun getSleepGuardHour(): Int {
        return prefs.getInt(KEY_SLEEP_GUARD_HOUR, DEFAULT_SLEEP_GUARD_HOUR).coerceIn(0, 23)
    }

    fun getSleepGuardMinute(): Int {
        return prefs.getInt(KEY_SLEEP_GUARD_MINUTE, DEFAULT_SLEEP_GUARD_MINUTE).coerceIn(0, 59)
    }

    fun isDarkModeEnabled(): Boolean {
        return prefs.getBoolean(KEY_DARK_MODE, false)
    }

    fun saveDarkModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
    }

    fun saveSleepGuardTime(hour: Int, minute: Int) {
        prefs.edit()
            .putInt(KEY_SLEEP_GUARD_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_SLEEP_GUARD_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }

    fun getNavStyle(): String {
        return prefs.getString(KEY_NAV_STYLE, "dock") ?: "dock"
    }

    fun saveNavStyle(style: String) {
        prefs.edit().putString(KEY_NAV_STYLE, style).apply()
    }

    private fun tryPersistEncryptedApiKey(plainKey: String): Boolean {
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKeystoreKey())
            cipher.updateAAD(API_KEY_AAD)
            val encrypted = cipher.doFinal(plainKey.toByteArray(Charsets.UTF_8))
            val ivBase64 = Base64.getEncoder().encodeToString(cipher.iv)
            val cipherBase64 = Base64.getEncoder().encodeToString(encrypted)
            prefs.edit()
                .putString(KEY_API_IV, ivBase64)
                .putString(KEY_API_CIPHERTEXT, cipherBase64)
                .commit()
        }.getOrDefault(false)
    }

    private fun decryptApiKey(ivBase64: String, cipherBase64: String): String {
        val iv = Base64.getDecoder().decode(ivBase64)
        val ciphertext = Base64.getDecoder().decode(cipherBase64)
        require(iv.size == GCM_IV_BYTES) { "Invalid Settings IV length" }
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKeystoreKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(API_KEY_AAD)
        val plain = cipher.doFinal(ciphertext)
        return String(plain, Charsets.UTF_8)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setKeySize(256)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setUserAuthenticationRequired(false)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        const val DEFAULT_MODEL = FridayDefaults.GEMINI_MODEL
        const val DEFAULT_SLEEP_GUARD_HOUR = 7
        const val DEFAULT_SLEEP_GUARD_MINUTE = 30
        private const val PREFS_NAME = "friday_settings"
        private const val KEY_API_LEGACY = "gemini_api_key"
        private const val KEY_API_IV = "gemini_api_key_iv"
        private const val KEY_API_CIPHERTEXT = "gemini_api_key_enc"
        private const val KEY_MODEL = "gemini_model"
        private const val KEY_LOCAL_LLM = "local_llm_enabled"
        private const val KEY_CUSTOM_LOCAL_MODEL_PATH = "custom_local_model_path"
        private const val KEY_PROMPTED_LOCAL_MODEL = "prompted_local_model"
        private const val KEY_DARK_MODE = "dark_mode_enabled"
        private const val KEY_NAV_STYLE = "nav_style"
        private const val KEY_SLEEP_GUARD_ENABLED = "sleep_guard_enabled"
        private const val KEY_SLEEP_GUARD_HOUR = "sleep_guard_hour"
        private const val KEY_SLEEP_GUARD_MINUTE = "sleep_guard_minute"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "friday_settings_api_key_v1"
        private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private val API_KEY_AAD = "FRIDAY_SETTINGS_API_KEY_V1".toByteArray(Charsets.UTF_8)
    }
}
