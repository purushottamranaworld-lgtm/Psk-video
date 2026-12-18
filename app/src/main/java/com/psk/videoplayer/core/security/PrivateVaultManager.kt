package com.psk.videoplayer.core.security

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.psk.videoplayer.core.database.dao.MediaConfigDao
import com.psk.videoplayer.core.database.dao.VideoDao
import com.psk.videoplayer.core.database.entity.PrivateMediaEntity
import com.psk.videoplayer.core.database.entity.VideoEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Provides genuine AES-256-GCM authenticated encryption backed by Android Keystore
 * for the optional PSK Private Folder. Original files are never altered until
 * encryption into the private vault completes successfully.
 */
@Singleton
class PrivateVaultManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val videoDao: VideoDao,
    private val mediaConfigDao: MediaConfigDao
) {
    private val vaultDir: File by lazy {
        File(context.filesDir, "private_vault").apply { mkdirs() }
    }

    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("psk_vault:$pin".toByteArray())
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }

    fun verifyPin(pin: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        return MessageDigest.isEqual(hashPin(pin).toByteArray(), storedHash.toByteArray())
    }

    suspend fun encryptToVault(video: VideoEntity): Result<PrivateMediaEntity> = withContext(Dispatchers.IO) {
        val vaultId = UUID.randomUUID().toString()
        val tempFile = File(vaultDir, "$vaultId.tmp")
        val finalFile = File(vaultDir, "$vaultId.pskv")

        try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val ivBase64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)

            val input = context.contentResolver.openInputStream(Uri.parse(video.contentUri))
                ?: return@withContext Result.failure(IllegalStateException("Unable to read source video stream"))

            input.use { src ->
                CipherOutputStream(tempFile.outputStream(), cipher).use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }

            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val entity = PrivateMediaEntity(
                vaultId = vaultId,
                originalMediaId = video.mediaId,
                originalDisplayName = video.displayName,
                originalRelativePath = video.relativePath,
                originalUri = video.contentUri,
                encryptedFilePath = finalFile.absolutePath,
                ivBase64 = ivBase64,
                durationMs = video.durationMs,
                fileSizeBytes = video.fileSizeBytes,
                mimeType = video.mimeType,
                addedAt = System.currentTimeMillis()
            )
            mediaConfigDao.upsertPrivateMedia(entity)
            videoDao.updatePrivateStatus(video.mediaId, isPrivate = true)
            Result.success(entity)
        } catch (t: Throwable) {
            tempFile.delete()
            finalFile.delete()
            Result.failure(t)
        }
    }

    suspend fun decryptToTempPlaybackFile(item: PrivateMediaEntity): Result<File> = withContext(Dispatchers.IO) {
        try {
            val encryptedFile = File(item.encryptedFilePath)
            if (!encryptedFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Encrypted vault file missing"))
            }
            val secretKey = getOrCreateKey()
            val iv = Base64.decode(item.ivBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))

            val tempPlayDir = File(context.cacheDir, "vault_play").apply { mkdirs() }
            val outFile = File(tempPlayDir, "${item.vaultId}_${item.originalDisplayName}")
            CipherInputStream(encryptedFile.inputStream(), cipher).use { src ->
                outFile.outputStream().use { dst ->
                    src.copyTo(dst, bufferSize = 64 * 1024)
                }
            }
            Result.success(outFile)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun restoreFromVault(item: PrivateMediaEntity): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            videoDao.updatePrivateStatus(item.originalMediaId, isPrivate = false)
            mediaConfigDao.deletePrivateMedia(item.vaultId)
            File(item.encryptedFilePath).delete()
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun clearDecryptedPlaybackCache() {
        File(context.cacheDir, "vault_play").deleteRecursively()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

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
        private const val KEY_ALIAS = "psk_private_vault_aes256"
    }
}
