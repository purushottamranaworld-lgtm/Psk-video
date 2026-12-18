package com.psk.videoplayer.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class NetworkShareConfig(
    val id: String,
    val name: String,
    val protocol: String, // WEBDAV, SMB, FTP
    val baseUrl: String,
    val username: String,
    val encryptedPassword: String,
    val ivBase64: String
)

/**
 * Encrypts network share credentials with Android Keystore AES-256-GCM
 * so passwords are never persisted in plain text.
 */
@Singleton
class CredentialVault @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val sharesFile: File by lazy { File(context.filesDir, "psk_network_shares.json") }

    fun saveShare(
        id: String,
        name: String,
        protocol: String,
        baseUrl: String,
        username: String,
        rawPassword: String
    ): NetworkShareConfig {
        val (cipherText, iv) = encryptSecret(rawPassword)
        val entry = NetworkShareConfig(
            id = id,
            name = name.trim(),
            protocol = protocol,
            baseUrl = baseUrl.trim(),
            username = username.trim(),
            encryptedPassword = cipherText,
            ivBase64 = iv
        )
        val current = loadShares().filterNot { it.id == id } + entry
        sharesFile.writeText(json.encodeToString(current))
        return entry
    }

    fun loadShares(): List<NetworkShareConfig> {
        if (!sharesFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<NetworkShareConfig>>(sharesFile.readText())
        }.getOrDefault(emptyList())
    }

    fun deleteShare(id: String) {
        val remaining = loadShares().filterNot { it.id == id }
        sharesFile.writeText(json.encodeToString(remaining))
    }

    fun decryptPassword(share: NetworkShareConfig): String {
        if (share.encryptedPassword.isBlank() || share.ivBase64.isBlank()) return ""
        return runCatching {
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = Base64.decode(share.ivBase64, Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(Base64.decode(share.encryptedPassword, Base64.NO_WRAP))
            String(plain, Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun encryptSecret(secret: String): Pair<String, String> {
        if (secret.isEmpty()) return "" to ""
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP) to
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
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

    companion object {
        private const val KEY_ALIAS = "psk_credential_vault_aes256"
    }
}
