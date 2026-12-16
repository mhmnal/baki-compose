package app.baki

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncAndPairingTest {

    @Test
    fun privateLanUrlClassifierRespectsLanVsTailscaleAndPublic() {
        assertTrue(isPrivateLanUrl("http://192.168.1.32:8787"))
        assertTrue(isPrivateLanUrl("http://10.0.0.5:8787"))
        assertTrue(isPrivateLanUrl("http://172.16.4.2:8787"))
        assertTrue(isPrivateLanUrl("http://172.31.255.1:8787"))
        assertTrue(isPrivateLanUrl("http://127.0.0.1:8787"))
        assertTrue(isPrivateLanUrl("http://localhost:8787"))
        assertTrue(isPrivateLanUrl("http://min-laptop.local:8787"))

        // Tailscale CGNAT (100.64.0.0/10), MagicDNS, and public hosts must stay routable on cellular
        assertFalse(isPrivateLanUrl("http://100.88.12.3:8787"))
        assertFalse(isPrivateLanUrl("https://baki.tail1234.ts.net"))
        assertFalse(isPrivateLanUrl("https://sync.example.com"))
        assertFalse(isPrivateLanUrl("http://172.32.0.1:8787"))
        assertFalse(isPrivateLanUrl(""))
    }

    @Test
    fun pairingLinkRoundTripAndLoopbackResolution() {
        assertEquals("http://192.168.1.32:8787", resolvePairingUrl("http://127.0.0.1:8787", "192.168.1.32"))
        assertEquals("http://192.168.1.32:8787", resolvePairingUrl("http://localhost:8787/", "192.168.1.32"))
        assertEquals("https://192.168.1.32:8443", resolvePairingUrl("https://127.0.0.1:8443", "192.168.1.32"))
        assertEquals("http://100.80.1.2:8787", resolvePairingUrl("http://100.80.1.2:8787", "192.168.1.32"))

        val original = PairingPayload(
            serverUrl = "http://192.168.1.32:8787",
            serverToken = "tok+abc/123=xyz&test",
            routeSecret = "my route pass!@#",
            syncRoutes = true,
        )
        val uri = encodePairingUri(original)
        assertTrue(uri.startsWith("baki://pair?"))
        val parsed = parsePairingUri(uri)
        assertEquals(original, parsed)

        // Reject invalid schemes or malformed links
        assertNull(parsePairingUri("https://example.com"))
        assertNull(parsePairingUri("baki://pair?u=ftp://192.168.1.32"))
        assertNull(parsePairingUri("baki://pair?t=onlytoken"))
    }

    @Test
    fun qrEncoderMatchesIsoVectorsAndStructuralInvariants() {
        // ISO/IEC 18004 Table C.1 exact BCH(15,5) format bits for ECC Level M
        assertEquals(0x5412, QrEncoder.formatBitsForMaskM(0))
        assertEquals(0x5125, QrEncoder.formatBitsForMaskM(1))
        assertEquals(0x5E7C, QrEncoder.formatBitsForMaskM(2))

        // ISO/IEC 18004 Table D.1 exact Golay(18,6) version info bits
        assertEquals(0x07C94, QrEncoder.versionBits(7))
        assertEquals(0x0A4D3, QrEncoder.versionBits(10))

        val samples = listOf(
            "baki://pair?u=http%3A%2F%2F192.168.1.32%3A8787",
            encodePairingUri(
                PairingPayload(
                    serverUrl = "http://192.168.1.32:8787",
                    serverToken = "a".repeat(64),
                    routeSecret = "secret-route-key-2026",
                    syncRoutes = true,
                ),
            ),
        )
        for (sample in samples) {
            val qr = assertNotNull(QrEncoder.encode(sample), "QR should encode ${sample.length} bytes")
            assertEquals(17 + 4 * qr.version, qr.size)
            assertEquals(qr.size * qr.size, qr.modules.size)
            // Verify all 3 finder centers are dark and 1-ring around center is dark, 2-ring is light
            for ((cx, cy) in listOf(3 to 3, (qr.size - 4) to 3, 3 to (qr.size - 4))) {
                assertTrue(qr.get(cx, cy), "finder center dark at ($cx,$cy)")
                assertFalse(qr.get(cx - 2, cy), "finder white ring at ($cx,$cy)")
                assertTrue(qr.get(cx - 3, cy), "finder outer dark border at ($cx,$cy)")
            }
            // Fixed dark module at (8, size - 8)
            assertTrue(qr.get(8, qr.size - 8))
            // Timing pattern alternates starting dark at (8, 6)
            assertTrue(qr.get(8, 6))
            assertFalse(qr.get(9, 6))
            // Full spec round-trip: read format bits from both copies, unmask, zigzag-read, decode UTF-8
            assertEquals(sample, decodeByteModeQrForTest(qr))
        }
    }

    /** Independent reader for Byte-mode ECC-M QR matrices (verifies format copies, unmasking, zigzag & UTF-8). */
    private fun decodeByteModeQrForTest(qr: QrMatrix): String {
        val size = qr.size
        // Read Copy 1 format bits (MSB 14..0)
        var fmt1 = 0
        fun push1(x: Int, y: Int) { fmt1 = (fmt1 shl 1) or if (qr.get(x, y)) 1 else 0 }
        for (x in 0..5) push1(x, 8)
        push1(7, 8); push1(8, 8); push1(8, 7)
        for (y in 5 downTo 0) push1(8, y)

        // Read Copy 2 format bits (MSB 14..0)
        var fmt2 = 0
        fun push2(x: Int, y: Int) { fmt2 = (fmt2 shl 1) or if (qr.get(x, y)) 1 else 0 }
        for (i in 0..6) push2(8, size - 1 - i)
        for (i in 0..7) push2(size - 8 + i, 8)

        assertEquals(fmt1, fmt2, "Both QR format info copies must be identical")
        val mask = (0..7).first { QrEncoder.formatBitsForMaskM(it) == fmt1 }

        // Reconstruct function-module mask independently from ISO geometry
        val isFunc = BooleanArray(size * size)
        fun mark(x: Int, y: Int) { if (x in 0 until size && y in 0 until size) isFunc[y * size + x] = true }
        for (i in 0 until size) { mark(i, 6); mark(6, i) }
        for ((cx, cy) in listOf(3 to 3, (size - 4) to 3, 3 to (size - 4))) {
            for (dy in -4..4) for (dx in -4..4) mark(cx + dx, cy + dy)
        }
        val alignCenters = when (qr.version) {
            1 -> intArrayOf()
            2 -> intArrayOf(6, 18)
            3 -> intArrayOf(6, 22)
            4 -> intArrayOf(6, 26)
            5 -> intArrayOf(6, 30)
            6 -> intArrayOf(6, 34)
            7 -> intArrayOf(6, 22, 38)
            8 -> intArrayOf(6, 24, 42)
            9 -> intArrayOf(6, 26, 46)
            10 -> intArrayOf(6, 28, 50)
            11 -> intArrayOf(6, 30, 54)
            12 -> intArrayOf(6, 32, 58)
            else -> error("unexpected version ${qr.version}")
        }
        for (i in alignCenters.indices) for (j in alignCenters.indices) {
            if ((i == 0 && j == 0) || (i == 0 && j == alignCenters.lastIndex) || (i == alignCenters.lastIndex && j == 0)) continue
            for (dy in -2..2) for (dx in -2..2) mark(alignCenters[i] + dx, alignCenters[j] + dy)
        }
        for (i in 0..8) { mark(8, i); mark(i, 8) }
        for (i in 0..7) { mark(size - 1 - i, 8); mark(8, size - 1 - i) }
        if (qr.version >= 7) {
            for (i in 0 until 6) for (j in 0 until 3) {
                mark(size - 11 + j, i); mark(i, size - 11 + j)
            }
        }

        // Zigzag read & unmask
        val bits = ArrayList<Int>()
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                val y = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val x = right - j
                    if (!isFunc[y * size + x]) {
                        val invert = when (mask) {
                            0 -> (x + y) % 2 == 0
                            1 -> y % 2 == 0
                            2 -> x % 3 == 0
                            3 -> (x + y) % 3 == 0
                            4 -> ((y / 2) + (x / 3)) % 2 == 0
                            5 -> (x * y) % 2 + (x * y) % 3 == 0
                            6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
                            7 -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
                            else -> false
                        }
                        bits.add(if (qr.get(x, y) xor invert) 1 else 0)
                    }
                }
            }
            upward = !upward
            right -= 2
        }
        val codewords = IntArray(bits.size / 8) { idx ->
            var v = 0
            for (k in 0..7) v = (v shl 1) or bits[idx * 8 + k]
            v
        }
        // De-interleave data blocks for versions 1..12 ECC M
        val blockCounts = mapOf(
            1 to listOf(16),
            2 to listOf(28),
            3 to listOf(44),
            4 to listOf(32, 32),
            5 to listOf(43, 43),
            6 to listOf(27, 27, 27, 27),
            7 to listOf(31, 31, 31, 31),
            8 to listOf(38, 38, 39, 39),
            9 to listOf(36, 36, 36, 37, 37),
            10 to listOf(43, 43, 43, 43, 44),
            11 to listOf(50, 51, 51, 51, 51),
            12 to listOf(36, 36, 36, 36, 36, 36, 37, 37),
        ).getValue(qr.version)
        val blocks = blockCounts.map { IntArray(it) }
        var pos = 0
        for (i in 0 until blockCounts.max()) {
            for (b in blocks) if (i < b.size) b[i] = codewords[pos++]
        }
        val stream = blocks.flatMap { it.toList() }
        var bitCursor = 0
        fun readBits(n: Int): Int {
            var v = 0
            repeat(n) {
                val cw = stream[bitCursor ushr 3]
                val bit = (cw ushr (7 - (bitCursor and 7))) and 1
                v = (v shl 1) or bit
                bitCursor++
            }
            return v
        }
        assertEquals(0b0100, readBits(4), "Byte mode indicator")
        val len = readBits(if (qr.version <= 9) 8 else 16)
        val decoded = ByteArray(len) { readBits(8).toByte() }
        return decoded.decodeToString()
    }

    @Test
    fun trackerClientThrowsTypedAuthExceptionOn401(): Unit = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/") { ex ->
            val body = """{"ok":false,"error":"Unauthorized"}""".encodeToByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(401, body.size.toLong())
            ex.responseBody.use { it.write(body) }
        }
        server.start()
        val client = TrackerClient("http://127.0.0.1:${server.address.port}", token = "")
        try {
            val err = assertFailsWith<SyncAuthException> { client.pull() }
            assertTrue(err.message!!.contains("API token", ignoreCase = true))
            assertFailsWith<SyncAuthException> { client.push(Store()) }
        } finally {
            client.close()
            server.stop(0)
        }
    }

    @Test
    fun repoAutoHealsStaleLanIpOnWifiAndSyncs(): Unit = runBlocking {
        val token = "test-secret-token"
        val remoteStore = Store(
            entries = listOf(
                Entry(
                    id = "healed-entry-1",
                    date = "2026-12-16",
                    type = "expense",
                    cat = "fuel",
                    amount = 2500,
                    note = "From healed host",
                    updated = "2026-12-16T10:00:00",
                ),
            ),
            updatedAt = "2026-12-16T10:00:00",
        )
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/data") { ex ->
            val gotToken = ex.requestHeaders.getFirst("X-Baki-Token")
            if (gotToken != token) {
                val body = """{"ok":false,"error":"Unauthorized"}""".encodeToByteArray()
                ex.sendResponseHeaders(401, body.size.toLong())
                ex.responseBody.use { it.write(body) }
                return@createContext
            }
            val payload = """{"ok":true,"data":${BakiJson.encodeToString(Store.serializer(), remoteStore)}}"""
                .encodeToByteArray()
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.start()
        val liveUrl = "http://127.0.0.1:${server.address.port}"
        val discoverCalls = AtomicInteger(0)
        val previous = loadLocal()
        val previousCfg = loadConfig()
        try {
            val repo = BakiRepo(
                initial = ClientConfig(
                    storageEngine = "json",
                    serverUrl = "http://127.0.0.1:1", // stale dead LAN port
                    serverToken = token,
                    allowWrites = false,
                ),
                networkStateProvider = { NetworkState(isLanWifi = true, networkKey = 101L) },
                discoverServer = {
                    discoverCalls.incrementAndGet()
                    DiscoveredServer(liveUrl, "127.0.0.1", server.address.port, source = "mdns")
                },
            )
            try {
                repo.sync()
                assertEquals(1, discoverCalls.get(), "should auto-discover once when stale LAN port fails")
                assertEquals(liveUrl, repo.config.serverUrl, "saved LAN URL should auto-heal")
                assertEquals("synced", repo.status)
                assertTrue(repo.store.entries.any { it.id == "healed-entry-1" })
            } finally {
                repo.close()
            }
        } finally {
            saveLocal(previous, markDirty = false)
            saveConfig(previousCfg)
            server.stop(0)
        }
    }

    @Test
    fun repoPausesPrivateLanOnCellularAndRateLimitsDiscoveryPerNetwork(): Unit = runBlocking {
        val discoverCalls = AtomicInteger(0)
        var netState = NetworkState(isLanWifi = false, networkKey = 0L)
        val previous = loadLocal()
        val previousCfg = loadConfig()
        try {
            val repo = BakiRepo(
                initial = ClientConfig(
                    storageEngine = "json",
                    serverUrl = "http://127.0.0.1:1",
                    allowWrites = false,
                ),
                networkStateProvider = { netState },
                discoverServer = {
                    discoverCalls.incrementAndGet()
                    null
                },
            )
            try {
                // On cellular / Android Auto P2P: skip polling & discovery completely
                repo.sync()
                assertTrue(repo.pausedOnCellular)
                assertNull(repo.lastError)
                assertEquals(0, discoverCalls.get())

                // Join café Wi-Fi (networkKey = 42): try discovery once, do not spam on repeat syncs
                netState = NetworkState(isLanWifi = true, networkKey = 42L)
                repo.sync()
                assertFalse(repo.pausedOnCellular)
                assertEquals(1, discoverCalls.get())
                repo.sync()
                assertEquals(1, discoverCalls.get(), "must not re-discover on same Wi-Fi handle within cooldown")

                // Arrive at home Wi-Fi (networkKey = 43): new network resets cooldown and retries once
                netState = NetworkState(isLanWifi = true, networkKey = 43L)
                repo.sync()
                assertEquals(2, discoverCalls.get(), "new Wi-Fi network handle should retry discovery once")
            } finally {
                repo.close()
            }
        } finally {
            saveLocal(previous, markDirty = false)
            saveConfig(previousCfg)
        }
    }
}
