package app.baki

import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test

/**
 * Renders both app shells offscreen, in every theme mode, so the design can be inspected
 * without a device, an emulator, or an X screen grab.
 *
 * The desktop and Android targets compose the same `commonMain` code, so this is the real UI:
 * [PhonePreview] only forces which shell composes, and the repo's `themeMode` picks the palette.
 *
 * Run: gradle :composeApp:desktopTest --tests app.baki.PhoneShot
 * Output: composeApp/build/preview/<mode>/phone/<tab>.png and .../<mode>/desk/<view>.png
 */
class PhoneShot {

    private val phoneTabs = listOf(
        0 to "overview",
        1 to "summary",
        2 to "plan",
        3 to "activity",
        4 to "more",
    )

    private val desktopViews = listOf(
        "overview", "command", "entries", "shifts", "routes",
        "compare", "year", "audit", "settings",
    )

    private data class PreviewMode(
        val name: String,
        val theme: String,
        val dynamic: Boolean,
        val highContrast: Boolean = false,
        val atmosphere: Boolean = false,
    )

    private val modes = listOf(
        PreviewMode("dark", "dark", false),
        PreviewMode("light", "light", false),
        PreviewMode("dynamic-dark", "dark", true),
        PreviewMode("dynamic-light", "light", true),
        PreviewMode("dynamic-dark-hc", "dark", true, true),
        PreviewMode("dynamic-light-hc", "light", true, true),
        PreviewMode("atmo-dark", "dark", false, atmosphere = true),
        PreviewMode("atmo-light", "light", false, atmosphere = true),
        PreviewMode("atmo-dynamic-dark", "dark", true, atmosphere = true),
        PreviewMode("atmo-dynamic-light", "light", true, atmosphere = true),
    )

    @Test
    fun renderAll() = runBlocking {
        // The test JVM's user.home is a shared temp dir; reset the fixture store so reruns do not
        // accumulate shifts and expenses. The Keystore/key file stays put.
        resetPreviewStore()
        // seed once; every mode reloads the same persisted store
        seed(
            BakiRepo(
                ClientConfig(storageEngine = "json", 
                    serverUrl = "http://127.0.0.1:1",
                    allowWrites = true,
                    themeMode = "dark",
                ),
            ),
        )

        val modeFilter = System.getProperty("baki.preview.modes").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val screenFilter = System.getProperty("baki.preview.screens").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val shellFilter = System.getProperty("baki.preview.shells").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val extraModes = listOf(
            PreviewMode("dark-hc", "dark", false, highContrast = true),
            PreviewMode("light-hc", "light", false, highContrast = true),
        )
        val activeModes = if (modeFilter.isEmpty()) modes else (modes + extraModes).filter { it.name in modeFilter }
        val activePhone = if (screenFilter.isEmpty()) phoneTabs else phoneTabs.filter { it.second in screenFilter }
        val activeDesk = if (screenFilter.isEmpty()) desktopViews else desktopViews.filter { it in screenFilter }
        val wantPhone = shellFilter.isEmpty() || "phone" in shellFilter
        val wantPhoneXl = shellFilter.isEmpty() || "phone-xl" in shellFilter
        val wantDesk = shellFilter.isEmpty() || "desk" in shellFilter

        val root = File("build/preview")
        for (mode in activeModes) {
            // a fixture server that refuses immediately: rendering must not depend on a network.
            // reducedMotion = true matches GoldenScreensTest so animations settle deterministically.
            val repo = BakiRepo(
                ClientConfig(
                    storageEngine = "json",
                    serverUrl = "http://127.0.0.1:1",
                    allowWrites = true,
                    themeMode = mode.theme,
                    dynamicColor = mode.dynamic,
                    highContrast = mode.highContrast,
                    atmosphere = mode.atmosphere,
                    reducedMotion = true,
                ),
            )
            val scheme = if (mode.dynamic) dynamicPreviewScheme(dark = mode.theme == "dark") else null
            val content: @Composable () -> Unit = {
                CompositionLocalProvider(LocalBakiDynamicSchemeOverride provides scheme) {
                    App(repo)
                }
            }
            val phoneDir = File(root, "${mode.name}/phone").apply { mkdirs() }
            val phoneXlDir = File(root, "${mode.name}/phone-xl").apply { mkdirs() }
            val deskDir = File(root, "${mode.name}/desk").apply { mkdirs() }

            if (wantPhone) {
                // phone: 390x844 dp at 2x = 780x1688 px
                PhonePreview.active = true
                for ((index, name) in activePhone) {
                    PhonePreview.initialTab = index
                    ActionFeedback.clear()
                    render(File(phoneDir, "$name.png"), 780, 1688, 2f, content = content)
                }
                if (screenFilter.isEmpty() || "menu" in screenFilter) {
                    PhonePreview.menuOpen = true
                    PhonePreview.initialTab = 0
                    ActionFeedback.clear()
                    render(File(phoneDir, "menu.png"), 780, 1688, 2f, content = content)
                    PhonePreview.menuOpen = false
                }
                if (screenFilter.isEmpty() || "narrow" in screenFilter) {
                    PhonePreview.initialTab = 0
                    ActionFeedback.clear()
                    render(File(phoneDir, "narrow.png"), 720, 1560, 2f, content = content)
                }
                if (screenFilter.isEmpty() || "live" in screenFilter) {
                    val liveStart = nowMillis() - 2 * 60 * 60 * 1000L
                    render(File(phoneDir, "live.png"), 780, 1688, 2f) {
                        CompositionLocalProvider(LocalBakiDynamicSchemeOverride provides scheme) {
                            BakiTheme(
                                mode = mode.theme,
                                dynamicColor = mode.dynamic,
                                highContrast = mode.highContrast,
                                reducedMotion = true,
                            ) {
                                Box(
                                    Modifier.fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(16.dp),
                                ) {
                                    LiveCard(
                                        repo = repo,
                                        live = LiveShift(
                                            id = "preview-live",
                                            start = liveStart,
                                            km = 12.4,
                                        ),
                                        onPayout = {},
                                        onPayouts = {},
                                        onQuickLog = {},
                                        onEndShift = {},
                                    )
                                }
                            }
                        }
                    }
                }
                if (screenFilter.isEmpty() || "chrome" in screenFilter) {
                    renderChrome(phoneDir, mode, scheme)
                }
                if ("reserved" in screenFilter) {
                    val sample = PreviewScenario.generate(seed = 42L)
                    val m = todayIso().take(7)
                    val buckets = reservesAndCaps(sample, m)
                    val total = totalReservedSavingsCents(buckets)
                    render(File(phoneDir, "reserved.png"), 780, 1688, 2f) {
                        CompositionLocalProvider(LocalBakiDynamicSchemeOverride provides scheme) {
                            BakiTheme(
                                mode = mode.theme,
                                dynamicColor = mode.dynamic,
                                highContrast = mode.highContrast,
                                reducedMotion = true,
                            ) {
                                Box(
                                    Modifier.fillMaxSize()
                                        .background(MaterialTheme.colorScheme.background)
                                        .padding(16.dp),
                                ) {
                                    InstrumentPlate("Reserved", "RM ${rm(total)}") {
                                        val s = MaterialTheme.colorScheme
                                        Surface(
                                            shape = MaterialTheme.shapes.large,
                                            color = s.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(Space.s),
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        "Deduct from Safe to spend",
                                                        color = s.onSurface,
                                                        style = MaterialTheme.typography.labelLarge,
                                                    )
                                                    Text(
                                                        "Tracking RM ${rm(total)} without reducing Safe to spend",
                                                        color = s.onSurfaceVariant,
                                                        style = MaterialTheme.typography.labelSmall,
                                                    )
                                                }
                                                androidx.compose.material3.Switch(checked = false, onCheckedChange = {})
                                            }
                                        }
                                        Spacer(Modifier.height(Space.s))
                                        UnifiedFundsSection(
                                            accounts = buckets,
                                            store = sample,
                                            onManageReserve = {},
                                            onOpenCategory = {},
                                            onEditCaps = {},
                                            onAddFund = {},
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (wantPhoneXl) {
                // XL type: 1.6× font scale is the point where the law says fixed layouts must reflow.
                PhonePreview.active = true
                for ((index, name) in activePhone) {
                    PhonePreview.initialTab = index
                    ActionFeedback.clear()
                    render(File(phoneXlDir, "$name.png"), 780, 1688, 2f, fontScale = 1.6f, content = content)
                }
            }

            if (wantDesk) {
                // desktop: 1440x900 at 1x, no wallpaper and no other windows in frame
                PhonePreview.active = false
                PhonePreview.initialTab = 0
                for (view in activeDesk) {
                    PhonePreview.desktopView = view
                    ActionFeedback.clear()
                    render(File(deskDir, "$view.png"), 1440, 900, 1f, content = content)
                }
            }
        }

        PhonePreview.active = false
        PhonePreview.initialTab = 0
        PhonePreview.desktopView = null
    }

    /** Closed-week foil, modal sheet and snackbar in the same palette as the app. */
    private fun renderChrome(outDir: File, mode: PreviewMode, scheme: androidx.compose.material3.ColorScheme?) {
        fun themed(block: @Composable () -> Unit): @Composable () -> Unit = {
            CompositionLocalProvider(LocalBakiDynamicSchemeOverride provides scheme) {
                BakiTheme(
                    mode = mode.theme,
                    dynamicColor = mode.dynamic,
                    highContrast = mode.highContrast,
                    reducedMotion = true,
                ) {
                    block()
                }
            }
        }

        render(File(outDir, "chrome-foil.png"), 780, 1688, 2f, content = themed {
            Box(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(Space.l),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Text(
                        "/ FOIL STRIP",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    FoilSecurityStrip("WEEK CLOSED · RECONCILED", "RM 138.76")
                    Spacer(Modifier.height(Space.s))
                    FoilSecurityStrip("WEEK CLOSED · OVERSPENT", "−RM 24.20", mood = BloomMood.NEGATIVE)
                }
            }
        })

        render(File(outDir, "chrome-sheet.png"), 780, 1688, 2f, content = themed {
            Box(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(Space.l),
            ) {
                Text(
                    "/ SHEET PREVIEW\nDynamic container, seam and drag handle.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
                BakiSheet(onDismiss = {}) {
                    Text(
                        "/ QUICK CAPTURE",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontFamily = LocalBakiMono.current,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        "Dynamic sheet",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        "Surface container low · 12 dp top corners · no borders.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = {}) { Text("Save") }
                }
            }
        })

        render(File(outDir, "chrome-snackbar.png"), 780, 1688, 2f, content = themed {
            val host = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                host.showSnackbar(
                    message = "Saved shift · RM 86.30",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Indefinite,
                )
            }
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                BakiSnackbarHost(
                    host,
                    Modifier.align(Alignment.BottomCenter).padding(Space.l),
                )
            }
        })
    }

    /** Composes one frame series and writes the settled image; the scene owns its own disposal. */
    private fun render(
        out: File,
        width: Int,
        height: Int,
        density: Float,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        // ImageComposeScene takes pixels, so width/height are already device pixels
        val scene = ImageComposeScene(width = width, height = height, density = Density(density, fontScale)) {
            content()
        }
        try {
            scene.render()
            var image = scene.render()
            // With reducedMotion = true, animations snap immediately; 8 frames let LaunchedEffects
            // (local RouteStore load, measured dock height, snackbar settle) complete cleanly.
            repeat(8) { frame ->
                image = scene.render((frame + 1) * 50_000_000L)
            }
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("could not encode ${out.name}")
            out.writeBytes(data.bytes)
            println("preview: ${out.absolutePath} (${data.bytes.size} bytes)")
        } finally {
            scene.close()
        }
    }

    /** Remove only the seeded ledger/config files, not the desktop key material. */
    private fun resetPreviewStore() {
        val dir = File(System.getProperty("user.home") ?: ".", ".local/share/baki")
        listOf("store.json", "store.json.bak", "config.json", "config.json.bak", "live.json").forEach {
            File(dir, it).delete()
        }
    }

    /** Two shifts and a few expenses, so the screens show real shapes instead of empty states. */
    private suspend fun seed(repo: BakiRepo) {
        val today = todayIso()
        runCatching {
            repo.addShift(
                date = today, start = "08:10", hours = 4.5, km = 96.0,
                grossCents = 11_000, note = "morning run",
                odoStart = 41_200.0, odoEnd = 41_296.0,
            )
        }
        runCatching {
            repo.addShift(
                date = today, start = "17:40", hours = 3.2, km = 71.0,
                grossCents = 8_150, note = "evening surge",
            )
        }
        runCatching {
            val shift = repo.store.shifts.firstOrNull { it.start == "17:40" }
            if (shift != null) {
                RouteStore.put(
                    ShiftRoute(
                        shiftId = shift.id,
                        date = shift.date,
                        points = listOf(
                            RoutePoint(3.1390, 101.6869, 1_762_000_000_000),
                            RoutePoint(3.1450, 101.6950, 1_762_000_120_000),
                            RoutePoint(3.1520, 101.7020, 1_762_000_240_000),
                            RoutePoint(3.1590, 101.7110, 1_762_000_360_000),
                            RoutePoint(3.1510, 101.7210, 1_762_000_480_000),
                            RoutePoint(3.1420, 101.7130, 1_762_000_600_000),
                        ),
                    ),
                )
            }
        }
        runCatching { repo.addExpense(1_850, "food", "lunch at KJ", today) }
        runCatching { repo.addExpense(6_400, "fuel", "Petronas", today) }
        runCatching { repo.addExpense(320, "toll", "MEX", today) }
        runCatching { repo.addExpense(1_200, "wear", "tyre wear", today) }
        runCatching { repo.setDailyFoodCap(2_500) }
        runCatching {
            repo.saveStatement(
                Statement(
                    weekStart = addDays(today, -7),
                    rangeText = "27 October – 2 November 2026",
                    income = 507.34, deductions = 37.50, weekly = 469.84,
                    insuranceCount = 5, importedAt = "2026-11-03T09:12:00Z",
                ),
            )
        }
        runCatching {
            repo.saveStatement(
                Statement(
                    weekStart = addDays(today, -14),
                    rangeText = "20–26 October 2026",
                    income = 482.10, deductions = 30.00, weekly = 452.10,
                    insuranceCount = 4, importedAt = "2026-10-27T08:44:00Z",
                ),
            )
        }
    }
}
