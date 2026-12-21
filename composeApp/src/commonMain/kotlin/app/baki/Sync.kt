package app.baki

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.plugins.sse.sse
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Thrown when the server rejects the request with HTTP 401/403 (missing or mismatched API token). */
class SyncAuthException(message: String) : IllegalStateException(message)

/** Thrown when the server answers with a non-success HTTP status other than 401/403/304. */
class SyncHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

@Serializable
private data class DataEnvelope(val ok: Boolean = true, val data: Store? = null, val version: String? = null)

@Serializable
private data class OpsBody(val ops: List<LedgerOperation>)

@Serializable
private data class OpsResponse(val ok: Boolean = true, val accepted: List<String> = emptyList())

@Serializable
private data class PushBody(
    val data: Store,
    @SerialName("deletedIds") val deletedIds: List<String> = emptyList(),
    @SerialName("undeleteIds") val undeleteIds: List<String> = emptyList(),
)

/** Optional non-PII motion & fare summary stored in the server route index (zero coordinates). */
@Serializable
data class RouteBlobSummary(
    val movingPct: Int,
    val avgMovingKmh: Double,
    val waitMs: Long,
    val fareCount: Int = 0,
    val deadheadKm: Double = 0.0,
)

/** One sealed trace on its way to the desk. The server treats [blob] as opaque text. */
@Serializable
data class RouteBlob(
    val shiftId: String,
    val date: String,
    val blob: String,
    val summary: RouteBlobSummary? = null,
)

@Serializable
private data class RoutesBody(val items: List<RouteBlob>)

@Serializable
private data class RoutesResponse(val ok: Boolean = true, val items: List<RouteBlob> = emptyList())

/** Latest release APK published on the LAN sync server (`GET /api/latest`). */
@Serializable
data class LatestApkInfo(
    val name: String = "",
    val version: String? = null,
    val size: Long = 0L,
    val sha256: String = "",
    @SerialName("when") val whenText: String = "",
    val url: String = "",
)

@Serializable
private data class LatestApkEnvelope(val ok: Boolean = true, val latest: LatestApkInfo? = null)

/** Recently seen client device reported by `GET /api/health`. */
@Serializable
data class ServerDeviceInfo(
    val name: String = "",
    val ip: String = "",
    val lastSeenAt: String = "",
    val lastPath: String = "",
    val requests: Int = 0,
)

/** Latest daily AES-256-GCM encrypted backup reported by `GET /api/health`. */
@Serializable
data class ServerBackupInfo(
    val name: String = "",
    val bytes: Long = 0L,
    val at: String = "",
    val encrypted: Boolean = true,
)

/** Live backend diagnostics returned by `GET /api/health`. */
@Serializable
data class ServerHealth(
    val ok: Boolean = true,
    val uptimeSec: Long = 0L,
    val dataDir: String = "",
    val entries: Int = 0,
    val shifts: Int = 0,
    val routes: Int = 0,
    val dataBytes: Long = 0L,
    val routesBytes: Long = 0L,
    val sseClients: Int = 0,
    val devices: List<ServerDeviceInfo> = emptyList(),
    val latestBackup: ServerBackupInfo? = null,
    val latestApk: LatestApkInfo? = null,
)

/** Result of an on-demand encrypted server backup (`POST /api/backup/now`). */
@Serializable
data class ServerBackupResult(
    val ok: Boolean = false,
    val file: String = "",
    val bytes: Long = 0L,
    val at: String = "",
    val encrypted: Boolean = true,
    val keySource: String = "",
)

/** True when [candidate] is a strictly newer `major.minor.patch` version than [current]. */
fun isNewerSemver(candidate: String?, current: String): Boolean {
    fun parse(v: String?): List<Int>? {
        val m = Regex("""(\d+)\.(\d+)\.(\d+)""").find(v ?: return null) ?: return null
        return listOf(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
    }
    val a = parse(candidate) ?: return false
    val b = parse(current) ?: return false
    for (i in 0..2) {
        if (a[i] != b[i]) return a[i] > b[i]
    }
    return false
}

/**
 * The same tracker server the web app talks to, so both clients share one dataset.
 * `events()` is the live channel: the server broadcasts a change after any write.
 */
class TrackerClient(
    var baseUrl: String,
    var token: String = "",
    private val http: HttpClient = defaultClient(),
    private val deviceLabel: String = platformDeviceLabel(),
) {

    private fun HttpRequestBuilder.auth() {
        if (token.isNotBlank()) header("X-Baki-Token", token)
        if (deviceLabel.isNotBlank()) header("X-Baki-Device", deviceLabel)
    }

    private fun checkStatus(status: HttpStatusCode, action: String) {
        if (status == HttpStatusCode.Unauthorized || status == HttpStatusCode.Forbidden) {
            throw SyncAuthException("API token required — scan Desktop Pair phone QR or enter token")
        }
        if (status.value !in 200..299) {
            throw SyncHttpException(status.value, "$action failed (HTTP ${status.value})")
        }
    }

    fun close() {
        runCatching { http.close() }
    }

    companion object {
        fun defaultClient(): HttpClient = HttpClient {
            install(ContentNegotiation) { json(BakiJson) }
            install(SSE)
            // never let a dead server hold the write lock: the UI must stay responsive offline
            install(HttpTimeout) {
                requestTimeoutMillis = 8_000
                connectTimeoutMillis = 4_000
                socketTimeoutMillis = 8_000
            }
        }
    }

    /** ETag of the last successful pull, so an unchanged store costs a header round-trip only. */
    private var etag: String? = null

    /** ETag of the last successful routes pull for incremental 304 short-circuiting. */
    private var routesEtag: String? = null

    /** Public unauthenticated reachability check used during discovery and health verification. */
    suspend fun ping(): Boolean = runCatching {
        val res = http.get("$baseUrl/api/ping")
        res.status.value in 200..299
    }.getOrDefault(false)

    /** Public check for the newest published Android APK on the LAN server (`/api/latest`). */
    suspend fun checkLatestApk(): LatestApkInfo? = runCatching {
        val res = http.get("$baseUrl/api/latest") { auth() }
        if (res.status != HttpStatusCode.OK) return@runCatching null
        BakiJson.decodeFromString<LatestApkEnvelope>(res.bodyAsText()).latest
    }.getOrNull()

    /** Authenticated server health, device presence, and backup freshness (`/api/health`). */
    suspend fun fetchHealth(): ServerHealth? = runCatching {
        val res = http.get("$baseUrl/api/health") { auth() }
        if (res.status != HttpStatusCode.OK) return@runCatching null
        BakiJson.decodeFromString<ServerHealth>(res.bodyAsText())
    }.getOrNull()

    /** Triggers an immediate AES-256-GCM encrypted backup snapshot on the server. */
    suspend fun triggerEncryptedBackup(): ServerBackupResult? = runCatching {
        val res = http.post("$baseUrl/api/backup/now") { auth() }
        if (res.status != HttpStatusCode.OK) return@runCatching null
        BakiJson.decodeFromString<ServerBackupResult>(res.bodyAsText())
    }.getOrNull()

    /** null means "nothing changed since the last pull". */
    suspend fun pull(): Store? {
        val res = http.get("$baseUrl/api/data") {
            auth()
            etag?.let { header(HttpHeaders.IfNoneMatch, it) }
        }
        if (res.status == HttpStatusCode.NotModified) return null
        checkStatus(res.status, "Sync pull")
        res.headers[HttpHeaders.ETag]?.let { etag = it }
        val env = BakiJson.decodeFromString<DataEnvelope>(res.bodyAsText())
        return env.data ?: Store()
    }

    /** Send durable operations in order. Old servers return 404; callers fall back to a full push. */
    suspend fun pushOps(ops: List<LedgerOperation>): List<String> {
        if (ops.isEmpty()) return emptyList()
        val res = http.post("$baseUrl/api/ops") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(BakiJson.encodeToString(OpsBody.serializer(), OpsBody(ops)))
        }
        if (res.status == HttpStatusCode.NotFound) throw UnsupportedOperationException("operation endpoint not available")
        checkStatus(res.status, "Operation push")
        return BakiJson.decodeFromString<OpsResponse>(res.bodyAsText()).accepted
    }

    suspend fun push(store: Store, deletedIds: List<String> = emptyList(), undeleteIds: List<String> = emptyList()): Store {
        val res = http.post("$baseUrl/api/data") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(BakiSyncJson.encodeToString(PushBody.serializer(), PushBody(store, deletedIds, undeleteIds)))
        }
        checkStatus(res.status, "Sync upload")
        val env = BakiJson.decodeFromString<DataEnvelope>(res.bodyAsText())
        return env.data ?: store
    }

    /** Upload sealed traces; the server stores them under the shift id. */
    suspend fun pushRoutes(items: List<RouteBlob>): Int {
        if (items.isEmpty()) return 0
        val res = http.post("$baseUrl/api/routes") {
            auth()
            contentType(ContentType.Application.Json)
            setBody(BakiJson.encodeToString(RoutesBody.serializer(), RoutesBody(items)))
        }
        checkStatus(res.status, "Route upload")
        return items.size
    }

    /** Traces recorded since [since] (a yyyy-MM-dd date). */
    suspend fun pullRoutes(since: String): List<RouteBlob> = pullRoutesDelta(since, updatedAfterMs = 0L).orEmpty()

    private val routeEtags = HashMap<String, String>()

    fun clearEtags() {
        etag = null
        routesEtag = null
        routeEtags.clear()
    }

    /**
     * Incremental traces pull using per-`since` `If-None-Match` and optional `updatedAfter` timestamp cursor.
     * Returns `null` on `304 Not Modified` (nothing changed since last pull).
     */
    suspend fun pullRoutesDelta(since: String, updatedAfterMs: Long = 0L): List<RouteBlob>? {
        val qs = buildString {
            append("since=").append(since)
            if (updatedAfterMs > 0L) append("&updatedAfter=").append(updatedAfterMs)
        }
        val key = if (updatedAfterMs > 0L) "$since@$updatedAfterMs" else since
        val res = http.get("$baseUrl/api/routes?$qs") {
            auth()
            routeEtags[key]?.let { header(HttpHeaders.IfNoneMatch, it) }
        }
        if (res.status == HttpStatusCode.NotModified) return null
        checkStatus(res.status, "Route pull")
        res.headers[HttpHeaders.ETag]?.let { routeEtags[key] = it }
        return BakiJson.decodeFromString<RoutesResponse>(res.bodyAsText()).items
    }

    /** Emits once per server-side change. Reconnects by the caller's restart policy. */
    fun events(): Flow<String> = flow {
        http.sse("$baseUrl/api/events", request = { auth() }) {
            incoming.collect { event ->
                event.data?.let { emit(it) }
            }
        }
    }
}
