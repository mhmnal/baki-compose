package app.baki

private const val SQLITE_KEY_FILE = "sqlite.key"

/** The database passphrase is itself sealed by the platform StoreCipher. */
fun sqlitePassphrase(): String {
    // Only generate a fresh passphrase when sqlite.key truly does not exist yet.
    // A transient Keystore/I/O read error must propagate instead of overwriting the key and
    // permanently locking the user out of baki.db.
    val raw = LocalStore.readText(SQLITE_KEY_FILE)
    if (raw != null) {
        val existing = raw.trim()
        if (existing.length >= 32) return existing
        error("Stored SQLite key is damaged or truncated")
    }
    if (LocalStore.exists(SQLITE_KEY_FILE)) {
        error("Stored SQLite key exists but could not be read")
    }
    val fresh = secureRandomHex(32)
    LocalStore.writeText(SQLITE_KEY_FILE, fresh)
    return fresh
}
