package app.baki

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

actual object LocalStore {
    private val dir: File by lazy {
        val home = System.getProperty("user.home") ?: "."
        File(home, ".local/share/baki").also { it.mkdirs() }
    }
    private val fileLocks = ConcurrentHashMap<String, Any>()

    private fun lockFor(f: File): Any = fileLocks.computeIfAbsent(f.absolutePath) { Any() }

    private fun file(): File = File(dir, "store.json")

    /** Throws when the file exists but cannot be decrypted: the caller must not treat that as empty. */
    private fun readSealedLocked(f: File): String? {
        if (!f.exists()) return null
        return StoreCipher.decrypt(f.readBytes()).decodeToString()
    }

    private fun readSealed(f: File): String? = synchronized(lockFor(f)) { readSealedLocked(f) }

    private fun writeSealedLocked(f: File, text: String) {
        val parent = f.parentFile?.apply { mkdirs() } ?: dir
        val encrypted = StoreCipher.encrypt(text.encodeToByteArray())
        val tmp = File.createTempFile(f.name + ".", ".tmp", parent)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(encrypted)
                out.fd.sync()
            }
            // never rotate a damaged/empty store over the last good backup
            if (looksSealed(f)) {
                runCatching { f.copyTo(File(parent, f.name + ".bak"), overwrite = true) }
            }
            if (!tmp.renameTo(f)) {
                // cross-device or a locked file: fall back to a direct fsynced write inside the file lock
                FileOutputStream(f).use { out ->
                    out.write(encrypted)
                    out.fd.sync()
                }
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun writeSealed(f: File, text: String) = synchronized(lockFor(f)) { writeSealedLocked(f, text) }

    private fun looksSealed(f: File): Boolean {
        if (!f.exists() || f.length() < 8) return false
        return runCatching {
            f.inputStream().use { input ->
                val magic = ByteArray(5)
                input.read(magic) == 5 && String(magic, Charsets.US_ASCII) == "BAKI1"
            }
        }.getOrDefault(false)
    }

    actual fun read(): String? = readSealed(file())

    actual fun write(text: String) = writeSealed(file(), text)

    actual fun path(): String = file().absolutePath

    actual fun readText(name: String): String? = readSealed(File(dir, File(name).name))

    actual fun writeText(name: String, text: String) = writeSealed(File(dir, File(name).name), text)

    actual fun updateText(name: String, transform: (String?) -> String?): String? {
        val f = File(dir, File(name).name)
        return synchronized(lockFor(f)) {
            val current = readSealedLocked(f)
            val next = transform(current)
            if (next != null && next != current) {
                writeSealedLocked(f, next)
            }
            next ?: current
        }
    }

    actual fun exists(name: String): Boolean = File(dir, File(name).name).exists()

    actual fun readBytes(name: String): ByteArray? {
        val f = File(dir, File(name).name)
        return synchronized(lockFor(f)) { if (f.exists()) f.readBytes() else null }
    }

    actual fun writeBytes(name: String, bytes: ByteArray) {
        val f = File(dir, File(name).name)
        synchronized(lockFor(f)) {
            val parent = f.parentFile?.apply { mkdirs() } ?: dir
            val tmp = File.createTempFile(f.name + ".", ".tmp", parent)
            try {
                FileOutputStream(tmp).use { out ->
                    out.write(bytes)
                    out.fd.sync()
                }
                if (!tmp.renameTo(f)) {
                    FileOutputStream(f).use { out ->
                        out.write(bytes)
                        out.fd.sync()
                    }
                }
            } finally {
                if (tmp.exists()) tmp.delete()
            }
        }
    }

    actual fun appendBytes(name: String, bytes: ByteArray) {
        val f = File(dir, File(name).name)
        synchronized(lockFor(f)) {
            f.parentFile?.mkdirs()
            FileOutputStream(f, true).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
        }
    }

    actual fun deleteBytes(name: String) {
        val f = File(dir, File(name).name)
        synchronized(lockFor(f)) { f.delete() }
    }

    actual fun quarantine(name: String): String? {
        val f = File(dir, File(name).name)
        return synchronized(lockFor(f)) {
            if (!f.exists()) return@synchronized null
            val dest = File(dir, f.name + ".corrupt-" + System.currentTimeMillis())
            if (f.renameTo(dest)) dest.absolutePath else null
        }
    }
}
