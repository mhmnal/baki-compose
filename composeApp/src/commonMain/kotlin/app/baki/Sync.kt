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

/** One sealed trace on its way to the desk. The server treats [blob] as opaque text. */
@Serializable
data class RouteBlob(val shiftId: String, val date: String, val blob: String)

@Serializable
private data class RoutesBody(val items: List<RouteBlob>)

@Serializable
private data class RoutesResponse(val ok: Boolean = true, val items: List<RouteBlob> = emptyList())

/**
 * The same tracker server the web app talks to, so both clients share one dataset.
 * `events()` is the live channel: the server broadcasts a change after any write.
 */
class TrackerClient(
    var baseUrl: String,
    var token: String = "",
    private val http: HttpClient = defaultClient(),
) {

    private fun HttpRequestBuilder.auth() {
        if (token.isNotBlank()) header("X-Baki-Token", token)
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

    /** Public unauthenticated reachability check used during discovery and health verification. */
    suspend fun ping(): Boolean = runCatching {
        val res = http.get("$baseUrl/api/ping")
        res.status.value in 200..299
    }.getOrDefault(false)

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
        return env.data ?: throw IllegalStateException("server returned no data")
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
            setBody(BakiJson.encodeToString(PushBody.serializer(), PushBody(store, deletedIds, undeleteIds)))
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
    suspend fun pullRoutes(since: String): List<RouteBlob> {
        val res = http.get("$baseUrl/api/routes?since=$since") { auth() }
        if (res.status != HttpStatusCode.OK) return emptyList()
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
