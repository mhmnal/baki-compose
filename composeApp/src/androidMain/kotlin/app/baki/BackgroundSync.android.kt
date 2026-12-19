package app.baki

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val WIFI_FLUSH_JOB_ID = 4387
private const val TAG = "BakiWifiSync"

actual object BackgroundSync {
    actual fun scheduleWifiFlush() {
        val ctx = AppCtx.ctx ?: return
        runCatching {
            val scheduler = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (scheduler.getPendingJob(WIFI_FLUSH_JOB_ID) != null) return
            val info = JobInfo.Builder(
                WIFI_FLUSH_JOB_ID,
                ComponentName(ctx, BakiSyncJobService::class.java),
            )
                // Unmetered Wi-Fi with internet only — ignores cellular, metered hotspots,
                // and Wireless Android Auto's non-internet P2P Wi-Fi link.
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setMinimumLatency(3_000L)
                .setBackoffCriteria(60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
            scheduler.schedule(info)
        }
    }

    actual fun cancelWifiFlush() {
        val ctx = AppCtx.ctx ?: return
        runCatching {
            val scheduler = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            scheduler.cancel(WIFI_FLUSH_JOB_ID)
        }
    }
}

/**
 * Wakes when the phone lands on unmetered Wi-Fi with queued local edits, auto-heals the LAN IP
 * if DHCP moved the laptop, flushes the outbox + pulls latest, refreshes widgets, and goes back
 * to sleep. Zero external dependencies.
 */
class BakiSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        activeJob?.cancel()
        activeJob = serviceScope.launch {
            var reschedule = false
            try {
                AppCtx.ctx = applicationContext
                LocalStore.attach(filesDir)
                val live = ActiveRepoHolder.current
                if (live != null) {
                    live.sync(showProgress = false)
                    reschedule = live.pendingPush && live.config.allowWrites
                } else {
                    val cfg = loadConfig()
                    if (cfg.allowWrites && cfg.pendingPush && cfg.serverUrl.isNotBlank()) {
                        val headless = BakiRepo(initial = cfg)
                        try {
                            headless.sync(showProgress = false)
                            reschedule = headless.pendingPush
                        } finally {
                            headless.close()
                        }
                    }
                }
                if (!reschedule) {
                    runCatching { PlatformEffects.dataChanged() }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Background Wi-Fi sync failed: ${e.message}")
                reschedule = true
            } finally {
                if (stoppedJobId != params.jobId) {
                    jobFinished(params, reschedule)
                }
            }
        }
        return true
    }

    @Volatile
    private var stoppedJobId: Int = -1

    override fun onStopJob(params: JobParameters): Boolean {
        stoppedJobId = params.jobId
        activeJob?.cancel()
        activeJob = null
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
