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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64 as JvmBase64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Explicit lifecycle states for two-phase Private Vault operations.
 */
object VaultOperationState {
    const val ENCRYPTING = "ENCRYPTING"
    const val VERIFYING = "VERIFYING"
    const val AWAITING_SOURCE_DELETE = "AWAITING_SOURCE_DELETE"
    const val COMPLETED = "COMPLETED"
    const val FAILED = "FAILED"
    const val RESTORE_PENDING = "RESTORE_PENDING"
}

data class PinVerificationResult(
    val isValid: Boolean,
    val isLegacyFormat: Boolean = false,
    val migratedHash: String? = null,
    val isLockedOut: Boolean = false,
    val remainingLockoutMs: Long = 0L
)

data class ThrottleUpdate(
    val failedAttempts: Int,
    val lockoutUntilMs: Long,
    val lockoutDurationMs: Long
)

/**
 * Pure JVM PIN hashing utility using salted PBKDF2-HMAC-SHA256.
 * Encoded format: pbkdf2-sha256$1$310000$<BASE64_SALT>$<BASE64_HASH>
 * Supports verifying and transparently migrating legacy unsalted SHA-256 verifiers.
 */
object VaultPinHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val FORMAT_PREFIX = "pbkdf2-sha256"
    private const val FORMAT_VERSION = "1"
    const val DEFAULT_ITERATIONS = 310_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val LEGACY_SALT_PREFIX = "psk_vault:"

    private val secureRandom = SecureRandom()

    fun validatePin(pin: String): String? {
        if (pin.isBlank()) return "PIN cannot be blank."
        if (pin.length < 4) return "PIN must be at least 4 characters."
        if (pin.length > 64) return "PIN must be 64 characters or fewer."
        return null
    }

    fun hashPin(
        pin: String,
        salt: ByteArray = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) },
        iterations: Int = DEFAULT_ITERATIONS
    ): String {
        val validationError = validatePin(pin)
        require(validationError == null) { validationError ?: "Invalid PIN." }
        require(iterations >= 100_000) { "PBKDF2 iteration count must be at least 100,000." }
        require(salt.size >= SALT_BYTES) { "Salt must be at least $SALT_BYTES bytes." }

        val derived = deriveKey(pin, salt, iterations)
        val encoder = JvmBase64.getEncoder().withoutPadding()
        return "$FORMAT_PREFIX\$$FORMAT_VERSION\$$iterations\$${encoder.encodeToString(salt)}\$${encoder.encodeToString(derived)}"
    }

    fun isLegacyHash(storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        return !storedHash.startsWith("$FORMAT_PREFIX$")
    }

    fun legacySha256HashForTest(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$LEGACY_SALT_PREFIX$pin".toByteArray(Charsets.UTF_8))
        return JvmBase64.getEncoder().encodeToString(digest)
    }

    fun verifyPin(pin: String, storedHash: String): PinVerificationResult {
        if (pin.isEmpty() || storedHash.isBlank()) {
            return PinVerificationResult(isValid = false)
        }

        if (storedHash.startsWith("$FORMAT_PREFIX$")) {
            val parts = storedHash.split('$')
            if (parts.size != 5 || parts[1] != FORMAT_VERSION) {
                return PinVerificationResult(isValid = false)
            }
            val iterations = parts[2].toIntOrNull() ?: return PinVerificationResult(isValid = false)
            if (iterations < 10_000 || iterations > 2_000_000) {
                return PinVerificationResult(isValid = false)
            }
            val salt = runCatching { decodeFlexibleBase64(parts[3]) }.getOrNull()
                ?: return PinVerificationResult(isValid = false)
            val expected = runCatching { decodeFlexibleBase64(parts[4]) }.getOrNull()
                ?: return PinVerificationResult(isValid = false)
            if (salt.isEmpty() || expected.isEmpty()) {
                return PinVerificationResult(isValid = false)
            }
            val actual = deriveKey(pin, salt, iterations)
            val matches = MessageDigest.isEqual(actual, expected)
            return PinVerificationResult(isValid = matches, isLegacyFormat = false, migratedHash = null)
        }

        // Legacy unsalted SHA-256 compatibility check (auto-migrate ONLY when valid).
        val legacyExpected = runCatching { decodeFlexibleBase64(storedHash.trim()) }.getOrNull()
            ?: return PinVerificationResult(isValid = false, isLegacyFormat = true)
        val legacyActual = MessageDigest.getInstance("SHA-256")
            .digest("$LEGACY_SALT_PREFIX$pin".toByteArray(Charsets.UTF_8))
        val matches = MessageDigest.isEqual(legacyActual, legacyExpected)
        val migrated = if (matches && validatePin(pin) == null) hashPin(pin) else null
        return PinVerificationResult(
            isValid = matches,
            isLegacyFormat = true,
            migratedHash = migrated
        )
    }

    private fun deriveKey(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun decodeFlexibleBase64(value: String): ByteArray {
        val padded = when (value.length % 4) {
            2 -> "$value=="
            3 -> "$value="
            else -> value
        }
        return JvmBase64.getDecoder().decode(padded)
    }
}

/**
 * Pure failed-attempt throttling policy with temporary exponential cooldown
 * (never permanently locks a user out of their own vault).
 */
object PinThrottlePolicy {
    const val FREE_ATTEMPTS = 5
    private const val BASE_LOCKOUT_MS = 30_000L
    private const val MAX_LOCKOUT_MS = 300_000L // 5 minutes max cooldown

    fun remainingLockoutMs(lockoutUntilMs: Long, nowMs: Long): Long {
        val remaining = lockoutUntilMs - nowMs
        return if (remaining > 0L) remaining else 0L
    }

    fun recordFailure(previousAttempts: Int, nowMs: Long): ThrottleUpdate {
        val next = previousAttempts + 1
        if (next < FREE_ATTEMPTS) {
            return ThrottleUpdate(failedAttempts = next, lockoutUntilMs = 0L, lockoutDurationMs = 0L)
        }
        val exponent = (next - FREE_ATTEMPTS).coerceAtMost(4)
        val duration = (BASE_LOCKOUT_MS * (1L shl exponent)).coerceAtMost(MAX_LOCKOUT_MS)
        return ThrottleUpdate(
            failedAttempts = next,
            lockoutUntilMs = nowMs + duration,
            lockoutDurationMs = duration
        )
    }
}

/**
 * Pure utility for safe vault filenames and SHA-256 verification.
 */
object VaultFileIntegrity {
    fun sanitizeDisplayName(rawName: String): String {
        val stripped = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.', '_', ' ')
        return stripped.ifBlank { "vault_media.mp4" }.take(96)
    }

    fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun sha256Matches(expectedHex: String, actualHex: String): Boolean {
        if (expectedHex.isBlank() || actualHex.isBlank()) return false
        return MessageDigest.isEqual(
            expectedHex.lowercase(java.util.Locale.ROOT).toByteArray(Charsets.US_ASCII),
            actualHex.lowercase(java.util.Locale.ROOT).toByteArray(Charsets.US_ASCII)
        )
    }
}

/**
 * Provides genuine AES-256-GCM authenticated encryption backed by Android Keystore
 * for the optional PSK Private Folder.
 *
 * Security & durability properties:
 * - Two-phase encrypt: writes unique .tmp file, decrypt-verifies GCM tag, byte count,
 *   and SHA-256 digest against source BEFORE promoting to .pskv.
 * - Source media is NEVER deleted automatically during encryption; the entry transitions
 *   to AWAITING_SOURCE_DELETE until user-confirmed deletion succeeds.
 * - Genuine restore: decrypts and integrity-checks to a temp file, writes to the safe
 *   destination URI, and deletes the encrypted vault file ONLY AFTER write succeeds.
 * - Device-bound limitation: Android Keystore keys do not leave device hardware and
 *   cannot be restored on another phone after factory reset or backup transfer.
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

    fun hashPin(pin: String): String = VaultPinHasher.hashPin(pin)

    fun verifyPin(pin: String, storedHash: String): Boolean =
        VaultPinHasher.verifyPin(pin, storedHash).isValid

    fun verifyPinWithMigration(pin: String, storedHash: String): PinVerificationResult =
        VaultPinHasher.verifyPin(pin, storedHash)

    suspend fun encryptToVault(video: VideoEntity): Result<PrivateMediaEntity> = withContext(Dispatchers.IO) {
        val vaultId = UUID.randomUUID().toString()
        val tempFile = File(vaultDir, "$vaultId.tmp")
        val finalFile = File(vaultDir, "$vaultId.pskv")

        try {
            val secretKey = getOrCreateKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val ivBytes = cipher.iv
            val ivBase64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP)

            val input = context.contentResolver.openInputStream(Uri.parse(video.contentUri))
                ?: return@withContext Result.failure(IllegalStateException("Unable to read source video stream"))

            val shaDigest = MessageDigest.getInstance("SHA-256")
            var sourceBytes = 0L

            // Phase 1: Encrypt to unique temporary file while hashing source stream.
            input.use { rawSrc ->
                DigestInputStream(rawSrc, shaDigest).use { src ->
                    CipherOutputStream(tempFile.outputStream(), cipher).use { dst ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = src.read(buffer)
                            if (read == -1) break
                            dst.write(buffer, 0, read)
                            sourceBytes += read
                        }
                    }
                }
            }
            val expectedSha256 = VaultFileIntegrity.bytesToHex(shaDigest.digest())

            // Phase 2: Verify GCM authentication tag, byte count, and SHA-256 without writing plaintext.
            val verifyCipher = Cipher.getInstance("AES/GCM/NoPadding")
            verifyCipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, ivBytes))
            val verifyDigest = MessageDigest.getInstance("SHA-256")
            var verifiedBytes = 0L

            CipherInputStream(tempFile.inputStream(), verifyCipher).use { plainStream ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = plainStream.read(buffer)
                    if (read == -1) break
                    verifyDigest.update(buffer, 0, read)
                    verifiedBytes += read
                }
            }
            val verifiedSha256 = VaultFileIntegrity.bytesToHex(verifyDigest.digest())
            if (verifiedBytes != sourceBytes || !VaultFileIntegrity.sha256Matches(expectedSha256, verifiedSha256)) {
                throw IOException("Encrypted vault verification failed (checksum or size mismatch).")
            }

            // Phase 3: Atomically promote verified ciphertext into place.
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
                fileSizeBytes = sourceBytes,
                mimeType = video.mimeType,
                addedAt = System.currentTimeMillis(),
                operationState = VaultOperationState.AWAITING_SOURCE_DELETE,
                contentSha256 = expectedSha256,
                sourceDeleted = false
            )
            mediaConfigDao.upsertPrivateMedia(entity)
            videoDao.updatePrivateStatus(video.mediaId, isPrivate = true)
            Result.success(entity)
        } catch (ce: CancellationException) {
            tempFile.delete()
            finalFile.delete()
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            finalFile.delete()
            Result.failure(e)
        }
    }

    suspend fun completeSourceDeletion(vaultId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = mediaConfigDao.getPrivateMedia(vaultId)
                ?: return@withContext Result.failure(IllegalStateException("Vault entry not found."))
            mediaConfigDao.upsertPrivateMedia(
                existing.copy(
                    operationState = VaultOperationState.COMPLETED,
                    sourceDeleted = true
                )
            )
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markSourceKept(vaultId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val existing = mediaConfigDao.getPrivateMedia(vaultId)
                ?: return@withContext Result.failure(IllegalStateException("Vault entry not found."))
            mediaConfigDao.upsertPrivateMedia(
                existing.copy(
                    operationState = VaultOperationState.AWAITING_SOURCE_DELETE,
                    sourceDeleted = false
                )
            )
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun decryptToTempPlaybackFile(item: PrivateMediaEntity): Result<File> = withContext(Dispatchers.IO) {
        val tempPlayDir = File(context.cacheDir, "vault_play").apply { mkdirs() }
        val safeName = VaultFileIntegrity.sanitizeDisplayName(item.originalDisplayName)
        val outFile = File(tempPlayDir, "${item.vaultId}_$safeName")
        try {
            val encryptedFile = File(item.encryptedFilePath)
            if (!encryptedFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Encrypted vault file missing."))
            }
            val secretKey = getOrCreateKey()
            val iv = Base64.decode(item.ivBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))

            val shaDigest = MessageDigest.getInstance("SHA-256")
            var writtenBytes = 0L
            CipherInputStream(encryptedFile.inputStream(), cipher).use { src ->
                outFile.outputStream().use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read == -1) break
                        shaDigest.update(buffer, 0, read)
                        dst.write(buffer, 0, read)
                        writtenBytes += read
                    }
                }
            }
            if (item.contentSha256.isNotBlank()) {
                val actualSha = VaultFileIntegrity.bytesToHex(shaDigest.digest())
                if (!VaultFileIntegrity.sha256Matches(item.contentSha256, actualSha)) {
                    outFile.delete()
                    return@withContext Result.failure(SecurityException("Vault integrity check failed (hash mismatch)."))
                }
            }
            if (item.fileSizeBytes > 0L && writtenBytes != item.fileSizeBytes) {
                outFile.delete()
                return@withContext Result.failure(IOException("Vault decryption produced an incomplete file."))
            }
            Result.success(outFile)
        } catch (ce: CancellationException) {
            outFile.delete()
            throw ce
        } catch (e: Exception) {
            outFile.delete()
            Result.failure(e)
        }
    }

    /**
     * Genuine decrypt-and-restore workflow.
     * Writes verified plaintext to [destinationUri] (or attempts the original URI if writable).
     * Never deletes the encrypted vault file or DB record unless the restored destination write succeeds.
     */
    suspend fun restoreFromVault(
        item: PrivateMediaEntity,
        destinationUri: Uri? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val targetUri = destinationUri
            ?: if (!item.sourceDeleted && item.originalUri.isNotBlank()) Uri.parse(item.originalUri) else null
            ?: return@withContext Result.failure(
                IllegalStateException("Choose a destination folder to restore this encrypted video.")
            )

        val tempFile = File(context.cacheDir, "vault_restore_${UUID.randomUUID()}.tmp")
        try {
            mediaConfigDao.upsertPrivateMedia(item.copy(operationState = VaultOperationState.RESTORE_PENDING))

            val encryptedFile = File(item.encryptedFilePath)
            if (!encryptedFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Encrypted vault file is missing; cannot restore."))
            }

            // If original source file was kept and user didn't pick a new location, verify vault integrity first
            // before simply unmasking the untouched original.
            val restoringToUntouchedOriginal = destinationUri == null && !item.sourceDeleted &&
                targetUri.toString() == item.originalUri

            val secretKey = getOrCreateKey()
            val iv = Base64.decode(item.ivBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))

            val shaDigest = MessageDigest.getInstance("SHA-256")
            var decryptedBytes = 0L
            CipherInputStream(encryptedFile.inputStream(), cipher).use { src ->
                tempFile.outputStream().use { dst ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = src.read(buffer)
                        if (read == -1) break
                        shaDigest.update(buffer, 0, read)
                        dst.write(buffer, 0, read)
                        decryptedBytes += read
                    }
                }
            }

            val actualSha = VaultFileIntegrity.bytesToHex(shaDigest.digest())
            if (item.contentSha256.isNotBlank() && !VaultFileIntegrity.sha256Matches(item.contentSha256, actualSha)) {
                throw SecurityException("Vault file failed SHA-256 integrity verification during restore.")
            }
            if (item.fileSizeBytes > 0L && decryptedBytes != item.fileSizeBytes) {
                throw IOException("Decrypted size mismatch during restore ($decryptedBytes != ${item.fileSizeBytes}).")
            }

            if (!restoringToUntouchedOriginal) {
                val outStream: OutputStream = context.contentResolver.openOutputStream(targetUri, "w")
                    ?: throw IOException("Unable to open destination URI for restore.")
                outStream.use { dst ->
                    tempFile.inputStream().use { src ->
                        src.copyTo(dst, bufferSize = 64 * 1024)
                    }
                    dst.flush()
                }
            }

            // ONLY delete encrypted copy & DB row after verified restore succeeded.
            videoDao.updatePrivateStatus(item.originalMediaId, isPrivate = false)
            mediaConfigDao.deletePrivateMedia(item.vaultId)
            encryptedFile.delete()
            Result.success(targetUri)
        } catch (ce: CancellationException) {
            mediaConfigDao.upsertPrivateMedia(item)
            throw ce
        } catch (e: Exception) {
            mediaConfigDao.upsertPrivateMedia(item.copy(operationState = VaultOperationState.FAILED))
            Result.failure(e)
        } finally {
            tempFile.delete()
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
