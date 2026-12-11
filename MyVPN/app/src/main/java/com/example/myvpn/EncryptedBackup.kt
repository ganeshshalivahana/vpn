package com.example.myvpn

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-encrypted backup envelope (JSON):
 * PBKDF2-HMAC-SHA256 (150k rounds) -> AES-256-GCM. Used for encrypted file
 * backups and WebDAV sync payloads; the plaintext is the same JSON array the
 * plain backup uses. The envelope is built/parsed as plain text (base64 values
 * need no escaping) so this class stays usable in local unit tests too.
 */
object EncryptedBackup {

    fun encrypt(plainJson: String, passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val data = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return """
        {
          "format": "myvpn-enc-backup",
          "version": 1,
          "salt": "${enc.encodeToString(salt)}",
          "iv": "${enc.encodeToString(iv)}",
          "data": "${enc.encodeToString(data)}"
        }
        """.trimIndent()
    }

    fun decrypt(envelopeJson: String, passphrase: String): String {
        require(Regex(""""format"\s*:\s*"myvpn-enc-backup"""").containsMatchIn(envelopeJson)) {
            "Not an encrypted MyVPN backup"
        }
        fun field(name: String): String =
            Regex(""""$name"\s*:\s*"([^"]+)"""").find(envelopeJson)?.groupValues?.get(1)
                ?: throw IllegalArgumentException("Missing field: $name")
        val salt = Base64.getDecoder().decode(field("salt"))
        val iv = Base64.getDecoder().decode(field("iv"))
        val data = Base64.getDecoder().decode(field("data"))
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(data).decodeToString()
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 150_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
