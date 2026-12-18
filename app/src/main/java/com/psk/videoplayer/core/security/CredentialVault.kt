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
import java.io.IOException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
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
 * Pure persistence helper providing atomic temp-file writes and explicit
 * JSON decoding errors (never silently drops corruption).
 */
object CredentialStoreCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(shares: List<NetworkShareConfig>): String = json.encodeToString(shares)

    fun decode(rawJson: String): Result<List<NetworkShareConfig>> {
        if (rawJson.isBlank()) return Result.failure(IllegalStateException("Credential store file is empty."))
        return try {
            Result.success(json.decodeFromString<List<NetworkShareConfig>>(rawJson))
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Stored network share profiles are corrupted and could not be read.", e))
        }
    }

    fun writeAtomic(targetFile: File, content: String) {
        val parent = targetFile.parentFile ?: throw IOException("Target credential directory is unavailable.")
        if (!parent.exists()) parent.mkdirs()
        val tempFile = File(parent, "${targetFile.name}.${System.nanoTime()}.tmp")
        try {
            tempFile.writeText(content, Charsets.UTF_8)
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }
}

/**
 * Encrypts network share credentials with Android Keystore AES-256-GCM
 * so passwords are never persisted in plain text.
 *
 * Device-bound limitation: Keystore keys are hardware/device-bound and excluded
 * from cloud backup and device-to-device transfer; shares must be re-entered
 * after moving to a new device or clearing app storage.
 */
@Singleton
class CredentialVault @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val sharesFile: File by lazy { File(context.filesDir, SHARES_FILE_NAME) }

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
        val existing = loadSharesResult().getOrElse { emptyList() }
        val current = existing.filterNot { it.id == id } + entry
        CredentialStoreCodec.writeAtomic(sharesFile, CredentialStoreCodec.encode(current))
        return entry
    }

    fun loadSharesResult(): Result<List<NetworkShareConfig>> {
        if (!sharesFile.exists()) return Result.success(emptyList())
        return try {
            CredentialStoreCodec.decode(sharesFile.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun loadShares(): List<NetworkShareConfig> = loadSharesResult().getOrDefault(emptyList())

    fun deleteShare(id: String) {
        val remaining = loadSharesResult().getOrElse { emptyList() }.filterNot { it.id == id }
        CredentialStoreCodec.writeAtomic(sharesFile, CredentialStoreCodec.encode(remaining))
    }

    fun decryptPasswordResult(share: NetworkShareConfig): Result<String> {
        if (share.encryptedPassword.isBlank() && share.ivBase64.isBlank()) {
            return Result.success("")
        }
        if (share.encryptedPassword.isBlank() || share.ivBase64.isBlank()) {
            return Result.failure(IllegalStateException("Saved credentials are incomplete; please edit and re-save this share."))
        }
        return try {
            val key = findExistingKey()
                ?: return Result.failure(IllegalStateException("Encryption key is unavailable on this device; please re-save this share."))
            val iv = try {
                Base64.decode(share.ivBase64, Base64.NO_WRAP)
            } catch (e: IllegalArgumentException) {
                return Result.failure(IllegalStateException("Stored credential IV is corrupted.", e))
            }
            if (iv.size < 12) {
                return Result.failure(IllegalStateException("Stored credential IV length is invalid."))
            }
            val cipherText = try {
                Base64.decode(share.encryptedPassword, Base64.NO_WRAP)
            } catch (e: IllegalArgumentException) {
                return Result.failure(IllegalStateException("Stored credential payload is corrupted.", e))
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(cipherText)
            Result.success(String(plain, Charsets.UTF_8))
        } catch (_: AEADBadTagException) {
            Result.failure(SecurityException("Stored credential failed authentication check (key mismatch or tampered data)."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decryptPassword(share: NetworkShareConfig): String =
        decryptPasswordResult(share).getOrThrow()

    private fun encryptSecret(secret: String): Pair<String, String> {
        if (secret.isEmpty()) return "" to ""
        val key = getOrCreateKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP) to
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }

    private fun findExistingKey(): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(KEY_ALIAS, null) as? SecretKey
    }

    private fun getOrCreateKey(): SecretKey {
        findExistingKey()?.let { return it }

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
        const val SHARES_FILE_NAME = "psk_network_shares.json"
        private const val KEY_ALIAS = "psk_credential_vault_aes256"
    }
}
