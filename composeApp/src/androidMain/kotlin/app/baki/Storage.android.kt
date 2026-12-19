package app.baki

import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

actual object LocalStore {
    private var dir: File? = null
    private val fileLocks = ConcurrentHashMap<String, Any>()

    fun attach(base: File) { dir = base }

    private fun baseDir(): File =
        (dir ?: File(System.getProperty("java.io.tmpdir") ?: ".")).apply { mkdirs() }

    private fun lockFor(f: File): Any = fileLocks.computeIfAbsent(f.absolutePath) { Any() }

    private fun file(): File = File(baseDir(), "store.json")

    /** Everything on disk is sealed with a Keystore key; legacy plaintext is read then re-sealed. */
    private val migratedOnce = ConcurrentHashMap.newKeySet<String>()

    /** Throws when the file exists but cannot be decrypted: the caller must not treat that as empty. */
    private fun readSealedLocked(f: File): String? {
        if (!f.exists()) return null
        val raw = f.readBytes()
        val sealed = StoreEnvelope.open(raw) != null
        val text = StoreCipher.decrypt(raw).decodeToString()
        // first launch after the update: re-write any legacy plaintext file sealed
        if (!sealed && migratedOnce.add(f.absolutePath)) {
            runCatching { writeSealedLocked(f, text) }
        }
        return text
    }

    private fun readSealed(f: File): String? = synchronized(lockFor(f)) { readSealedLocked(f) }

    private fun writeSealedLocked(f: File, text: String) {
        val parent = f.parentFile?.apply { mkdirs() } ?: baseDir()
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

    actual fun readText(name: String): String? = readSealed(File(baseDir(), File(name).name))

    actual fun writeText(name: String, text: String) = writeSealed(File(baseDir(), File(name).name), text)

    actual fun updateText(name: String, transform: (String?) -> String?): String? {
        val f = File(baseDir(), File(name).name)
        return synchronized(lockFor(f)) {
            val current = readSealedLocked(f)
            val next = transform(current)
            if (next != null && next != current) {
                writeSealedLocked(f, next)
            }
            next ?: current
        }
    }

    actual fun exists(name: String): Boolean = File(baseDir(), File(name).name).exists()

    actual fun readBytes(name: String): ByteArray? {
        val f = File(baseDir(), File(name).name)
        return synchronized(lockFor(f)) { if (f.exists()) f.readBytes() else null }
    }

    actual fun writeBytes(name: String, bytes: ByteArray) {
        val f = File(baseDir(), File(name).name)
        synchronized(lockFor(f)) {
            val parent = f.parentFile?.apply { mkdirs() } ?: baseDir()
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
        val f = File(baseDir(), File(name).name)
        synchronized(lockFor(f)) {
            f.parentFile?.mkdirs()
            FileOutputStream(f, true).use { out ->
                out.write(bytes)
                out.fd.sync()
            }
        }
    }

    actual fun deleteBytes(name: String) {
        val f = File(baseDir(), File(name).name)
        synchronized(lockFor(f)) { f.delete() }
    }

    actual fun quarantine(name: String): String? {
        val f = File(baseDir(), File(name).name)
        return synchronized(lockFor(f)) {
            if (!f.exists()) return@synchronized null
            val dest = File(baseDir(), f.name + ".corrupt-" + System.currentTimeMillis())
            if (f.renameTo(dest)) dest.absolutePath else null
        }
    }
}
