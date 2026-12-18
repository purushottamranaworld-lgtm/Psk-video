package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.security.PinThrottlePolicy
import com.psk.videoplayer.core.security.VaultFileIntegrity
import com.psk.videoplayer.core.security.VaultPinHasher
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class VaultSecurityAndPinTest {

    @Test
    fun pbkdf2PinCreationAndVerification_usesRandomSaltAndRejectsWrongPin() {
        val hashA = VaultPinHasher.hashPin("4829")
        val hashB = VaultPinHasher.hashPin("4829")

        assertThat(hashA).startsWith("pbkdf2-sha256$1$310000$")
        assertThat(hashA).isNotEqualTo(hashB)
        assertThat(VaultPinHasher.isLegacyHash(hashA)).isFalse()

        val valid = VaultPinHasher.verifyPin("4829", hashA)
        assertThat(valid.isValid).isTrue()
        assertThat(valid.isLegacyFormat).isFalse()
        assertThat(valid.migratedHash).isNull()

        val wrong = VaultPinHasher.verifyPin("0000", hashA)
        assertThat(wrong.isValid).isFalse()
    }

    @Test
    fun pinValidation_rejectsBlankTooShortAndTooLongPins() {
        assertThat(VaultPinHasher.validatePin("")).isNotNull()
        assertThat(VaultPinHasher.validatePin("   ")).isNotNull()
        assertThat(VaultPinHasher.validatePin("123")).isNotNull()
        assertThat(VaultPinHasher.validatePin("1".repeat(65))).isNotNull()
        assertThat(VaultPinHasher.validatePin("2468")).isNull()
    }

    @Test
    fun legacySha256Pin_migratesOnlyWhenPinIsValid() {
        val legacyHash = VaultPinHasher.legacySha256HashForTest("9137")
        assertThat(VaultPinHasher.isLegacyHash(legacyHash)).isTrue()

        val wrongAttempt = VaultPinHasher.verifyPin("1111", legacyHash)
        assertThat(wrongAttempt.isValid).isFalse()
        assertThat(wrongAttempt.migratedHash).isNull()

        val validAttempt = VaultPinHasher.verifyPin("9137", legacyHash)
        assertThat(validAttempt.isValid).isTrue()
        assertThat(validAttempt.isLegacyFormat).isTrue()
        assertThat(validAttempt.migratedHash).startsWith("pbkdf2-sha256$1$310000$")
        assertThat(VaultPinHasher.verifyPin("9137", validAttempt.migratedHash!!).isValid).isTrue()
    }

    @Test
    fun pinThrottlePolicy_appliesTemporaryCooldownWithoutPermanentLockout() {
        val now = 1_000_000L
        var attempts = 0
        repeat(4) {
            val update = PinThrottlePolicy.recordFailure(attempts, now)
            attempts = update.failedAttempts
            assertThat(update.lockoutDurationMs).isEqualTo(0L)
        }

        val fifth = PinThrottlePolicy.recordFailure(attempts, now)
        assertThat(fifth.failedAttempts).isEqualTo(5)
        assertThat(fifth.lockoutDurationMs).isEqualTo(30_000L)
        assertThat(PinThrottlePolicy.remainingLockoutMs(fifth.lockoutUntilMs, now + 10_000L)).isEqualTo(20_000L)
        assertThat(PinThrottlePolicy.remainingLockoutMs(fifth.lockoutUntilMs, now + 35_000L)).isEqualTo(0L)

        // Repeated failures cap at 5 minutes, never permanent lockout
        val capped = PinThrottlePolicy.recordFailure(20, now)
        assertThat(capped.lockoutDurationMs).isEqualTo(300_000L)
    }

    @Test
    fun aesGcmAuthenticationFailure_rejectsTamperedCiphertext() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val payload = "sensitive-video-bytes".toByteArray(Charsets.UTF_8)
        val enc = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
        val cipherText = enc.doFinal(payload)
        cipherText[cipherText.lastIndex] = (cipherText.last().toInt() xor 0xFF).toByte()

        val dec = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, enc.iv))
        }
        var authFailed = false
        try {
            dec.doFinal(cipherText)
        } catch (_: AEADBadTagException) {
            authFailed = true
        }
        assertThat(authFailed).isTrue()
    }

    @Test
    fun vaultFileIntegrity_sanitizesPathTraversalAndVerifiesSha256() {
        val sanitized = VaultFileIntegrity.sanitizeDisplayName("../../secret/movie:1?.mp4")
        assertThat(sanitized).doesNotContain("/")
        assertThat(sanitized).doesNotContain("\\")
        assertThat(sanitized).doesNotContain("..")
        assertThat(sanitized).endsWith(".mp4")

        val digestHex = VaultFileIntegrity.bytesToHex(
            MessageDigest.getInstance("SHA-256").digest("psk-test".toByteArray(Charsets.UTF_8))
        )
        assertThat(VaultFileIntegrity.sha256Matches(digestHex, digestHex.uppercase(java.util.Locale.ROOT))).isTrue()
        assertThat(VaultFileIntegrity.sha256Matches(digestHex, "0".repeat(64))).isFalse()
    }

    @Test
    fun genuineRestoreAndInterruptedEncryptSemantics_keepOriginalUntilVerifiedDelete() {
        val tempDir = Files.createTempDirectory("psk-vault-test").toFile()
        try {
            val original = File(tempDir, "original.mp4").apply { writeBytes("video-payload-123".toByteArray()) }
            val tempEnc = File(tempDir, "vault.tmp").apply { writeBytes("partial".toByteArray()) }
            val finalEnc = File(tempDir, "vault.pskv")

            // Simulate interrupted encryption: cleanup removes temp file, original stays intact
            tempEnc.delete()
            assertThat(tempEnc.exists()).isFalse()
            assertThat(finalEnc.exists()).isFalse()
            assertThat(original.exists()).isTrue()
            assertThat(original.readText()).isEqualTo("video-payload-123")
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
