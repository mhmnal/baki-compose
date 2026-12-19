package app.baki

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Distance from location fixes.
 *
 * Prefers the **fused** provider (GPS + Wi-Fi + cell + sensors, smoothed by Play Services) because
 * raw GPS alone loses fixes in a city: every rejected fix becomes one long straight line across the
 * streets you actually drove. Falls back to LocationManager where Play Services is absent.
 *
 * Sampling is deliberately dense (≈1–2 s, no distance filter) since the phone is charging in the
 * car; the filters below do the noise rejection instead.
 */
object DistanceTracker {

    private const val MAX_ACCURACY_M = 65f      // was 40: rejecting city fixes cost more than noise
    private const val MIN_MOVE_M = 3f           // below this it is jitter, not travel
    private const val MAX_SPEED_MPS = 55.0      // ~198 km/h: anything faster is a teleport

    private var fused: Any? = null
    private var callback: Any? = null
    private var manager: LocationManager? = null
    private var listener: LocationListener? = null
    private var last: Location? = null
    private var metres: Double = 0.0
    private var lastPersistMs: Long = 0
    private var fixCount: Int = 0
    private var rejectedCount: Int = 0
    private var lastFixAt: Long = 0
    private var startedAtMs: Long = 0
    private var rejectsInARow: Int = 0
    private var gpsThread: android.os.HandlerThread? = null
    private var watchdog: android.os.Handler? = null
    private var watchdogTask: Runnable? = null

    // ---- route capture -------------------------------------------------------
    // Points are buffered and written in batches: each write is a JSON encode + AES-GCM + fsync,
    // so writing per fix would be pathological for the battery.
    private val routeBuffer = ArrayList<RoutePoint>(64)
    private var lastFlushAt = 0L
    private val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private const val BATCH_POINTS = 20
    private const val BATCH_MS = 30_000L

    /** Fixes recorded since the last flush, for the shift that is ending. */
    fun drainBuffer(): List<RoutePoint> = synchronized(routeBuffer) {
        if (routeBuffer.isEmpty()) return emptyList()
        val copy = routeBuffer.toList()
        routeBuffer.clear()
        copy
    }

    private var providerName: String = "—"
    private var lastPersistedKm: Double = -1.0
    private var trackedLiveId: String? = null

    fun fixCountPublic() = fixCount
    fun rejectedPublic() = rejectedCount
    fun lastFixPublic() = lastFixAt
    fun kmPublic() = metres / 1000.0
    fun providerPublic() = providerName

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @Synchronized
    fun start(ctx: Context, unused: DistanceCallback? = null) {
        if (!hasPermission(ctx)) return
        val live = loadLive()
        if (gpsThread?.isAlive == true && trackedLiveId != null && trackedLiveId == live?.id) {
            // Already tracking this shift: don't tear down fused GPS or drop sub-25m distance.
            return
        }
        stop()

        // resume after a service restart instead of starting from zero
        trackedLiveId = live?.id
        metres = (live?.km ?: 0.0) * 1000.0
        last = null
        startedAtMs = System.currentTimeMillis()
        lastFixAt = 0L
        lastPersistMs = 0L
        lastPersistedKm = live?.km ?: -1.0
        fixCount = 0
        rejectedCount = 0
        rejectsInARow = 0
        lastFlushAt = 0L

        val thread = android.os.HandlerThread("baki-gps").apply { start() }
        gpsThread = thread
        val bgLooper = thread.looper

        val started = runCatching {
            val client = LocationServices.getFusedLocationProviderClient(ctx)
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000L)
                .setMinUpdateIntervalMillis(1_000L)
                .setMinUpdateDistanceMeters(0f)
                .setWaitForAccurateLocation(false)
                .build()
            val cb = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.locations.forEach { accept(it) }
                }
            }
            client.requestLocationUpdates(request, cb, bgLooper)
            fused = client
            callback = cb
            providerName = "fused"
            true
        }.getOrDefault(false)

        if (!started) startLegacy(ctx, bgLooper)
        WatchdogContext.ctx = ctx.applicationContext
        startWatchdog(bgLooper)
    }

    private fun startLegacy(ctx: Context, looper: Looper) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        manager = lm
        val l = object : LocationListener {
            override fun onLocationChanged(loc: Location) = accept(loc)
            @Deprecated("required by the interface")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        listener = l
        val provider = when {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return
        }
        providerName = if (provider == LocationManager.GPS_PROVIDER) "gps" else "network"
        runCatching { lm.requestLocationUpdates(provider, 1_000L, 0f, l, looper) }
    }

    private fun startWatchdog(looper: Looper) {
        stopWatchdog()
        val handler = android.os.Handler(looper)
        val task = object : Runnable {
            override fun run() {
                val live = runCatching { loadLive() }.getOrNull()
                if (live == null) { stopWatchdog(); return }
                val reference = if (lastFixAt > 0L) lastFixAt else startedAtMs
                val silentFor = System.currentTimeMillis() - reference
                if (reference > 0L && silentFor > 90_000) {
                    // the fused request was dropped (doze, provider churn, basement start): restart it
                    val metresBefore = metres
                    stop()
                    start(WatchdogContext.ctx ?: return)
                    metres = metresBefore
                    lastFixAt = System.currentTimeMillis()   // back off: try again in 90s, not 30s
                    return
                }
                handler.postDelayed(this, 30_000)
            }
        }
        watchdog = handler
        watchdogTask = task
        handler.postDelayed(task, 30_000)
    }

    private fun stopWatchdog() {
        watchdogTask?.let { watchdog?.removeCallbacks(it) }
        watchdogTask = null
        watchdog = null
    }

    @Synchronized
    fun stop() {
        trackedLiveId = null
        stopWatchdog()
        // A service restart or process teardown can happen between the 20-point / 30-second
        // batches. Flush those fixes onto the current live route before dropping the provider.
        flushRouteBuffer()
        (fused as? com.google.android.gms.location.FusedLocationProviderClient)?.let {
            (callback as? LocationCallback)?.let { cb -> runCatching { it.removeLocationUpdates(cb) } }
        }
        fused = null; callback = null
        val lm = manager
        val l = listener
        if (lm != null && l != null) runCatching { lm.removeUpdates(l) }
        manager = null; listener = null
        gpsThread?.quitSafely()
        gpsThread = null
    }

    private fun flushRouteBuffer() {
        val live = runCatching { loadLive() }.getOrNull() ?: return
        val batch = drainBuffer()
        if (batch.isEmpty()) return
        writeScope.launch { RouteStore.append(live.id, startDate(live.start), batch) }
    }

    private fun accept(loc: Location) {
        fixCount++
        lastFixAt = System.currentTimeMillis()
        // Never count distance or record personal routes while on break (paused).
        val live = loadLive() ?: return
        if (isPaused(live)) {
            last = null
            rejectsInARow = 0
            return
        }
        if (loc.accuracy > MAX_ACCURACY_M) {
            rejectedCount++
            // after a run of poor fixes the anchor is stale: a good fix would look like a teleport.
            // Re-anchor without counting distance so tracking can resume.
            if (++rejectsInARow >= 3) { last = loc; rejectsInARow = 0 }
            return
        }
        val prev = last
        if (prev == null) { last = loc; rejectsInARow = 0; return }

        val step = distanceMetres(prev, loc)
        val seconds = (loc.time - prev.time) / 1000.0
        if (seconds <= 0.0) return
        if (step / seconds > MAX_SPEED_MPS) {
            rejectedCount++
            // a tunnel or a dead zone leaves the anchor far behind; re-anchor instead of rejecting
            // every subsequent fix for the rest of the shift
            if (++rejectsInARow >= 2) { last = loc; rejectsInARow = 0 }
            return
        }
        rejectsInARow = 0

        // Count travel with the speed-assisted rule, and always move the anchor forward: a stale
        // anchor turned slow traffic into nothing and made the next jump double-counted.
        val travelled = travelMetres(
            stepMeters = step.toDouble(),
            seconds = seconds,
            accuracyMeters = loc.accuracy.toDouble(),
            speedMps = loc.speed.toDouble(),
            hasSpeed = loc.hasSpeed(),
            // API 26+: how good the Doppler speed is; NaN when the fix has no estimate
            speedAccuracyMps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && loc.hasSpeedAccuracy()) {
                loc.speedAccuracyMetersPerSecond.toDouble()
            } else {
                Double.NaN
            },
        )
        metres += travelled
        last = loc

        // capture the path for this shift (2 s cadence is a deliberate choice: the phone is charging)
        if (live.id.isNotBlank()) {
            val shouldFlush = synchronized(routeBuffer) {
                routeBuffer.add(
                    RoutePoint(
                        lat = loc.latitude,
                        lon = loc.longitude,
                        t = loc.time,
                        speed = loc.speed.toDouble(),
                    ),
                )
                val nowMs = System.currentTimeMillis()
                if (routeBuffer.size >= BATCH_POINTS || nowMs - lastFlushAt >= BATCH_MS) {
                    lastFlushAt = nowMs
                    true
                } else false
            }
            if (shouldFlush) {
                val batch = drainBuffer()
                if (batch.isNotEmpty()) {
                    writeScope.launch { RouteStore.append(live.id, startDate(live.start), batch) }
                }
            }
        }

        val km = metres / 1000.0
        val now = System.currentTimeMillis()
        val farEnough = abs(km - lastPersistedKm) >= 0.025
        if (farEnough && now - lastPersistMs >= 3_000) {
            lastPersistMs = now
            lastPersistedKm = km
            val expectedId = live.id
            updateLive { cur ->
                if (cur == null || cur.id != expectedId) cur else cur.copy(km = km)
            }
        }
    }

    private fun distanceMetres(a: Location, b: Location): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val la1 = Math.toRadians(a.latitude)
        val la2 = Math.toRadians(b.latitude)
        val h = (sin(dLat / 2) * sin(dLat / 2) + cos(la1) * cos(la2) * sin(dLon / 2) * sin(dLon / 2)).coerceIn(0.0, 1.0)
        return 2 * r * atan2(sqrt(h), sqrt(1 - h))
    }
}

fun interface DistanceCallback { fun onDistance(km: Double) }


/** Read by the diagnostics card in More. */
actual fun trackerInfo(): TrackerInfo = TrackerInfo(
    fixes = DistanceTracker.fixCountPublic(),
    rejected = DistanceTracker.rejectedPublic(),
    lastFixAt = DistanceTracker.lastFixPublic(),
    km = DistanceTracker.kmPublic(),
    provider = DistanceTracker.providerPublic(),
)
