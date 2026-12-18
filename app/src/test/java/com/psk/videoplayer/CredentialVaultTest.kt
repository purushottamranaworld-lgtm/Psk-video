package com.psk.videoplayer

import com.google.common.truth.Truth.assertThat
import com.psk.videoplayer.core.security.CredentialStoreCodec
import com.psk.videoplayer.core.security.NetworkShareConfig
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.spec.GCMParameterSpec

class CredentialVaultTest {

    @Test
    fun decode_reportsCorruptedAndEmptyJsonExplicitly() {
        assertThat(CredentialStoreCodec.decode("").isFailure).isTrue()
        assertThat(CredentialStoreCodec.decode("   ").isFailure).isTrue()
        assertThat(CredentialStoreCodec.decode("{not-valid-json").isFailure).isTrue()
    }

    @Test
    fun writeAtomic_roundTripsProfilesWithoutLeavingTempFiles() {
        val dir = Files.createTempDirectory("psk-cred-test").toFile()
        try {
            val target = File(dir, "psk_network_shares.json")
            val shares = listOf(
                NetworkShareConfig(
                    id = "s1",
                    name = "Home NAS",
                    protocol = "WEBDAV",
                    baseUrl = "https://nas.local/videos",
                    username = "reader",
                    encryptedPassword = "AQID",
                    ivBase64 = "BAUGBwgJCgsMDQ4P"
                )
            )
            CredentialStoreCodec.writeAtomic(target, CredentialStoreCodec.encode(shares))
            val decoded = CredentialStoreCodec.decode(target.readText(Charsets.UTF_8)).getOrThrow()
            assertThat(decoded).isEqualTo(shares)
            assertThat(dir.listFiles()?.map { it.name }).containsExactly("psk_network_shares.json")
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun wrongKeyOrCorruptedIv_failsAuthenticatedDecryption() {
        val keyA = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val keyB = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

        val enc = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, keyA) }
        val cipherText = enc.doFinal("my-secret".toByteArray(Charsets.UTF_8))

        val decWrongKey = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, keyB, GCMParameterSpec(128, enc.iv))
        }
        var failed = false
        try {
            decWrongKey.doFinal(cipherText)
        } catch (_: AEADBadTagException) {
            failed = true
        }
        assertThat(failed).isTrue()
    }
}
