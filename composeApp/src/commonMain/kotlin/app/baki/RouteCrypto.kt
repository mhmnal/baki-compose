package app.baki

/**
 * Seals a route before it leaves the device. The ledger and the movement history have different
 * trust levels: the desk may see the ledger over plain HTTP on the LAN, but a trace is sealed with a
 * key that only the two clients know.
 *
 * Envelope: "RT1" | ivLen (1 byte) | iv | ciphertext (GCM tag included).
 */
object RouteEnvelope {
    private val MAGIC = "RT1".encodeToByteArray()

    fun wrap(iv: ByteArray, ciphertext: ByteArray): ByteArray =
        MAGIC + byteArrayOf(iv.size.toByte()) + iv + ciphertext

    /** null when the bytes are not one of ours. */
    fun unwrap(bytes: ByteArray): Pair<ByteArray, ByteArray>? {
        if (bytes.size < MAGIC.size + 1) return null
        for (i in MAGIC.indices) if (bytes[i] != MAGIC[i]) return null
        val ivLen = bytes[MAGIC.size].toInt()
        if (ivLen <= 0 || bytes.size < MAGIC.size + 1 + ivLen + 16) return null
        val iv = bytes.copyOfRange(MAGIC.size + 1, MAGIC.size + 1 + ivLen)
        val body = bytes.copyOfRange(MAGIC.size + 1 + ivLen, bytes.size)
        return iv to body
    }
}

/**
 * Salted PBKDF2-HMAC-SHA256 AES-256-GCM backup envelope (v2):
 * "BK2" (3B) | saltLen (1B) | salt | iterations (4B BE uint32) | ivLen (1B) | iv | ciphertext+tag (16B).
 */
data class BackupV2Parts(
    val salt: ByteArray,
    val iterations: Int,
    val iv: ByteArray,
    val body: ByteArray,
)

object BackupV2Envelope {
    private val MAGIC = "BK2".encodeToByteArray()
    const val DEFAULT_SALT_LEN = 16
    const val DEFAULT_ITERATIONS = 210_000
    const val MIN_ITERATIONS = 10_000
    const val MAX_ITERATIONS = 2_000_000

    fun wrap(salt: ByteArray, iterations: Int, iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val iterBytes = byteArrayOf(
            ((iterations ushr 24) and 0xFF).toByte(),
            ((iterations ushr 16) and 0xFF).toByte(),
            ((iterations ushr 8) and 0xFF).toByte(),
            (iterations and 0xFF).toByte(),
        )
        return MAGIC + byteArrayOf(salt.size.toByte()) + salt + iterBytes + byteArrayOf(iv.size.toByte()) + iv + ciphertext
    }

    fun unwrap(bytes: ByteArray): BackupV2Parts? {
        if (bytes.size < MAGIC.size + 1) return null
        for (i in MAGIC.indices) if (bytes[i] != MAGIC[i]) return null
        val saltLen = bytes[MAGIC.size].toInt() and 0xFF
        if (saltLen < 8 || saltLen > 64) return null
        val iterPos = MAGIC.size + 1 + saltLen
        if (bytes.size < iterPos + 4 + 1) return null
        val salt = bytes.copyOfRange(MAGIC.size + 1, iterPos)
        val iterations = ((bytes[iterPos].toInt() and 0xFF) shl 24) or
            ((bytes[iterPos + 1].toInt() and 0xFF) shl 16) or
            ((bytes[iterPos + 2].toInt() and 0xFF) shl 8) or
            (bytes[iterPos + 3].toInt() and 0xFF)
        if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) return null
        val ivLen = bytes[iterPos + 4].toInt() and 0xFF
        val ivPos = iterPos + 5
        if (ivLen <= 0 || bytes.size < ivPos + ivLen + 16) return null
        val iv = bytes.copyOfRange(ivPos, ivPos + ivLen)
        val body = bytes.copyOfRange(ivPos + ivLen, bytes.size)
        return BackupV2Parts(salt, iterations, iv, body)
    }
}

/** AES-GCM with keys derived from the shared passphrase. Implemented per platform via JCE. */
expect object RouteCrypto {
    fun seal(secret: String, plain: ByteArray): ByteArray
    fun open(secret: String, sealed: ByteArray): ByteArray
    fun sealBackupV2(passphrase: String, plain: ByteArray): ByteArray
    fun openBackupV2(passphrase: String, sealed: ByteArray): ByteArray
}

/** The shared secret must never be empty: an unsealed trace is a privacy bug, not a fallback. */
fun requireRouteSecret(secret: String): String {
    require(secret.isNotBlank()) { "a route key is required before routes can sync" }
    return secret
}
