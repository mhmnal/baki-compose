package app.baki

import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.file.Files

/**
 * Spawns a real, isolated Node `server/server.mjs` process bound to an ephemeral loopback port
 * with a temporary `BAKI_DATA_DIR`, so JVM integration tests exercise real HTTP sync without
 * ever touching `~/.local/share/baki-server/data.json` or silently skipping.
 */
class EphemeralTestServer private constructor(
    val baseUrl: String,
    val dataDir: File,
    private val process: Process,
) : AutoCloseable {

    override fun close() {
        runCatching { process.destroy() }
        runCatching {
            if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
        }
        runCatching { dataDir.deleteRecursively() }
    }

    companion object {
        private fun repoRoot(): File {
            var cur = File(System.getProperty("user.dir")).canonicalFile
            repeat(5) {
                if (File(cur, "server/server.mjs").exists()) return cur
                cur = cur.parentFile ?: return cur
            }
            error("Could not locate server/server.mjs from ${System.getProperty("user.dir")}")
        }

        private fun freePort(): Int = ServerSocket(0).use { it.localPort }

        fun start(token: String = ""): EphemeralTestServer {
            val root = repoRoot()
            val port = freePort()
            val tmpDir = Files.createTempDirectory("baki-e2e-srv-").toFile()
            val pb = ProcessBuilder("node", File(root, "server/server.mjs").absolutePath)
                .directory(root)
                .redirectErrorStream(true)
            pb.environment().apply {
                put("PORT", port.toString())
                put("HOST", "127.0.0.1")
                put("BAKI_DATA_DIR", tmpDir.absolutePath)
                put("NO_MDNS", "1")
                if (token.isNotBlank()) put("BAKI_TOKEN", token) else remove("BAKI_TOKEN")
            }
            val proc = pb.start()
            val baseUrl = "http://127.0.0.1:$port"
            val deadline = System.currentTimeMillis() + 8_000L
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) {
                    val out = proc.inputStream.bufferedReader().readText()
                    tmpDir.deleteRecursively()
                    error("Ephemeral server exited early (${proc.exitValue()}): $out")
                }
                val ok = runCatching {
                    val conn = URL("$baseUrl/api/ping").openConnection() as HttpURLConnection
                    conn.connectTimeout = 400
                    conn.readTimeout = 400
                    conn.responseCode == 200
                }.getOrDefault(false)
                if (ok) return EphemeralTestServer(baseUrl, tmpDir, proc)
                Thread.sleep(60)
            }
            proc.destroyForcibly()
            tmpDir.deleteRecursively()
            error("Timed out waiting for ephemeral Baki server at $baseUrl")
        }
    }
}
