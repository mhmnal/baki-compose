package app.baki

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.util.prefs.Preferences

/** Remembers where the window was, like a desktop app should. */
private val prefs = Preferences.userRoot().node("app/scheme/window")

private var instanceLock: java.nio.channels.FileLock? = null
private var instanceChannel: java.nio.channels.FileChannel? = null

/** Two instances overlap and produce hard window edges over each other; only one may run. */
private fun acquireSingleInstance(): Boolean {
    val dir = java.io.File(System.getProperty("user.home"), ".local/share/baki")
    dir.mkdirs()
    val channel = java.nio.channels.FileChannel.open(
        java.io.File(dir, "instance.lock").toPath(),
        java.nio.file.StandardOpenOption.CREATE,
        java.nio.file.StandardOpenOption.WRITE,
    )
    val lock = try { channel.tryLock() } catch (e: Exception) { null }
    if (lock == null) { channel.close(); return false }
    instanceChannel = channel
    instanceLock = lock
    return true
}

private fun previewRequested(args: Array<String>): Boolean =
    args.contains("--phone-preview") || System.getenv("BAKI_SHELL") == "phone"

/** Copy the live encrypted store into a separate preview home; never write the real ledger. */
private fun preparePreviewHome() {
    val realHome = System.getProperty("user.home") ?: "."
    val real = java.io.File(realHome, ".local/share/baki")
    val previewHome = java.io.File(realHome, ".baki-preview-home").apply { mkdirs() }
    val preview = java.io.File(previewHome, ".local/share/baki").apply { mkdirs() }
    val reset = System.getenv("BAKI_PREVIEW_RESET") == "1"
    val synthetic = System.getenv("BAKI_PREVIEW_SCENARIO")?.lowercase() != "real"
    if (synthetic) {
        // A preview is a sandbox. Give it a fresh synthetic history and never copy the live SQLite.
        val key = java.io.File(real, ".key")
        if (key.exists()) runCatching { key.copyTo(java.io.File(preview, ".key"), overwrite = false) }
        listOf("store.json", "store.json.bak", "baki.db", "baki.db-wal", "baki.db-shm", "live.json").forEach {
            java.io.File(preview, it).delete()
        }
        System.setProperty("user.home", previewHome.absolutePath)
        val seed = System.getenv("BAKI_PREVIEW_SEED")?.toLongOrNull() ?: System.currentTimeMillis()
        saveLocal(PreviewScenario.generate(seed = seed), markDirty = false)
        return
    }
    if (reset || !java.io.File(preview, "store.json").exists()) {
        listOf(".key", "store.json", "store.json.bak", "routes.json", "live.json").forEach { name ->
            val from = java.io.File(real, name)
            if (from.exists()) runCatching { from.copyTo(java.io.File(preview, name), overwrite = true) }
        }
    }
    if (!java.io.File(preview, ".key").exists()) {
        val key = java.io.File(real, ".key")
        if (key.exists()) runCatching { key.copyTo(java.io.File(preview, ".key"), overwrite = false) }
    }
    System.setProperty("user.home", previewHome.absolutePath)
}

fun main(args: Array<String>) {
    val preview = previewRequested(args)
    if (preview) preparePreviewHome()
    // The preview is a development surface: it may open beside the Desk and must not be
    // blocked by a stale preview window holding the single-instance lock.
    if (!preview && !acquireSingleInstance()) {
        println("Baki is already running")
        return
    }
    application {
    // A previous 1440×920 default is larger than a 1440×900 desktop and clips the right edge.
    // Clamp remembered size and position to the usable screen before creating the window.
    val screen = java.awt.Toolkit.getDefaultToolkit().screenSize
    val savedW = prefs.getInt("w", 1280).coerceIn(1080, (screen.width - 80).coerceAtLeast(1080))
    val savedH = prefs.getInt("h", 820).coerceIn(700, (screen.height - 100).coerceAtLeast(700))
    // XWayland can report a larger virtual screen than the visible desktop. Only reuse a saved
    // position if it still intersects a real display; otherwise clamp it into the primary one.
    val bounds = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { device ->
        val b = device.defaultConfiguration.bounds
        ScreenBounds(b.x, b.y, b.width, b.height)
    }
    val savedX = prefs.getInt("x", Int.MIN_VALUE)
    val savedY = prefs.getInt("y", Int.MIN_VALUE)
    val restored = if (savedX != Int.MIN_VALUE && savedY != Int.MIN_VALUE) {
        clampWindowPosition(savedX, savedY, savedW, savedH, bounds)
    } else null

    val state = rememberWindowState(
        size = DpSize(savedW.dp, savedH.dp),
        position = if (restored != null) {
            WindowPosition.Absolute(restored.first.dp, restored.second.dp)
        } else {
            WindowPosition.Absolute(80.dp, 40.dp)
        },
    )

    if (preview) {
        val phoneState = rememberWindowState(
            size = DpSize(390.dp, 844.dp),
            position = WindowPosition.Absolute(80.dp, 40.dp),
        )
        val controlsState = rememberWindowState(
            size = DpSize(310.dp, 760.dp),
            position = WindowPosition.Absolute(500.dp, 60.dp),
        )
        val previewRepo = remember {
            BakiRepo(
                ClientConfig(
                    serverUrl = "",
                    allowWrites = true,
                    storageEngine = "json",
                    themeMode = "dark",
                ),
            )
        }
        PhonePreview.active = true
        Window(
            onCloseRequest = { PhonePreview.active = false; exitApplication() },
            title = "Baki — phone preview",
            state = phoneState,
            resizable = false,
        ) {
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(250)
                window.isAlwaysOnTop = true
                window.toFront()
                window.requestFocus()
            }
            PhonePreviewPhone(previewRepo)
        }
        Window(
            onCloseRequest = { PhonePreview.active = false; exitApplication() },
            title = "Baki — phone controls",
            state = controlsState,
        ) {
            PhonePreviewControls(previewRepo)
        }
    } else {
        Window(
            onCloseRequest = {
                prefs.putInt("w", state.size.width.value.toInt())
                prefs.putInt("h", state.size.height.value.toInt())
                prefs.putInt("x", state.position.x.value.toInt())
                prefs.putInt("y", state.position.y.value.toInt())
                exitApplication()
            },
            title = "Baki — shift logbook",
            state = state,
        ) {
            window.minimumSize = java.awt.Dimension(1080, 700)
            PhonePreview.desktopView = System.getenv("BAKI_VIEW")?.takeIf { it.isNotBlank() }
            LaunchedEffect(Unit) {
                if (System.getenv("BAKI_AUTO_PREVIEW") == "1") {
                    PlatformEffects.openPhonePreview()
                }
            }
            App()
        }
    }
}
}
