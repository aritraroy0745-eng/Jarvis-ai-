package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.model.AiProvider
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts and decrypts user-supplied AI provider credentials using Android Keystore AES-256-GCM.
 * Never logs raw secret values.
 */
class SecurityManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existingKey = (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existingKey != null) return existingKey

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun saveEncryptedSecret(key: String, plainValue: String): Boolean {
        return try {
            if (plainValue.isBlank()) {
                prefs.edit().remove(key).apply()
                return true
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainValue.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encrypted.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encrypted, 0, combined, 1 + iv.size, encrypted.size)
            val encoded = Base64.encodeToString(combined, Base64.NO_WRAP)
            prefs.edit().putString(key, encoded).apply()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to encrypt secret for key=$key", e)
            false
        }
    }

    fun readEncryptedSecret(key: String): String {
        return try {
            val encoded = prefs.getString(key, null) ?: return ""
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size < 2) return ""
            val ivLen = combined[0].toInt() and 0xFF
            if (combined.size <= 1 + ivLen) return ""
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val cipherText = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decrypt secret for key=$key", e)
            ""
        }
    }

    fun saveProviderKey(provider: AiProvider, secret: String): Boolean {
        val trimmed = secret.trim()
        val ok = saveEncryptedSecret(keyForProvider(provider), trimmed)
        // Maintain seamless backwards compatibility with legacy Gemini/OpenRouter keys
        if (provider == AiProvider.GEMINI) {
            saveEncryptedSecret(KEY_USER_API_CONFIG, trimmed)
        } else if (provider == AiProvider.OPENROUTER) {
            saveEncryptedSecret(KEY_OPENROUTER_KEY, trimmed)
        }
        return ok
    }

    fun readProviderKey(provider: AiProvider): String {
        val direct = readEncryptedSecret(keyForProvider(provider))
        if (direct.isNotBlank()) return direct
        return when (provider) {
            AiProvider.GEMINI -> readEncryptedSecret(KEY_USER_API_CONFIG)
            AiProvider.OPENROUTER -> readEncryptedSecret(KEY_OPENROUTER_KEY)
            else -> ""
        }
    }

    fun hasProviderKey(provider: AiProvider): Boolean {
        if (hasSecret(keyForProvider(provider))) return true
        return when (provider) {
            AiProvider.GEMINI -> hasSecret(KEY_USER_API_CONFIG)
            AiProvider.OPENROUTER -> hasSecret(KEY_OPENROUTER_KEY)
            else -> false
        }
    }

    fun configuredProviders(): List<AiProvider> = AiProvider.entries.filter { hasProviderKey(it) }

    fun hasSecret(key: String): Boolean = !prefs.getString(key, null).isNullOrEmpty()

    fun clearAllSecrets() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val TAG = "JarvisSecurityManager"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "jarvis_master_aes_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "jarvis_encrypted_vault"

        const val KEY_USER_API_CONFIG = "user_api_config"
        const val KEY_OPENROUTER_KEY = "openrouter_api_key"

        fun keyForProvider(provider: AiProvider): String = when (provider) {
            AiProvider.GEMINI -> "provider_key_gemini"
            AiProvider.GROQ -> "provider_key_groq"
            AiProvider.CLAUDE -> "provider_key_claude"
            AiProvider.OPENAI -> "provider_key_openai"
            AiProvider.OPENROUTER -> "provider_key_openrouter"
            AiProvider.CUSTOM -> "provider_key_custom"
        }
    }
}
