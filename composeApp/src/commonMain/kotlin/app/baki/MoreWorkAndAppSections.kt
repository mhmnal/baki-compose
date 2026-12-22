package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MoreWorkTab(
    repo: BakiRepo,
    onAddService: () -> Unit,
    onOpenOdometer: () -> Unit,
    onEditProfit: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var serviceTargetOpen by remember { mutableStateOf(false) }
    var serviceBaselineOpen by remember { mutableStateOf(false) }

    SectionTitle("Vehicle")
    Spacer(Modifier.height(Space.s))
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = scheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            ServiceCard(
                repo,
                onSetTarget = { serviceTargetOpen = true },
                onResetBaseline = { serviceBaselineOpen = true },
                onAddService = onAddService,
            )
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            VehicleEconomyCard(
                repo.store,
                embedded = true,
                onUseKml = { measured ->
                    scope.launch {
                        repo.updateProfit(repo.store.settings.profit.copy(kmPerLitre = measured))
                        ActionFeedback.show("Updated km/L to ${"%.1f".format(measured)}")
                    }
                },
            )
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            VehicleWearCard(repo.store, embedded = true, onAddReading = onOpenOdometer)
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            val p = repo.store.settings.profit
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    "/ RATES & TARGET",
                    color = scheme.primary,
                    fontFamily = LocalBakiMono.current,
                    letterSpacing = 1.2.sp,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "RM ${rm(p.fuelPrice)}/L · ${"%.1f".format(p.kmPerLitre)} km/L · wear RM ${rm(p.wearPerKm)}/km",
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    "target RM ${rm(p.targetRate)}/hr · avg ${"%.0f".format(p.avgSpeed)} km/h · cover RM ${rm(p.grabInsurance)}",
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (repo.store.settings.gpsCorrection != 1.0) {
                    Text(
                        "GPS correction ×${"%.2f".format(repo.store.settings.gpsCorrection)} (from your odometer)",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(Space.xs))
                Button(
                    onClick = onEditProfit,
                    enabled = !repo.readOnly,
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                    shape = MaterialTheme.shapes.small,
                ) { Text("Edit costs") }
            }
        }
    }

    if (serviceTargetOpen) {
        val info = remember(repo.store) { serviceInfo(repo.store) }
        ServiceTargetDialog(
            initialKm = info.targetKm,
            initialDate = info.targetOn,
            onDismiss = { serviceTargetOpen = false },
            onSave = { km, date ->
                serviceTargetOpen = false
                scope.launch { repo.setServiceTarget(km, date) }
            },
        )
    }
    if (serviceBaselineOpen) {
        ServiceBaselineDialog(
            initialKm = repo.store.settings.serviceOdoBase,
            initialDate = repo.store.settings.serviceOdoBaseOn,
            onSave = { km, date ->
                serviceBaselineOpen = false
                scope.launch { repo.setServiceBaseline(km, date) }
            },
            onDismiss = { serviceBaselineOpen = false },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MoreAppTab(
    repo: BakiRepo,
    restoreError: String?,
    onCreateBackup: () -> Unit,
    onPickRestore: () -> Unit,
    onEncryptedBackup: () -> Unit,
    onRequestReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()

    var url by remember { mutableStateOf(repo.config.serverUrl) }
    var token by remember { mutableStateOf(repo.config.serverToken) }
    var showToken by remember { mutableStateOf(false) }
    var pastePairOpen by remember { mutableStateOf(false) }
    var pastePairText by remember { mutableStateOf("") }
    var pastePairError by remember { mutableStateOf<String?>(null) }
    var finding by remember { mutableStateOf(false) }
    var foundMsg by remember { mutableStateOf<String?>(null) }
    var foundOk by remember { mutableStateOf(false) }
    var routeKey by remember { mutableStateOf(repo.config.routeSecret) }
    var routeSync by remember { mutableStateOf(repo.config.syncRoutes) }
    var routeSaved by remember { mutableStateOf(false) }
    var diagnosticsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(repo.config.serverUrl, repo.config.serverToken, repo.config.routeSecret, repo.config.syncRoutes) {
        url = repo.config.serverUrl
        token = repo.config.serverToken
        routeKey = repo.config.routeSecret
        routeSync = repo.config.syncRoutes
    }
    LaunchedEffect(routeSaved) { if (routeSaved) { delay(1800); routeSaved = false } }
    LaunchedEffect(repo.config.serverUrl, repo.lastSyncAt) {
        repo.refreshServerMeta()
    }

    SectionTitle("Sync")
    Spacer(Modifier.height(Space.s))
    val lanApk = repo.latestLanApk
    if (lanApk != null && isNewerSemver(lanApk.version, APP_VERSION) && lanApk.url.isNotBlank()) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(bottom = Space.s),
            shape = MaterialTheme.shapes.large,
            color = scheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Baki ${lanApk.version} ready on LAN",
                        color = scheme.onPrimaryContainer,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    val mb = "%.1f MB".format(lanApk.size / 1_048_576.0)
                    Text(
                        "${lanApk.name} · $mb",
                        color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        val target = repo.config.serverUrl.trimEnd('/') + lanApk.url
                        runCatching { uriHandler.openUri(target) }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                ) { Text("Update") }
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
        Text("Server address", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        Text("where the tracker server is running", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.m))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = bakiFieldColorsPublic(),
        )
        Spacer(Modifier.height(Space.s))
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            singleLine = true,
            label = { Text("API token (optional)") },
            supportingText = { Text("Only needed when the server runs with BAKI_TOKEN set.", color = scheme.onSurfaceVariant) },
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                TextButton(onClick = { showToken = !showToken }) {
                    Text(if (showToken) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = bakiFieldColorsPublic(),
        )
        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = { repo.setServer(url, token) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            ) { Text("Save & sync") }
            FilledTonalButton(
                onClick = { scope.launch { repo.sync() } },
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
            ) { Text("Sync now") }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            TextButton(
                onClick = {
                    if (finding) return@TextButton
                    foundMsg = null
                    finding = true
                    scope.launch {
                        val found = discoverBakiServer()
                        finding = false
                        if (found != null) {
                            url = found.url
                            foundOk = true
                            foundMsg = "Found ${found.host}:${found.port}" +
                                if (found.source.isNotBlank()) " (${found.source})" else ""
                            repo.setServer(found.url, token)
                            PlatformEffects.successFeedback()
                        } else {
                            foundOk = false
                            foundMsg = "No Baki server found on this Wi-Fi"
                        }
                    }
                },
                enabled = !finding,
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (finding) {
                        LoadingIndicator(
                            modifier = Modifier.size(18.dp),
                            color = scheme.primary,
                        )
                        Spacer(Modifier.width(Space.xs))
                    }
                    Text(
                        if (finding) "Searching this Wi-Fi…" else "Find server on Wi-Fi",
                        color = if (finding) scheme.onSurfaceVariant else scheme.primary,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
            TextButton(
                onClick = {
                    val clip = clipboard.getText()?.text?.trim().orEmpty()
                    val parsed = parsePairingUri(clip)
                    if (parsed != null) {
                        PendingPairing.deliver(parsed)
                    } else {
                        pastePairText = clip
                        pastePairError = null
                        pastePairOpen = true
                    }
                },
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                Text(
                    "Paste pairing link",
                    color = scheme.secondary,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
        foundMsg?.let {
            Text(it, color = if (foundOk) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        if (repo.pausedOnCellular) {
            Spacer(Modifier.height(Space.xs))
            Text(
                "On mobile data · will sync automatically when you join home Wi-Fi",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        repo.lastError?.let {
            Spacer(Modifier.height(Space.s))
            Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
    if (pastePairOpen) {
        AlertDialog(
            onDismissRequest = { pastePairOpen = false },
            title = { Text("Paste pairing link", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        "Copy the baki://pair link from Desktop Settings → Pair phone, or scan its QR with your phone camera.",
                        color = scheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = pastePairText,
                        onValueChange = { pastePairText = it; pastePairError = null },
                        label = { Text("baki://pair?...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = bakiFieldColorsPublic(),
                    )
                    pastePairError?.let {
                        Text(it, color = scheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = parsePairingUri(pastePairText)
                    if (parsed != null) {
                        pastePairOpen = false
                        PendingPairing.deliver(parsed)
                    } else {
                        pastePairError = "Not a valid baki://pair link"
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { pastePairOpen = false }) { Text("Cancel") }
            },
        )
    }

    Spacer(Modifier.height(Space.m))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
        Text("Sync health", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        Spacer(Modifier.height(Space.s))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Box(
                Modifier.size(9.dp).clip(CircleShape)
                    .background(if (repo.pendingPush) scheme.secondary else if (repo.status == "synced") scheme.tertiary else scheme.onSurfaceVariant),
            )
            Text(
                when {
                    repo.readOnly -> "read-only · no uploads"
                    repo.pendingPush -> "pending upload · retries automatically"
                    repo.status == "synced" -> "synced"
                    repo.status == "offline" -> "offline · local copy"
                    else -> repo.status
                },
                color = scheme.onSurface,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        Text(
            "Last pull ${repo.lastSyncAt?.let { ago(nowMillis(), it) } ?: "never"} · " +
                "last upload ${repo.lastPushAt?.let { ago(nowMillis(), it) } ?: "never"}",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (repo.lastMergeConflicts > 0) {
            Spacer(Modifier.height(Space.s))
            Text(
                "${repo.lastMergeConflicts} record(s) changed on both sides. Newest edit wins; deletions win. Review the affected month after syncing.",
                color = scheme.secondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            "Conflict policy: newest edit per record wins, tombstones stay deleted, and the phone remains the writer. Pull always runs before a push. Pending local settings are uploaded before a remote settings block can replace them.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(Space.s))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            TextButton(
                onClick = { scope.launch { repo.sync() } },
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) { Text("Pull & merge", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
            if (repo.pendingPush && !repo.readOnly) TextButton(
                onClick = { scope.launch { repo.sync() } },
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) { Text("Retry upload", color = scheme.secondary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
        }
    }

    Spacer(Modifier.height(Space.m))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
        Text("Route traces", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
        Text(
            "Sealed with a key only your devices know, so the desk can review your drives. The server never sees coordinates.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.m))
        SwitchRow(
            title = "Sync route traces",
            sub = if (routeSync) "on — recordings are uploaded sealed" else "off — recordings stay on this phone",
            checked = routeSync,
        ) {
            routeSync = it
            repo.setRouteSync(it, routeKey)
            routeSaved = true
            PlatformEffects.successFeedback()
        }
        Spacer(Modifier.height(Space.m))
        OutlinedTextField(
            value = routeKey,
            onValueChange = { routeKey = it },
            singleLine = true,
            label = { Text("shared route key") },
            modifier = Modifier.fillMaxWidth(),
            colors = bakiFieldColorsPublic(),
        )
        Spacer(Modifier.height(Space.m))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button(
                shape = MaterialTheme.shapes.small,
                onClick = {
                    repo.setRouteSync(routeSync, routeKey)
                    routeSaved = true
                    PlatformEffects.successFeedback()
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
            ) { Text("Save route key") }
            if (routeSaved) Text("Saved ✓", color = scheme.tertiary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
        }
    }

    SectionTitle("Appearance")
    Spacer(Modifier.height(Space.s))
    ConnectedChoiceGroup(
        options = listOf("Auto", "Light", "Dark"),
        selected = when (repo.config.themeMode) {
            "light" -> "Light"
            "dark" -> "Dark"
            else -> "Auto"
        },
        onSelect = { choice ->
            repo.setThemeMode(
                when (choice) {
                    "Light" -> "light"
                    "Dark" -> "dark"
                    else -> "auto"
                },
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(Space.xs))
    Text(
        if (repo.config.dynamicColor) "Pixel wallpaper palette · Material You."
        else "Braun Chalk & Carbon · fixed light and dark palettes.",
        color = scheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
    if (supportsDynamicColor()) {
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Dynamic color",
            sub = if (repo.config.dynamicColor) "Pixel wallpaper palette" else "Braun Chalk & Carbon",
            checked = repo.config.dynamicColor,
        ) { repo.setDynamicColor(it) }
    }
    Spacer(Modifier.height(Space.s))
    SwitchRow(
        title = "High contrast",
        sub = if (repo.config.highContrast) "stronger text and outlines" else "standard contrast",
        checked = repo.config.highContrast,
    ) { repo.setHighContrast(it) }
    if (!Caps.isDesktop) {
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Wallpaper atmosphere",
            sub = if (repo.config.atmosphere) "current wallpaper behind the app" else "off — opaque background",
            checked = repo.config.atmosphere,
        ) { repo.setAtmosphere(it) }
        Spacer(Modifier.height(Space.xs))
        Text(
            "Uses the current wallpaper. Media access is required; if denied, Baki uses a color wash.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    Spacer(Modifier.height(Space.l))
    SectionTitle("Backup")
    Spacer(Modifier.height(Space.s))
    Column(Modifier.fillMaxWidth().padding(vertical = Space.s)) {
        val last = repo.config.lastBackupAt
        val backupPresent = remember(last) { last == null || PlatformEffects.portableBackupExists() }
        val backupMissing = last != null && !backupPresent
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (last == null || backupMissing) scheme.error else scheme.tertiary))
            Spacer(Modifier.width(Space.s))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        last == null -> "No portable backup yet"
                        backupMissing -> "Backup file not found on this device"
                        else -> "Last backup ${ago(nowMillis(), last)}"
                    },
                    color = scheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    when {
                        last == null -> "Create one before changing phones or resetting this device."
                        backupMissing -> "The last export is gone. Make a fresh copy before you change phones."
                        else -> "${repo.config.lastBackupEntries} entries · ${repo.config.lastBackupShifts} shifts · ${repo.config.lastBackupBytes / 1024} KB"
                    },
                    color = scheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Spacer(Modifier.height(Space.m))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button(
                onClick = onCreateBackup,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) { Text("Backup now", style = MaterialTheme.typography.labelLarge) }
            Button(
                onClick = onPickRestore,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) { Text("Restore backup", style = MaterialTheme.typography.labelLarge) }
        }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = onEncryptedBackup,
            colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Encrypted backup", style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = {
                scope.launch {
                    val saved = withContext(Dispatchers.Default) { repo.saveRecoverySnapshot() }
                    ActionFeedback.show(
                        if (saved) "Local recovery snapshot saved"
                        else "Could not save recovery snapshot",
                    )
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save local recovery snapshot", style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.height(Space.xs))
        Text(
            "A local encrypted copy for recovery. This is not portable; Download or Encrypted backup is the off-device copy.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(Space.s))
        Text(
            "Backup includes the ledger, device settings, calibration and local routes. Restore merges into this device, never deletes, and keeps writes off. The file contains private server and route-key data; store it securely.",
            color = scheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        restoreError?.let {
            Spacer(Modifier.height(Space.s))
            Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(Space.s))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            Button(
                onClick = { PlatformEffects.exportFile("baki-${todayStamp()}.csv", "text/csv", exportCsv(repo.store)) },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) { Text("Export CSV", style = MaterialTheme.typography.labelLarge) }
        }
    }
    Spacer(Modifier.height(Space.s))
    Button(
        onClick = {
            scope.launch {
                val from = addDays(todayIso(), -30)
                val routes = runCatching { RouteStore.routesSince(from) }.getOrDefault(emptyList())
                if (routes.isNotEmpty()) {
                    PlatformEffects.exportFile(
                        "scheme-routes-${todayStamp()}.gpx",
                        "application/gpx+xml",
                        exportGpx(from, routes),
                    )
                }
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Export routes (GPX · 30 days)", style = MaterialTheme.typography.labelLarge) }

    Spacer(Modifier.height(Space.l))
    SectionTitle("On this device")
    Spacer(Modifier.height(Space.s))
    Button(
        onClick = onRequestReset,
        colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.error),
        shape = CircleShape,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Reset local device", style = MaterialTheme.typography.labelLarge) }
    Spacer(Modifier.height(Space.s))
    ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
        listOf(
            "Store" to repo.storagePath,
            "Records" to "${repo.store.entries.size} entries · ${repo.store.shifts.size} shifts",
            "Status" to repo.status,
        ).forEachIndexed { index, (label, value) ->
            RowCard(
                label,
                value,
                "",
                scheme.onSurfaceVariant,
                shape = GroupTokens.itemShape(index, 3),
            )
        }
    }

    Spacer(Modifier.height(Space.l))
    SectionTitle("About & developer")
    Spacer(Modifier.height(Space.s))
    Text("Baki $APP_VERSION · the ledger stays yours.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    val healthWear = remember(repo.store) { odometerWear(repo.store) }
    Text(
        "Odometer coverage: ${healthWear.anchors} anchors / ${healthWear.intervals} intervals · last backup ${repo.config.lastBackupAt?.let { ago(nowMillis(), it) } ?: "never"} · last sync ${repo.lastSyncAt?.let { ago(nowMillis(), it) } ?: "never"}",
        color = scheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    TextButton(onClick = { diagnosticsOpen = !diagnosticsOpen }, contentPadding = PaddingValues(0.dp)) {
        Text(if (diagnosticsOpen) "Hide diagnostics" else "Diagnostics & support", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
    if (diagnosticsOpen) {
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            val h = healthOf(repo)
            val reliability = remember(diagnosticsOpen) { PlatformEffects.reliabilityStatus() }
            var routeStats by remember { mutableStateOf<Pair<Int, Int>?>(null) }
            LaunchedEffect(h.entries, h.shifts) {
                routeStats = runCatching { RouteStore.stats() }.getOrNull()
            }
            val now = nowMillis()
            val rows = buildList {
                add(
                    "Sync" to when {
                        h.status == "syncing" -> "syncing…"
                        h.lastSyncAt == null -> "${h.status} · never"
                        else -> "${h.status} · ${ago(now, h.lastSyncAt)}"
                    },
                )
                add(
                    "Upload" to when {
                        h.readOnly -> "read-only"
                        h.pendingPush -> "pending — retries on next sync"
                        h.lastPushAt == null -> "never"
                        else -> "ok · ${ago(now, h.lastPushAt)}"
                    },
                )
                StoreHealth.loadError?.let { add("Local store" to it) }
                StoreHealth.saveError?.let { add("Local save" to it) }
                add("Outbox" to "${repo.outboxDepth()} entry operation(s)")
                add(
                    "Notifications" to when {
                        !reliability.notificationsAllowed -> "blocked — enable Baki notifications"
                        reliability.notificationActive -> "allowed · live notification active"
                        else -> "allowed · no live notification"
                    },
                )
                add(
                    "Battery" to if (reliability.batteryUnrestricted) "unrestricted"
                    else "restricted — long shifts may be killed",
                )
                add(
                    "GPS" to when {
                        h.tracker.provider.contains("desktop") -> "unavailable on desktop"
                        h.tracker.provider == "—" || h.tracker.fixes == 0 ->
                            "idle — tracking starts with a live shift"
                        else -> "${h.tracker.provider} · ${h.tracker.fixes} fixes · " +
                            "${h.tracker.rejected} rejected · ${ago(now, h.tracker.lastFixAt)}"
                    },
                )
                if (h.live != null) {
                    val paused = isPaused(h.live)
                    add("Live" to (if (paused) "paused" else "running") + " · ${"%.1f".format(h.live.km)} km · ${ago(now, h.live.start)}")
                }
                if (h.gpsCorrection != 1.0) add("Correction" to "×${"%.2f".format(h.gpsCorrection)}")
                routeStats?.let { stats ->
                    add(
                        "Routes" to if (stats.first == 0) "none recorded"
                        else "${stats.first} path(s) · ${stats.second} points",
                    )
                }
            }
            rows.forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = Space.s), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Text(
                        v,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                        modifier = Modifier.weight(1f).padding(start = Space.m),
                        textAlign = TextAlign.End,
                    )
                }
            }
            if (!reliability.batteryUnrestricted) {
                TextButton(onClick = { PlatformEffects.openBatterySettings() }, contentPadding = PaddingValues(0.dp)) {
                    Text("Open battery settings", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
            h.lastError?.let { err ->
                Spacer(Modifier.height(Space.s))
                Text("last error: $err", color = scheme.error, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                TextButton(
                    onClick = {
                        val report = buildString {
                            appendLine("Baki $APP_VERSION diagnostics")
                            appendLine("status: ${h.status}")
                            appendLine("sync: ${ago(now, h.lastSyncAt)}  upload: ${ago(now, h.lastPushAt)} pending=${h.pendingPush}")
                            appendLine("notifications: allowed=${reliability.notificationsAllowed} active=${reliability.notificationActive}")
                            appendLine("battery unrestricted=${reliability.batteryUnrestricted}")
                            appendLine("gps: ${h.tracker.provider} fixes=${h.tracker.fixes} rejected=${h.tracker.rejected}")
                            appendLine("live: ${if (h.live != null) "yes" else "no"}  correction=${h.gpsCorrection}")
                            appendLine("records: ${h.entries} entries, ${h.shifts} shifts, readOnly=${h.readOnly}")
                            appendLine("error: ${h.lastError ?: "none"}")
                        }
                        clipboard.setText(AnnotatedString(report))
                    },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Copy report", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
                TextButton(onClick = { scope.launch { repo.sync() } }, contentPadding = PaddingValues(0.dp)) {
                    Text("Sync now", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}
