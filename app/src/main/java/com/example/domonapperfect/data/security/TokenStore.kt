package com.example.domonapperfect.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface TokenStore {
    fun get(key: String): String?
    fun put(key: String, value: String?)
    fun remove(key: String)
}

class KeystoreTokenStore(context: Context) : TokenStore {

    private val securePrefs: SharedPreferences =
        context.getSharedPreferences(SECURE_PREFS_NAME, Context.MODE_PRIVATE)
    private val legacyPrefs: SharedPreferences =
        context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)

    override fun get(key: String): String? {
        val encrypted = securePrefs.getString(key, null)
        if (encrypted != null) {
            val decrypted = decrypt(encrypted)
            if (decrypted != null) {
                return decrypted
            }
            securePrefs.edit().remove(key).apply()
        }

        // Migrate legacy plaintext auth_token if present
        if (key == KEY_AUTH_TOKEN) {
            val legacyToken = legacyPrefs.getString(KEY_AUTH_TOKEN, null)
            if (!legacyToken.isNullOrBlank()) {
                put(KEY_AUTH_TOKEN, legacyToken)
                legacyPrefs.edit().remove(KEY_AUTH_TOKEN).apply()
                return legacyToken
            }
        }
        return null
    }

    override fun put(key: String, value: String?) {
        if (value == null) {
            remove(key)
            return
        }
        val encrypted = encrypt(value)
        if (encrypted != null) {
            securePrefs.edit().putString(key, encrypted).apply()
        }
        if (key == KEY_AUTH_TOKEN && legacyPrefs.contains(KEY_AUTH_TOKEN)) {
            legacyPrefs.edit().remove(KEY_AUTH_TOKEN).apply()
        }
    }

    override fun remove(key: String) {
        securePrefs.edit().remove(key).apply()
        if (key == KEY_AUTH_TOKEN && legacyPrefs.contains(KEY_AUTH_TOKEN)) {
            legacyPrefs.edit().remove(KEY_AUTH_TOKEN).apply()
        }
    }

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

    private fun encrypt(plainText: String): String? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
            "$ivB64:$dataB64"
        } catch (_: Exception) {
            null
        }
    }

    private fun decrypt(payload: String): String? {
        return try {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
            String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "domonap_token_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH = 128
        private const val SECURE_PREFS_NAME = "domonap_secure_prefs"
        private const val LEGACY_PREFS_NAME = "domonap_prefs"
        private const val KEY_AUTH_TOKEN = "auth_token"
    }
}
