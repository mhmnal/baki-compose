package app.baki

import android.Manifest
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.os.Build
import java.lang.ref.WeakReference
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat

private const val ACTION_QUICK_ADD = "app.baki.QUICK_ADD"

class MainActivity : ComponentActivity() {

    companion object {
        private var current: WeakReference<MainActivity>? = null

        /** Called when a live shift starts; the foreground-service notification needs this on 13+. */
        fun requestLiveNotificationPermission() {
            current?.get()?.requestNotificationPermission()
        }

        /** Ask for media access so Atmosphere can read the current wallpaper once. */
        fun requestAtmosphereAccess() {
            current?.get()?.requestAtmospherePermission()
        }
    }

    private var notificationRequested = false
    private var lastPaletteFingerprint = 0
    private val askAtmosphere = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        app.baki.AtmosphereRefresh.version++
        if (grants.values.any { !it }) PlatformEffects.notice("Wallpaper access denied — using a color wash")
    }
    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                val live = runCatching { loadLive() }.getOrNull()
                if (live != null) LiveShiftService.update(this, live.start, liveTotalCents(live))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        current = WeakReference(this)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                val animScale = runCatching {
                    android.provider.Settings.Global.getFloat(
                        contentResolver,
                        android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                        1f,
                    )
                }.getOrDefault(1f)
                if (animScale == 0f) {
                    splashView.remove()
                } else {
                    splashView.animate()
                        .alpha(0f)
                        .scaleX(1.06f)
                        .scaleY(1.06f)
                        .setDuration(180L)
                        .setInterpolator(android.view.animation.DecelerateInterpolator())
                        .withEndAction { splashView.remove() }
                        .start()
                }
            }
        }
        AppCtx.ctx = applicationContext
        lastPaletteFingerprint = paletteFingerprint()
        LocalStore.attach(filesDir)
        // Start opening the encrypted ledger immediately on Dispatchers.Default in parallel with
        // Compose view inflation to shave cold-start latency off frame 1.
        RepoPreloader.warmUp()
        // Sync hardware live-wallpaper frost before frame 0: if Atmosphere is off, High Contrast is on,
        // or Battery Saver/Accessibility disabled cross-window blur, swap immediately to an opaque
        // background so raw unblurred wallpaper can never flash or leak through.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val cfg = loadConfig()
                val wm = getSystemService(android.view.WindowManager::class.java)
                val darkNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val isDark = when (cfg.themeMode) {
                    "light" -> false
                    "dark" -> true
                    else -> darkNight
                }
                val wantFrost = cfg.atmosphere && !cfg.highContrast && wm?.isCrossWindowBlurEnabled == true
                val blurPx = (36f * resources.displayMetrics.density).toInt().coerceIn(56, 128)
                val baseRgb = runCatching {
                    resources.getColor(
                        if (isDark) android.R.color.system_accent1_900 else android.R.color.system_accent1_50,
                        theme,
                    )
                }.getOrDefault(if (isDark) 0xFF141214.toInt() else 0xFFF0EDE5.toInt())
                val frostAlpha = if (isDark) 0x8A else 0x99
                val frostTint = (frostAlpha shl 24) or (baseRgb and 0x00FFFFFF)
                val opaqueFallback = (0xFF shl 24) or (baseRgb and 0x00FFFFFF)
                applyHardwareWallpaperFrost(
                    window = window,
                    enabled = wantFrost,
                    blurPx = blurPx,
                    frostedTintArgb = frostTint,
                    opaqueFallbackArgb = opaqueFallback,
                )
            }
        }
        seedVerifyStatements()
        // Defer ShortcutManager IPC off the cold-start critical path so frame 1 stays unblocked.
        window.decorView.postDelayed({
            if (!isFinishing && !isDestroyed) runCatching { installShortcuts() }
        }, 1500L)
        if (savedInstanceState == null) {
            val hadAction = intent?.action != Intent.ACTION_MAIN ||
                intent?.hasExtra("scheme.action") == true ||
                intent?.hasExtra("baki.type") == true
            drainIntent(intent)
            if (hadAction) {
                setIntent(
                    Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_LAUNCHER)
                        component = intent?.component
                    },
                )
            }
        }
        if (isFinishing) return
        askLocationPermission()

        setContent {
            App()
        }
        // Hold the native Android 12+ dynamic splash until the encrypted ledger finishes opening
        // (with a 1.5 s safety cap) so there is zero intermediate loading-screen flash.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AppStartupState.ready) {
            val contentView = findViewById<android.view.View>(android.R.id.content)
            val bootStartMs = android.os.SystemClock.uptimeMillis()
            contentView?.viewTreeObserver?.addOnPreDrawListener(
                object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        val ready = AppStartupState.ready ||
                            (android.os.SystemClock.uptimeMillis() - bootStartMs >= 1_500L)
                        if (ready) {
                            contentView.viewTreeObserver.removeOnPreDrawListener(this)
                            return true
                        }
                        return false
                    }
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val next = paletteFingerprint()
        if (lastPaletteFingerprint != 0 && next != lastPaletteFingerprint) {
            AtmosphereRefresh.version++
            installShortcuts()
        }
        lastPaletteFingerprint = next
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AtmosphereRefresh.version++
    }

    private fun paletteFingerprint(): Int {
        val ids = listOf(
            android.R.color.system_accent1_500,
            android.R.color.system_accent2_500,
            android.R.color.system_accent3_500,
            android.R.color.system_neutral1_500,
            android.R.color.system_neutral2_500,
        )
        var hash = 17
        for (id in ids) {
            val color = runCatching { resources.getColor(id, theme) }.getOrDefault(0)
            hash = 31 * hash + color
        }
        return hash
    }

    private fun requestAtmospherePermission() {
        val missing = if (Build.VERSION.SDK_INT >= 33) {
            // Android 14+ blocks WallpaperManager.getDrawable() for regular apps; avoid requesting
            // READ_EXTERNAL_STORAGE (always denied on API 33+) so Atmosphere degrades cleanly.
            if (Build.VERSION.SDK_INT >= 34) {
                app.baki.AtmosphereRefresh.version++
                return
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) != PackageManager.PERMISSION_GRANTED) {
                listOf(Manifest.permission.READ_MEDIA_IMAGES)
            } else emptyList()
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            } else emptyList()
        }
        if (missing.isEmpty()) app.baki.AtmosphereRefresh.version++
        else askAtmosphere.launch(missing.toTypedArray())
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        drainIntent(intent)
    }

    /** Notification actions arrive as "payout" / "end"; the UI picks them up. */
    private fun drainIntent(intent: Intent?) {
        // A shortcut or notification can open the one capture path without navigating the app first.
        if (intent?.action == Intent.ACTION_VIEW && intent.data?.scheme.equals("baki", ignoreCase = true)) {
            val payload = parsePairingUri(intent.data.toString())
            if (payload != null) {
                PendingPairing.deliver(payload)
            } else {
                PlatformEffects.notice("That pairing QR could not be read")
            }
            return
        }
        if (intent?.action == ACTION_QUICK_ADD) {
            QuickCaptureRequest.open(
                QuickAddRequest(
                    type = intent.getStringExtra("baki.type") ?: "expense",
                    category = intent.getStringExtra("baki.category"),
                    source = intent.getStringExtra("baki.source") ?: "shortcut",
                ),
            )
            return
        }
        val act = intent?.getStringExtra("scheme.action")
        android.util.Log.i("BakiLive", "drainIntent: $act (intent=${intent?.action})")
        if (act == "quick_add") {
            QuickCaptureRequest.open(QuickAddRequest(source = "notification"))
        } else {
            act?.let { BakiIntents.deliver(it) }
        }
        readStatement(intent)
    }

    /** Long-press the launcher icon: fast shift start and quick capture paths. */
    private fun installShortcuts() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        runCatching {
            val manager = getSystemService(ShortcutManager::class.java) ?: return
            fun quick(id: String, label: String, category: String?, iconRes: Int): ShortcutInfo {
                val intent = Intent(this, MainActivity::class.java).apply {
                    action = ACTION_QUICK_ADD
                    putExtra("baki.type", "expense")
                    category?.let { putExtra("baki.category", it) }
                    putExtra("baki.source", "shortcut")
                }
                return ShortcutInfo.Builder(this, id)
                    .setShortLabel(label)
                    .setLongLabel(if (category != null) "Add $label" else "Add expense")
                    .setIcon(Icon.createWithResource(this, iconRes))
                    .setIntent(intent)
                    .build()
            }
            val startShift = ShortcutInfo.Builder(this, "start_shift")
                .setShortLabel("Start shift")
                .setLongLabel("Start live shift")
                .setIcon(Icon.createWithResource(this, R.drawable.ic_shortcut_shift))
                .setIntent(
                    Intent(this, MainActivity::class.java).apply {
                        action = "start_shift"
                        putExtra("scheme.action", "start_shift")
                    },
                )
                .build()
            manager.dynamicShortcuts = listOf(
                startShift,
                quick("quick_fuel", "Fuel", "fuel", R.drawable.ic_shortcut_fuel),
                quick("quick_expense", "Expense", null, R.drawable.ic_shortcut_expense),
            )
        }
    }

    /** A PDF shared from another app becomes a statement import. */
    private fun readStatement(intent: Intent?) {
        if (intent == null) return
        val uri = when (intent.action) {
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
            } else {
                @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            Intent.ACTION_VIEW -> intent.data
            else -> null
        } ?: return
        val mime = intent.type ?: runCatching { contentResolver.getType(uri) }.getOrNull()
        // some providers hand PDFs over as octet-stream; accept the plausible types and sniff below
        if (mime != null && mime != "application/pdf" && mime != "application/octet-stream") return
        Thread {
            val bytes = runCatching {
                contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    var total = 0
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > 25 * 1024 * 1024) return@runCatching null
                        out.write(buffer, 0, n)
                    }
                    out.toByteArray()
                }
            }.getOrNull()
            if (bytes == null) return@Thread
            if (!looksLikePdf(bytes)) {
                runOnUiThread { PlatformEffects.notice("That file doesn't look like a PDF.") }
                return@Thread
            }
            runOnUiThread { SharedStatement.pending = bytes }
        }.start()
    }

    private val askLocation =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { /* optional */ }

    /** Test-only restore fixture for the isolated .verify package; never present in the normal app. */
    private fun seedVerifyStatements() {
        if (packageName.endsWith(".verify").not()) return
        val fixture = getExternalFilesDir(null)?.resolve("baki-restore-test.json") ?: java.io.File("/sdcard/Download/baki-restore-test.json")
        if (!fixture.exists()) return
        runCatching {
            val bundle = BakiJson.decodeFromString<BakiBackupBundle>(fixture.readText())
            saveLocal(bundle.store)
        }
    }

    /** Requested from the live-shift start path, not at launch. */
    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || notificationRequested) return
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) return
        notificationRequested = true
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun askLocationPermission() {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine) askLocation.launch(
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        )
    }

}
