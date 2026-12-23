package app.baki

import kotlin.math.roundToInt
import kotlin.math.roundToLong
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch

@Composable
internal fun DeskSettings(repo: BakiRepo, nav: DeskNavigator, sync: DeskSyncState) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val onTextFocus = LocalDeskTextInputFocus.current
    var url by remember(repo.config.serverUrl) { mutableStateOf(repo.config.serverUrl) }
    var token by remember(repo.config.serverToken) { mutableStateOf(repo.config.serverToken) }
    var showToken by remember { mutableStateOf(false) }
    var pairDialogOpen by remember { mutableStateOf(false) }
    var routeKey by remember(repo.config.routeSecret) { mutableStateOf(repo.config.routeSecret) }
    var showRouteKey by remember { mutableStateOf(false) }
    var routeSync by remember(repo.config.syncRoutes) { mutableStateOf(repo.config.syncRoutes) }
    var saved by remember { mutableStateOf<String?>(null) }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingRestorePassphrase by remember { mutableStateOf("") }
    var restoreSummary by remember { mutableStateOf<BackupSummary?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var backupPassMode by remember { mutableStateOf<String?>(null) }
    var encryptedRestore by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val pickRestore = rememberJsonImport { text ->
        if (text != null) {
            if (isEncryptedBackup(text)) {
                encryptedRestore = text
                backupPassMode = "restore"
                restoreError = null
            } else {
                val summary = summarizeBackup(text)
                if (summary == null) {
                    restoreError = "That file is not a Baki backup."
                    PlatformEffects.haptic(Haptic.Warn)
                } else {
                    restoreError = null
                    restoreSummary = summary
                    pendingRestore = text
                }
            }
        }
    }

    fun note(text: String) {
        saved = text
        nav.toast(text)
    }

    LaunchedEffect(repo.config.serverUrl, repo.lastSyncAt) {
        repo.refreshServerMeta()
    }
    var backingUpServer by remember { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().padding(horizontal = Space.xl, vertical = Space.s).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
    Row(
        Modifier.widthIn(max = 1120.dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalAlignment = Alignment.Top,
    ) {
        val health = repo.serverHealth
        val hasDevTools = PlatformEffects.devToolsEnabled()
        val leftColCount = 2 + (if (health != null) 1 else 0) + (if (hasDevTools) 1 else 0)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(0, leftColCount)) {
            DeskLabel("CONNECTION")
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = url, onValueChange = { url = it }, singleLine = true,
                label = { Text("Server address") }, modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) },
                shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = token, onValueChange = { token = it }, singleLine = true,
                label = { Text("API token (optional)") },
                visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (token.isNotBlank()) {
                            TextButton(onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(token))
                                note("API token copied")
                            }) { Text("Copy", style = MaterialTheme.typography.labelMedium) }
                        }
                        TextButton(onClick = { showToken = !showToken }) {
                            Text(if (showToken) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) }, shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = {
                    val cleanUrl = url.trim().trimEnd('/')
                    if (cleanUrl.isBlank()) {
                        note("Enter a server address first")
                    } else {
                        repo.setServer(cleanUrl, token)
                        note("Connection saved — syncing")
                    }
                }, shape = MaterialTheme.shapes.small, colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )) { Text("Save & sync") }
                FilledTonalButton(
                    onClick = { pairDialogOpen = true },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.secondaryContainer,
                        contentColor = scheme.onSecondaryContainer,
                    ),
                ) { Text("Pair phone") }
                TextButton(onClick = { scope.launch { runCatching { repo.sync() }; note("Sync requested") } }) { Text("Sync now") }
                Spacer(Modifier.weight(1f))
                Text(
                    sync.label +
                        if (repo.lastMergeConflicts > 0) " · ${repo.lastMergeConflicts} overlaps" else "",
                    color = if (repo.lastMergeConflicts > 0) scheme.secondary else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (sync.detail.isNotBlank()) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    sync.detail,
                    color = if (sync.kind == DeskSyncKind.ERROR) scheme.error else scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (repo.lastMergeConflicts > 0) {
                Spacer(Modifier.height(Space.xs))
                Text(
                    "${repo.lastMergeConflicts} record(s) overlapped on the last pull · newest edit wins.",
                    color = scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Read-only pull from server. Newest edit per record wins; deletions stay deleted.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(1, leftColCount)) {
            DeskLabel("ROUTES")
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Sync route traces", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("Routes are sealed end-to-end; the server never sees coordinates.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = routeSync, onCheckedChange = { routeSync = it })
            }
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = routeKey, onValueChange = { routeKey = it }, singleLine = true,
                label = { Text("Shared route key") },
                visualTransformation = if (showRouteKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showRouteKey = !showRouteKey }) {
                        Text(if (showRouteKey) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                    }
                },
                modifier = Modifier.fillMaxWidth().onFocusChanged { onTextFocus(it.isFocused) }, shape = MaterialTheme.shapes.large,
            )
            Spacer(Modifier.height(Space.s))
            FilledTonalButton(onClick = {
                repo.setRouteSync(routeSync, routeKey)
                note("Route sync saved")
            }, shape = MaterialTheme.shapes.small, colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            )) { Text("Save route settings") }
        }
        if (health != null) {
            DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(2, leftColCount)) {
                DeskLabel("SERVER HEALTH")
                Spacer(Modifier.height(Space.xs))
                val routesMb = if (health.routesBytes >= 1_048_576L) {
                    "%.1f MB".format(health.routesBytes / 1_048_576.0)
                } else {
                    "${(health.routesBytes / 1024L).coerceAtLeast(0L)} KB"
                }
                val upLabel = when {
                    health.uptimeSec >= 86_400L -> "${health.uptimeSec / 86_400L}d ${(health.uptimeSec % 86_400L) / 3600L}h"
                    health.uptimeSec >= 3600L -> "${health.uptimeSec / 3600L}h ${(health.uptimeSec % 3600L) / 60L}m"
                    else -> "${(health.uptimeSec / 60L).coerceAtLeast(1L)}m"
                }
                Text(
                    "${health.entries} entries · ${health.shifts} shifts · ${health.routes} routes ($routesMb) · up $upLabel",
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                )
                if (health.devices.isNotEmpty()) {
                    Spacer(Modifier.height(Space.xs))
                    health.devices.take(4).forEach { dev ->
                        val seenMs = runCatching { java.time.Instant.parse(dev.lastSeenAt).toEpochMilli() }.getOrNull()
                        val seenLabel = if (seenMs != null) ago(nowMillis(), seenMs) else dev.lastSeenAt.take(16)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                dev.name,
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            )
                            Text(
                                "${dev.ip} · $seenLabel",
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Space.xs))
                val backupText = health.latestBackup?.let { b ->
                    val bMs = runCatching { java.time.Instant.parse(b.at).toEpochMilli() }.getOrNull()
                    val age = if (bMs != null) ago(nowMillis(), bMs) else b.at.take(16)
                    "Encrypted snapshot: ${b.name} · $age"
                } ?: "No server encrypted snapshot yet"
                Text(
                    backupText,
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        enabled = !backingUpServer,
                        onClick = {
                            backingUpServer = true
                            scope.launch {
                                val res = repo.triggerServerBackup()
                                backingUpServer = false
                                note(if (res?.ok == true) "Encrypted snapshot saved: ${res.file}" else "Server backup failed")
                            }
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.secondaryContainer,
                            contentColor = scheme.onSecondaryContainer,
                        ),
                    ) { Text(if (backingUpServer) "Snapshotting…" else "Backup now") }
                    TextButton(onClick = {
                        scope.launch {
                            repo.refreshServerMeta()
                            note("Server health refreshed")
                        }
                    }) { Text("Refresh") }
                }
            }
        }
        if (hasDevTools) {
            val devIdx = if (health != null) 3 else 2
            DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(devIdx, leftColCount)) {
                DeskLabel("PHONE PREVIEW")
                Spacer(Modifier.height(Space.xs))
                Text(
                    "Open the interactive phone shell beside the desk. It uses an isolated copy of the ledger for motion and UI testing.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
                FilledTonalButton(
                    onClick = {
                        PlatformEffects.openPhonePreview()
                        note("Opening Phone Preview")
                    },
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                    ),
                ) { Text("Open Phone Preview", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
            }
        }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(0, 3)) {
            DeskLabel("APPEARANCE")
            Spacer(Modifier.height(Space.s))
            ConnectedChoiceGroup(
                options = listOf("Auto", "Light", "Dark"),
                selected = when (repo.config.themeMode) { "light" -> "Light"; "dark" -> "Dark"; else -> "Auto" },
                onSelect = { repo.setThemeMode(it.lowercase()) },
            )
            Spacer(Modifier.height(Space.xs))
            Text("Braun Chalk & Carbon · fixed light and dark palettes.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Space.m))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("High contrast", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("stronger text and outlines", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = repo.config.highContrast, onCheckedChange = { repo.setHighContrast(it) })
            }
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Reduce motion", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    Text("turns off slides, scales and cover sweep", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                BakiSwitch(checked = repo.config.reducedMotion, onCheckedChange = { repo.setReducedMotion(it) })
            }
            Spacer(Modifier.height(Space.m))
            Text("Text size", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
            Text("scales desktop typography for readability", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(Space.xs))
            ConnectedChoiceGroup(
                options = DESK_FONT_SCALE_OPTIONS.map { it.first },
                selected = deskFontScaleLabel(repo.config.deskFontScale),
                onSelect = { label ->
                    val chosen = DESK_FONT_SCALE_OPTIONS.firstOrNull { it.first == label }?.second ?: 1.0f
                    repo.setDeskFontScale(chosen)
                    note("Desktop text size $label")
                },
            )
        }
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(1, 3)) {
            DeskLabel("EXPORT & BACKUP")
            Spacer(Modifier.height(Space.s))
            val tonalColors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.s),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                FilledTonalButton(onClick = {
                    val f = "baki-${todayStamp()}.csv"
                    val ok = PlatformEffects.exportFile(f, "text/csv", exportCsv(repo.store))
                    note(if (ok) "Exported $f" else "Could not export $f")
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("CSV") }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val json = runCatching { backupBundleJson(repo) }.getOrNull()
                        val savedOk = json != null &&
                            PlatformEffects.exportFile("baki-${todayStamp()}-backup.json", "application/json", json)
                        if (savedOk && json != null) repo.markBackupExported(json)
                        note(
                            when {
                                json == null -> "Backup could not be created"
                                savedOk -> "Backup saved to Downloads"
                                else -> "Backup could not be saved to Downloads"
                            },
                        )
                    }
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Backup JSON") }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val routes = runCatching { RouteStore.routesSince(addDays(todayIso(), -30)) }.getOrDefault(emptyList())
                        val ok = PlatformEffects.exportFile("baki-${todayStamp()}-routes.gpx", "application/gpx+xml", exportGpx(todayIso(), routes))
                        note(if (ok) "Exported ${routes.size} routes" else "Could not export routes")
                    }
                }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Routes GPX") }
                FilledTonalButton(
                    onClick = { pickRestore() },
                    shape = MaterialTheme.shapes.small,
                    colors = tonalColors,
                ) { Text("Restore backup") }
                FilledTonalButton(onClick = { backupPassMode = "create" }, shape = MaterialTheme.shapes.small, colors = tonalColors) { Text("Encrypted") }
            }
            saved?.let {
                Spacer(Modifier.height(Space.xs))
                Text(it, color = scheme.tertiary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(Space.s))
            val deskBackupAt = repo.config.lastBackupAt
            val deskBackupPresent = remember(deskBackupAt) { deskBackupAt == null || PlatformEffects.portableBackupExists() }
            Text(
                when {
                    deskBackupAt == null -> "No portable backup yet. Create one before resetting this device."
                    !deskBackupPresent -> "Last backup ${ago(nowMillis(), deskBackupAt)} · file no longer on this device"
                    else -> "Last backup ${ago(nowMillis(), deskBackupAt)} · ${repo.config.lastBackupEntries} entries, ${repo.config.lastBackupShifts} shifts"
                },
                color = if (deskBackupAt == null || !deskBackupPresent) scheme.secondary else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Restore merges into the local copy and keeps writes off. Desktop never edits ledger records.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            restoreError?.let { Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium) }
        }
        val profit = repo.store.settings.profit
        DeskCard(Modifier.fillMaxWidth(), shape = m3eGroupShape(2, 3)) {
            DeskLabel("PROFIT RATES")
            Spacer(Modifier.height(Space.xs))
            DeskAuditLine("Target floor", "RM ${"%.0f".format(profit.targetRate)} / hr")
            DeskAuditLine("Consumption", "${"%.1f".format(profit.kmPerLitre)} km / L")
            DeskAuditLine("Fuel price", "RM ${"%.2f".format(profit.fuelPrice)} / L")
            DeskAuditLine("Wear allowance", "RM ${"%.2f".format(profit.wearPerKm)} / km")
            DeskAuditLine("Grab cover", "RM ${"%.2f".format(profit.grabInsurance)} / day")
        }
        }
    }
    }

    backupPassMode?.let { mode ->
        BackupPassphraseDialog(
            title = if (mode == "create") "Create encrypted backup" else "Open encrypted backup",
            confirmLabel = if (mode == "create") "Create" else "Open",
            onConfirm = { passphrase ->
                backupPassMode = null
                if (mode == "create") {
                    scope.launch {
                        val (json, sealed) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val j = runCatching { backupBundleJson(repo) }.getOrNull()
                            j to j?.let { encryptBackup(it, passphrase) }
                        }
                        if (json != null && sealed != null) {
                            val saved = PlatformEffects.exportFile("baki-${todayStamp()}-backup.bak", "application/octet-stream", sealed)
                            if (saved) repo.markBackupExported(json)
                            note(if (saved) "Encrypted backup saved to Downloads" else "Encrypted backup could not be saved to Downloads")
                        } else note("Could not create encrypted backup")
                    }
                } else {
                    val text = encryptedRestore
                    encryptedRestore = null
                    scope.launch {
                        val (decoded, summary) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val d = text?.let { decryptBackup(it, passphrase) }
                            d to d?.let { summarizeBackup(it) }
                        }
                        if (text == null || decoded == null || summary == null) {
                            restoreError = "Wrong passphrase or damaged encrypted backup"
                            PlatformEffects.haptic(Haptic.Warn)
                        } else {
                            restoreSummary = summary
                            pendingRestore = decoded
                            pendingRestorePassphrase = passphrase
                        }
                    }
                }
            },
            onDismiss = { backupPassMode = null; encryptedRestore = null },
        )
    }

    restoreSummary?.let { summary ->
        BakiAlertDialog(
            onDismissRequest = { restoreSummary = null; pendingRestore = null },
            title = { Text("Restore this backup?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Text("Exported ${summary.exportedAt.ifBlank { "unknown time" }}")
                    Text(
                        "${summary.entries} entries · ${summary.shifts} shifts · ${summary.bills} bills · ${summary.statements} statements · ${summary.routes} routes",
                    )
                    Text("This merges into the local copy. Same-id records follow the newest edit; nothing is deleted.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val text = pendingRestore
                    val pass = pendingRestorePassphrase
                    restoreSummary = null
                    pendingRestore = null
                    pendingRestorePassphrase = ""
                    if (text != null) scope.launch {
                        val added = repo.importJson(text, pass)
                        note(if (added > 0) "Restored $added records" else "Backup merged")
                    }
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { restoreSummary = null; pendingRestore = null }) { Text("Cancel") } },
        )
    }

    if (pairDialogOpen) {
        DeskPairPhoneDialog(
            desktopUrl = url,
            token = token,
            routeSecret = routeKey,
            syncRoutes = routeSync,
            onCopy = { link ->
                clipboard.setText(androidx.compose.ui.text.AnnotatedString(link))
                note("Pairing link copied")
            },
            onDismiss = { pairDialogOpen = false },
        )
    }
}

@Composable
private fun DeskPairPhoneDialog(
    desktopUrl: String,
    token: String,
    routeSecret: String,
    syncRoutes: Boolean,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val lanIp = remember { localLanIpv4() }
    val pairUrl = remember(desktopUrl, lanIp) { resolvePairingUrl(desktopUrl, lanIp) }
    val payload = remember(pairUrl, token, routeSecret, syncRoutes) {
        PairingPayload(
            serverUrl = pairUrl,
            serverToken = token.trim(),
            routeSecret = if (syncRoutes) routeSecret.trim() else "",
            syncRoutes = syncRoutes,
        )
    }
    val uri = remember(payload) { encodePairingUri(payload) }
    val qr = remember(uri) { QrEncoder.encode(uri) }
    val loopbackOnly = extractUrlHost(pairUrl) in setOf("127.0.0.1", "localhost", "0.0.0.0", "::1")
    val included = buildList {
        if (payload.serverToken.isNotBlank()) add("API token")
        if (payload.routeSecret.isNotBlank()) add("Shared route key")
    }

    BakiAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pair phone with Baki", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Space.s),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (qr != null) {
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(Color.White)
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        QrMatrixCanvas(matrix = qr, modifier = Modifier.fillMaxSize())
                    }
                } else {
                    Text(
                        "Pairing data is too long for a QR code. Use Copy pairing link instead.",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    pairUrl.ifBlank { "No server address configured" },
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                )
                if (loopbackOnly) {
                    Text(
                        "Connect this laptop to Wi-Fi so the QR uses your LAN IP instead of 127.0.0.1.",
                        color = scheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    "Scan with your phone's Camera or Quick Settings QR scanner, then tap Open in Baki." +
                        if (included.isNotEmpty()) " Includes ${included.joinToString(" + ")}." else "",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Keep this QR private — it contains your sync credentials.",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        },
        confirmButton = {
            FilledTonalButton(
                onClick = { onCopy(uri) },
                shape = MaterialTheme.shapes.small,
            ) { Text("Copy pairing link") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun QrMatrixCanvas(matrix: QrMatrix, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val count = matrix.size
        if (count <= 0) return@Canvas
        val cell = minOf(size.width, size.height) / count.toFloat()
        val ox = (size.width - cell * count) / 2f
        val oy = (size.height - cell * count) / 2f
        val ink = Color(0xFF111111)
        for (y in 0 until count) {
            for (x in 0 until count) {
                if (matrix.get(x, y)) {
                    drawRect(
                        color = ink,
                        topLeft = Offset(ox + x * cell, oy + y * cell),
                        size = Size(cell + 0.5f, cell + 0.5f),
                    )
                }
            }
        }
    }
}

