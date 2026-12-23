package app.baki

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

actual object RouteCrypto {

    private fun key(secret: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256").digest(requireRouteSecret(secret).encodeToByteArray())
        return SecretKeySpec(digest, "AES")
    }

    private fun pbkdf2Key(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val secret = requireRouteSecret(passphrase)
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        return try {
            val encoded = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    actual fun seal(secret: String, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(secret), GCMParameterSpec(128, iv))
        return RouteEnvelope.wrap(iv, cipher.doFinal(plain))
    }

    actual fun open(secret: String, sealed: ByteArray): ByteArray {
        val (iv, body) = RouteEnvelope.unwrap(sealed) ?: error("not a route envelope")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(secret), GCMParameterSpec(128, iv))
        return cipher.doFinal(body)
    }

    actual fun sealBackupV2(passphrase: String, plain: ByteArray): ByteArray {
        val rng = SecureRandom()
        val salt = ByteArray(BackupV2Envelope.DEFAULT_SALT_LEN).also(rng::nextBytes)
        val iv = ByteArray(12).also(rng::nextBytes)
        val iterations = BackupV2Envelope.DEFAULT_ITERATIONS
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, pbkdf2Key(passphrase, salt, iterations), GCMParameterSpec(128, iv))
        return BackupV2Envelope.wrap(salt, iterations, iv, cipher.doFinal(plain))
    }

    actual fun openBackupV2(passphrase: String, sealed: ByteArray): ByteArray {
        val parts = BackupV2Envelope.unwrap(sealed) ?: error("not a BK2 backup envelope")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            pbkdf2Key(passphrase, parts.salt, parts.iterations),
            GCMParameterSpec(128, parts.iv),
        )
        return cipher.doFinal(parts.body)
    }
}
