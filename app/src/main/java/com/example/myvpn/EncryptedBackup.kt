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
 * PBKDF2-HMAC-SHA256 -> AES-256-GCM. Used for encrypted file backups and
 * WebDAV sync payloads; the plaintext is the same JSON array the plain
 * backup uses. The envelope is built/parsed as plain text (base64 values
 * need no escaping) so this class stays usable in local unit tests too.
 *
 * v2 envelopes store the PBKDF2 iteration count ("iter", currently 600k per
 * OWASP guidance); v1 envelopes without it are decrypted at the legacy
 * 150k rounds so old backups keep working.
 */
object EncryptedBackup {

    const val CURRENT_ITERATIONS = 600_000
    const val LEGACY_ITERATIONS = 150_000
    const val MIN_PASSPHRASE_LENGTH = 12

    fun encrypt(plainJson: String, passphrase: String): String {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "Passphrase must be at least $MIN_PASSPHRASE_LENGTH characters"
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(passphrase, salt, CURRENT_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val data = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return """
        {
          "format": "myvpn-enc-backup",
          "version": 2,
          "iter": $CURRENT_ITERATIONS,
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
        // Iteration count comes from the envelope (v2+); legacy v1 = 150k.
        // Clamp so a crafted envelope cannot force an unbounded KDF.
        val iter = Regex(""""iter"\s*:\s*(\d+)""").find(envelopeJson)
            ?.groupValues?.get(1)?.toIntOrNull()
            ?.coerceIn(1, 2_000_000) ?: LEGACY_ITERATIONS
        val key = deriveKey(passphrase, salt, iter)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(data).decodeToString()
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
