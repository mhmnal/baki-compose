package app.baki

import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.platform.testTag

import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.ui.layout.onSizeChanged

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape

import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.animateColorAsState
import kotlin.math.abs
import kotlin.math.roundToLong
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith

import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


@Composable
private fun BillEditorDialog(
    existing: Bill?,
    categories: List<Cat>,
    scheme: androidx.compose.material3.ColorScheme,
    canDelete: Boolean,
    onSave: (Bill) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var amountDigits by remember { mutableStateOf(existing?.amount?.let(::centsDigits).orEmpty()) }
    var annual by remember { mutableStateOf(existing?.cadence == "annual") }
    var category by remember { mutableStateOf(existing?.category ?: categories.firstOrNull()?.id ?: "other") }
    var optional by remember { mutableStateOf(existing?.optional ?: false) }
    var anchor by remember { mutableStateOf(existing?.anchorMonth?.toString() ?: "1") }
    var dueDay by remember { mutableStateOf(existing?.dueDay?.toString() ?: "") }

    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (existing != null) {
                    TextButton(onClick = onDelete, enabled = canDelete) {
                        Text("Delete", color = if (canDelete) scheme.error else scheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                    }
                }
                Button(
                    enabled = name.isNotBlank() && centsFromDigits(amountDigits) > 0L,
                    onClick = {
                        val cents = centsFromDigits(amountDigits)
                        onSave(
                            Bill(
                                id = existing?.id ?: "",
                                name = name,
                                amount = cents,
                                cadence = if (annual) "annual" else "monthly",
                                category = category,
                                optional = optional,
                                anchorMonth = if (annual) anchor.toIntOrNull()?.coerceIn(1, 12) ?: 1 else null,
                                dueDay = dueDay.toIntOrNull()?.takeIf { it in 1..31 },
                            ),
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Save bill", fontWeight = FontWeight.Bold) }
            }
        },
    ) {
        BakiDialogHeader(if (existing == null) "New bill" else "Edit bill", "recurring money", "▣")
        OutlinedTextField(
            value = name, onValueChange = { name = it }, singleLine = true,
            label = { Text("Name") }, modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
        )
        CentsField(
            digits = amountDigits,
            onDigitsChange = { amountDigits = it },
            label = "Amount RM",
            prefix = "",
            colors = bakiFieldColorsPublic(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Monthly", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            BakiSwitch(checked = annual, onCheckedChange = { annual = it })
            Text("Annual", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
        }
        if (annual) {
            OutlinedTextField(
                value = anchor,
                onValueChange = { anchor = it.filter { c -> c.isDigit() }.take(2) },
                singleLine = true, label = { Text("Renews in month (1-12)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
        }
        OutlinedTextField(
            value = dueDay,
            onValueChange = { dueDay = it.filter { c -> c.isDigit() }.take(2) },
            singleLine = true, label = { Text("Due day (optional, 1-31)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
        )
        Text("Category", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            categories.forEach { c ->
                val on = c.id == category
                val chipShape = morphChipShape(on)
                Box(
                    Modifier.clip(chipShape)
                        .background(if (on) scheme.primaryContainer else scheme.surfaceContainerLow)
                        .clickable { category = c.id }
                        .padding(horizontal = Space.m, vertical = Space.xs),
                ) {
                    Text(c.name, color = if (on) scheme.onPrimaryContainer else scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Optional (pay from leftovers)", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.weight(1f))
            BakiSwitch(checked = optional, onCheckedChange = { optional = it })
        }
    }
}

internal enum class MoreTab(val label: String) { MONEY("Money"), SHIFT("Work"), APP("App") }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoreTabs(selected: MoreTab, onSelect: (MoreTab) -> Unit) {
    ConnectedChoiceGroup(
        options = MoreTab.entries.map { it.label },
        selected = selected.label,
        onSelect = { label -> MoreTab.entries.firstOrNull { it.label == label }?.let(onSelect) },
        modifier = Modifier.fillMaxWidth(),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun MoreScreen(
    repo: BakiRepo,
    initialMoreTab: MoreTab? = null,
    onConsumedInitialTab: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: androidx.compose.ui.unit.Dp = 188.dp,
    onEditBudgets: () -> Unit,
    onAddService: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
    onPayouts: (Shift) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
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
    LaunchedEffect(repo.config.serverUrl, repo.config.serverToken, repo.config.routeSecret, repo.config.syncRoutes) {
        url = repo.config.serverUrl
        token = repo.config.serverToken
        routeKey = repo.config.routeSecret
        routeSync = repo.config.syncRoutes
    }
    var routeSaved by remember { mutableStateOf(false) }
    var editingProfit by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var linkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var editingBill by remember { mutableStateOf<Bill?>(null) }
    var addingBill by remember { mutableStateOf(false) }
    var unlinkTarget by remember { mutableStateOf<Pair<Bill, String>?>(null) }
    var historyOpen by remember { mutableStateOf(false) }
    var statementHistoryOpen by remember { mutableStateOf(false) }
    var diagnosticsOpen by remember { mutableStateOf(false) }
    var dataHealthOpen by remember { mutableStateOf(false) }
    var serviceTargetOpen by remember { mutableStateOf(false) }
    var serviceBaselineOpen by remember { mutableStateOf(false) }
    var manualOdometerOpen by remember { mutableStateOf(false) }
    var moreTab by remember { mutableStateOf(initialMoreTab ?: MoreTab.MONEY) }
    LaunchedEffect(initialMoreTab) {
        if (initialMoreTab != null) {
            moreTab = initialMoreTab
            onConsumedInitialTab()
        }
    }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var restoreSummary by remember { mutableStateOf<BackupSummary?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var backupPassMode by remember { mutableStateOf<String?>(null) }
    var encryptedRestore by remember { mutableStateOf<String?>(null) }
    val moreScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val undoSnackbar = snackbar
    LaunchedEffect(moreTab) { moreScroll.scrollTo(0) }
    LaunchedEffect(routeSaved) { if (routeSaved) { delay(1800); routeSaved = false } }
    val pickRestore = rememberJsonImport { text ->
        if (text == null) return@rememberJsonImport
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
    fun createBackup() {
        scope.launch {
            val json = runCatching { backupBundleJson(repo) }.getOrNull()
            if (json == null) {
                ActionFeedback.show("Backup could not be created")
                return@launch
            }
            val check = summarizeBackup(json)
            if (check == null || check.entries != repo.store.entries.size ||
                check.shifts != repo.store.shifts.size || check.statements != repo.store.statements.size ||
                check.commitments != repo.store.commitments.count { it.active }
            ) {
                ActionFeedback.show("Backup failed verification")
                return@launch
            }
            if (PlatformEffects.exportFile("baki-${todayStamp()}-backup.json", "application/json", json)) {
                repo.markBackupExported(json)
                PlatformEffects.successFeedback()
                ActionFeedback.show("Backup saved to Downloads")
            } else {
                ActionFeedback.show("Backup could not be saved to Downloads")
            }
        }
    }

    fun autoBillPayment(bill: Bill, period: String): Boolean {
        val p = Bills.payment(repo.store, bill, period) ?: return false
        return repo.store.entries.firstOrNull { it.id == p.entryId }?.note == "${bill.name} · $period"
    }

    fun offerBillUndo(message: String, items: List<Triple<String, String, Boolean>>) {
        if (items.isEmpty()) return
        scope.launch {
            val result = undoSnackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) {
                items.forEach { (billId, period, auto) -> repo.undoBillPayment(billId, period, auto) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = Space.l),
    ) {
        // The More header and its tabs stay put; only the settings body scrolls.
        MoreTabs(moreTab, onSelect = { moreTab = it })
        Spacer(Modifier.height(Space.m))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(moreScroll)) {
        if (moreTab == MoreTab.SHIFT) {
        SectionTitle("Payment QR")
        Spacer(Modifier.height(Space.s))
        PaymentQrSection()
        Spacer(Modifier.height(Space.l))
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
                VehicleWearCard(repo.store, embedded = true, onAddReading = { manualOdometerOpen = true })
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
                        onClick = { editingProfit = true },
                        enabled = !repo.readOnly,
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                        shape = MaterialTheme.shapes.small,
                    ) { Text("Edit costs") }
                }
            }
        }
        if (manualOdometerOpen) {
            ManualOdometerDialog(
                onSave = { date, km ->
                    manualOdometerOpen = false
                    scope.launch {
                        if (repo.addOdometerReading(date, km)) ActionFeedback.show("Odometer reading saved")
                    }
                },
                onDismiss = { manualOdometerOpen = false },
            )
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

        if (moreTab == MoreTab.APP) {
        LaunchedEffect(repo.config.serverUrl, repo.lastSyncAt) {
            repo.refreshServerMeta()
        }
        val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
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
            Text("Server address", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
            Text("where the tracker server is running", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            Spacer(Modifier.height(Space.m))
            OutlinedTextField(
                value = url, onValueChange = { url = it }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.s))
            OutlinedTextField(
                value = token, onValueChange = { token = it }, singleLine = true,
                label = { Text("API token (optional)") },
                supportingText = { Text("Only needed when the server runs with BAKI_TOKEN set.", color = scheme.onSurfaceVariant) },
                visualTransformation = if (showToken) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showToken = !showToken }) {
                        Text(if (showToken) "Hide" else "Show", style = MaterialTheme.typography.labelMedium)
                    }
                },
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.m))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button( shape = MaterialTheme.shapes.small,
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
                Text(it, color = if (foundOk) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium )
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
                Text(it, color = scheme.error, style = MaterialTheme.typography.bodyMedium )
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
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            if (repo.lastMergeConflicts > 0) {
                Spacer(Modifier.height(Space.s))
                Text(
                    "${repo.lastMergeConflicts} record(s) changed on both sides. Newest edit wins; deletions win. Review the affected month after syncing.",
                    color = scheme.secondary, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Conflict policy: newest edit per record wins, tombstones stay deleted, and the phone remains the writer. Pull always runs before a push. Pending local settings are uploaded before a remote settings block can replace them.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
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
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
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
                value = routeKey, onValueChange = { routeKey = it }, singleLine = true,
                label = { Text("shared route key") },
                modifier = Modifier.fillMaxWidth(), colors = bakiFieldColorsPublic(),
            )
            Spacer(Modifier.height(Space.m))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Button( shape = MaterialTheme.shapes.small,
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
        }

        if (moreTab == MoreTab.MONEY) {
        val portableBackup = remember(repo.config.lastBackupAt) { PlatformEffects.portableBackupExists() }
        val healthReport = remember(repo.store, repo.config.lastBackupAt, repo.config.lastBackupEntries, repo.config.lastBackupShifts, repo.config.lastBackupStatements, portableBackup) {
            dataHealth(
                repo.store,
                repo.config.lastBackupAt,
                repo.config.lastBackupEntries,
                lastBackupShifts = repo.config.lastBackupShifts,
                lastBackupStatements = repo.config.lastBackupStatements,
                lastBackupCommitments = repo.config.lastBackupCommitments,
                portableBackupExists = portableBackup,
            )
        }
        DataHealthCard(healthReport, onOpen = { dataHealthOpen = true })
        if (healthReport.hasIssues) Spacer(Modifier.height(Space.l))
        if (dataHealthOpen) {
            DataHealthSheet(
                report = healthReport,
                onPayout = { dataHealthOpen = false; onPayouts(it) },
                onEditBill = { dataHealthOpen = false; editingBill = it },
                onOdometer = { dataHealthOpen = false; manualOdometerOpen = true },
                onBackup = { dataHealthOpen = false; createBackup() },
                onOpenWeek = { dataHealthOpen = false; onOpenWeek() },
                onDismiss = { dataHealthOpen = false },
            )
        }
        SectionTitle("Bills")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            val current = Bills.monthPeriod(todayIso())
            val target = Bills.nextOpenMonth(repo.store, current)
            val committed = Bills.due(repo.store, current)
            val covered = committed.count { Bills.isCovered(repo.store, it, Bills.periodOf(it, current)) }
            if (repo.store.bills.isEmpty()) {
                BlankLedger(
                    stamp = "No bills",
                    title = "No bills loaded yet",
                    hint = "Bills sync from the server. Tap the status pill above to sync.",
                )
            } else {
                val committedTotal = Bills.committed(repo.store, current)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${monthLabel(current)} · RM ${rm(committedTotal / 100.0)} committed",
                            color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            "$covered of ${committed.size} covered · average RM ${rm(Bills.averageMonthly(repo.store) / 100.0)}/month incl. annual",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    TextButton(onClick = { historyOpen = true }) { Text("History", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) }
                    TextButton(onClick = { addingBill = true }) { Text("Add", color = scheme.primary, style = MaterialTheme.typography.labelLarge) }
                }
            }
            if (repo.store.bills.isNotEmpty()) {
                Text(
                    "Cover before month end; covered months roll to the next.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(Space.m))
            ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            committed.forEachIndexed { index, bill ->
                val period = Bills.periodOf(bill, current)
                val isPaid = Bills.isCovered(repo.store, bill, period)
                val stackBill = LocalDensity.current.fontScale >= 1.3f
                val billActions: @Composable () -> Unit = {
                    if (isPaid) {
                        Box(
                            Modifier.heightIn(min = Control.primary).clickable { unlinkTarget = bill to period },
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                "covered ${Bills.paidOn(repo.store, bill, period) ?: ""}",
                                color = scheme.tertiary, style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                            FilledTonalButton(
                                enabled = !repo.readOnly,
                                onClick = {
                                    scope.launch {
                                        if (repo.payBill(bill.id, period)) {
                                            offerBillUndo(
                                                "Marked ${bill.name} paid",
                                                listOf(Triple(bill.id, period, autoBillPayment(bill, period))),
                                            )
                                        } else {
                                            ActionFeedback.show("Could not mark paid — check writes and sync")
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("bill-mark-paid-${bill.id}"),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = scheme.primary,
                                    contentColor = scheme.onPrimary,
                                ),
                            ) { Text("Mark paid") }
                            TextButton(
                                enabled = !repo.readOnly,
                                onClick = { linkTarget = bill to period },
                                contentPadding = PaddingValues(horizontal = Space.m, vertical = Space.xs),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Link") }
                        }
                    }
                }
                Surface(
                    shape = GroupTokens.itemShape(index, committed.size),
                    color = scheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s)) {
                if (stackBill) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth().heightIn(min = Control.primary).clickable { editingBill = bill }) {
                            Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "RM ${rm(bill.amount / 100.0)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        billActions()
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                        Column(
                            Modifier.weight(1f).heightIn(min = Control.primary).clickable { editingBill = bill },
                        ) {
                            Text(bill.name, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                            Text(
                                "RM ${rm(bill.amount / 100.0)} · ${if (bill.cadence == "annual") "annual" else "monthly"}",
                                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        billActions()
                    }
                }
                }
                }
            }
            }
            Spacer(Modifier.height(Space.s))
            if (repo.readOnly) {
                Text(
                    "Read-only mode. Enable writes in More → App to mark bills paid.",
                    color = scheme.secondary, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(Space.s))
            }
            if (repo.store.bills.isNotEmpty()) FilledTonalButton(
                onClick = {
                    scope.launch {
                        val pending = Bills.unpaid(repo.store, target).map { it.id to Bills.periodOf(it, target) }
                        val n = repo.settleBills(target)
                        if (n > 0) offerBillUndo("Settled $n bill${if (n == 1) "" else "s"}", pending.map { Triple(it.first, it.second, true) })
                    }
                },
                enabled = !repo.readOnly && Bills.unpaid(repo.store, target).isNotEmpty(),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                ),
            ) { Text("Settle all for ${monthLabel(target)}") }

            // optional goals: only when the month actually leaves something over
            val net = monthTotals(repo.store, current).net
            repo.store.bills.filter { it.optional }.forEach { bill ->
                Spacer(Modifier.height(Space.m))
                val paid = Bills.isCovered(repo.store, bill, Bills.periodOf(bill, current))
                Text(
                    "leftover this month: RM ${rm(net / 100.0)}",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                if (paid) {
                    Text("${bill.name} covered", color = bakiSuccessColor(), style = MaterialTheme.typography.bodyMedium)
                } else {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val period = Bills.periodOf(bill, current)
                                if (repo.payBill(bill.id, period)) {
                                    offerBillUndo("Marked ${bill.name} paid", listOf(Triple(bill.id, period, autoBillPayment(bill, period))))
                                }
                            }
                        },
                        enabled = !repo.readOnly && net >= bill.amount,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ),
                    ) { Text("Pay ${bill.name} · RM ${rm(bill.amount / 100.0)}") }
                }
            }
        }
            if (historyOpen) {
                val rows = Bills.history(repo.store)
                BakiAlertDialog(
                    onDismissRequest = { historyOpen = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Bill payments", "settle the month", "✓") },
                    text = {
                        Column(
                            Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                        ) {
                            if (rows.isEmpty()) {
                                Text("Nothing paid yet. Marking a bill paid records a payment here.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            rows.forEach { p ->
                                Row(Modifier.fillMaxWidth().padding(vertical = Space.xs), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("${p.billName} · ${p.period}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "paid ${p.paidAt}" +
                                                when {
                                                    !p.active -> " · unlinked"
                                                    !p.entryExists -> " · expense deleted"
                                                    else -> ""
                                                },
                                            color = if (p.active && p.entryExists) scheme.onSurfaceVariant else scheme.error,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    Text("RM ${rm(p.amount / 100.0)}", color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                                    if (p.entryExists) {
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    if (repo.deleteEntry(p.entryId)) {
                                                        historyOpen = false
                                                        ActionFeedback.show("Deleted ${p.billName} expense")
                                                    } else {
                                                        ActionFeedback.show("Could not delete — enable Allow writes")
                                                    }
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = Space.xs),
                                        ) { Text("Delete", color = scheme.error, style = MaterialTheme.typography.labelMedium) }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { historyOpen = false }) { Text("Close") } },
                )
            }
            unlinkTarget?.let { (bill, period) ->
                val link = Bills.payment(repo.store, bill, period)
                BakiAlertDialog(
                    onDismissRequest = { unlinkTarget = null },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Unlink ${bill.name} · $period", "keep the ledger honest", "−") },
                    text = {
                        Text(
                            "Only the covered mark is removed. The RM ${rm((link?.amount ?: bill.amount) / 100.0)} expense stays in your ledger.",
                            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            scope.launch { repo.unlinkBillPayment(bill.id, period) }
                            unlinkTarget = null
                        }) { Text("Unlink", color = scheme.error) }
                    },
                    dismissButton = { TextButton(onClick = { unlinkTarget = null }) { Text("Cancel") } },
                )
            }
            if (addingBill || editingBill != null) {
                val existing = editingBill
                BillEditorDialog(
                    existing = existing,
                    categories = repo.store.settings.cats.catsOut,
                    scheme = scheme,
                    canDelete = existing != null && !repo.readOnly,
                    onSave = { bill ->
                        scope.launch { repo.saveBill(bill) }
                        addingBill = false
                        editingBill = null
                    },
                    onDelete = {
                        existing?.let { b -> scope.launch { repo.deleteBill(b.id) } }
                        editingBill = null
                    },
                    onDismiss = { addingBill = false; editingBill = null },
                )
            }
            linkTarget?.let { (bill, period) ->
                val candidates = Bills.linkCandidates(repo.store, bill, period)
                BakiAlertDialog(
                    onDismissRequest = { linkTarget = null },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { BakiDialogHeader("Link ${bill.name} · $period", "attach a payment", "+") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            if (candidates.isEmpty()) {
                                Text(
                                    "No entry in that month matches this bill's amount or category. Use Mark paid to record a new one.",
                                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                Text("Choose the entry that already paid this bill:", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                candidates.take(6).forEach { entry ->
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                repo.linkBillPayment(bill.id, period, entry.id)
                                                linkTarget = null
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text(
                                            "${entry.date} · RM ${rm(entry.amount / 100.0)} · ${entry.note.ifBlank { entry.cat }}",
                                            color = scheme.onSurface, style = MaterialTheme.typography.labelLarge,
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { linkTarget = null }) { Text("Cancel") } },
                )
            }
        Spacer(Modifier.height(Space.l))
        SectionTitle("Weekly statement")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            if (repo.store.statements.isEmpty()) {
                BlankLedger(
                    stamp = "No statements",
                    title = "No weekly statement on file",
                    hint = "Import the weekly PDF to reconcile income and insurance.",
                )
            } else {
                Text("Import another weekly PDF", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Use the PDF to reconcile income and insurance.",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(Space.m))
            var importMsg by remember { mutableStateOf<String?>(null) }
            val pickStatement = rememberStatementImport { files ->
                if (files.isNullOrEmpty()) return@rememberStatementImport
                scope.launch {
                    var imported = 0
                    var skipped = 0
                    var conflicts = 0
                    var duplicates = 0
                    files.forEach { bytes ->
                        val parsed = withContext(Dispatchers.Default) {
                            PdfText.extract(bytes)?.let { StatementParse.parse(it) }
                        }
                        if (parsed == null) skipped++ else {
                            when (stageStatementImport(repo, parsed)) {
                                StatementImportOutcome.IMPORTED -> {
                                    StatementReview.pendingWeek = parsed.weekStart
                                    imported++
                                }
                                StatementImportOutcome.ALREADY -> {
                                    StatementReview.pendingWeek = parsed.weekStart
                                    duplicates++
                                }
                                StatementImportOutcome.CONFLICT -> conflicts++
                            }
                        }
                    }
                    importMsg = when {
                        imported == 0 && conflicts == 0 && duplicates == 0 -> "None of those looked like Grab statements."
                        conflicts > 0 -> "Imported $imported · needs replace $conflicts · already imported $duplicates · skipped $skipped."
                        duplicates > 0 -> "Imported $imported · already imported $duplicates · skipped $skipped."
                        skipped == 0 -> "Imported $imported statement${if (imported == 1) "" else "s"}."
                        else -> "Imported $imported · skipped $skipped."
                    }
                }
            }
            FilledTonalButton(
                onClick = { pickStatement() },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurface,
                ),
            ) { Text("Import statement PDFs", style = MaterialTheme.typography.labelLargeEmphasized) }
            Spacer(Modifier.height(Space.xs))
            val weeks = repo.store.statements.size
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (weeks == 1) "1 week on file" else "$weeks weeks on file",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                if (weeks > 0) {
                    TextButton(onClick = { statementHistoryOpen = true }, contentPadding = PaddingValues(0.dp)) {
                        Text(" · View all weeks", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold) )
                    }
                }
            }
            importMsg?.let {
                Spacer(Modifier.height(Space.s))
                Text(it, color = if (it.startsWith("Imported")) scheme.tertiary else scheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            val latest = repo.store.statements.values.maxByOrNull { it.weekStart }
            if (latest != null) {
                Spacer(Modifier.height(Space.m))
                Text(
                    "${latest.rangeText.ifBlank { latest.weekStart }}",
                    color = scheme.onSurface, style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "income RM ${rm(latest.income)} · deductions RM ${rm(latest.deductions)} · weekly RM ${rm(latest.weekly)}",
                    color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                )
                val check = statementCheck(repo.store, latest)
                val gap = check.loggedGross / 100.0 - latest.income
                if (check.loggedShifts == 0) {
                    Text(
                        "no shifts logged for this week (Grab RM ${rm(latest.income)})",
                        color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                } else {
                    Text(
                        "logged ${check.loggedShifts} shifts · RM ${rm(check.loggedGross / 100.0)} · Grab RM ${rm(latest.income)} · gap RM ${rm(gap)}",
                        color = if (kotlin.math.abs(gap) < 1.0) scheme.tertiary else scheme.secondary,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    )
                }
                Text(
                    when {
                        !check.insuranceKnown -> "insurance: statement count not recorded — re-import the PDF"
                        check.insuranceMatches -> "insurance: ${check.statementInsurance} charges match"
                        else -> "insurance: app ${check.appInsurance} vs statement ${check.statementInsurance} — check the cover rule"
                    },
                    color = if (check.insuranceKnown && check.insuranceMatches) scheme.tertiary else scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) "statement reconciled"
                    else "statement not reconciled · open history to review",
                    color = if (repo.store.statementMarks[latest.weekStart]?.reconciled == true) scheme.tertiary else scheme.secondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        }

        if (moreTab == MoreTab.APP) {
        SectionTitle("Safety")
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Allow writes",
            sub = if (repo.readOnly) "off — this app only reads your data" else "on — changes here reach the real ledger",
            checked = !repo.readOnly,
            warn = !repo.readOnly,
            onChange = { repo.setAllowWrites(it) },
        )
        Spacer(Modifier.height(Space.l))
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
                repo.setThemeMode(when (choice) {
                    "Light" -> "light"
                    "Dark" -> "dark"
                    else -> "auto"
                })
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Space.xs))
        Text(
            if (repo.config.dynamicColor) "Pixel wallpaper palette · Material You."
            else "Braun Chalk & Carbon · fixed light and dark palettes.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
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
        SectionTitle("Motion")
        Spacer(Modifier.height(Space.s))
        SwitchRow(
            title = "Reduce motion",
            sub = if (repo.config.reducedMotion) "on — snaps transitions, disables sweeps"
            else "off — smooth springs and sweeps",
            checked = repo.config.reducedMotion,
            onChange = { repo.setReducedMotion(it) },
        )
        Text(
            "Android also applies the system animation scale.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        }

        if (moreTab == MoreTab.MONEY) {
        SectionTitle("Categories")
        Spacer(Modifier.height(Space.s))
        CategoriesCard(repo, editable = !repo.readOnly)
        Spacer(Modifier.height(Space.l))
        SectionTitle("Budgets")
        Spacer(Modifier.height(Space.s))
        Column(Modifier.fillMaxWidth().padding(vertical = Space.m)) {
            Text("Monthly limits", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
            val n = repo.store.settings.budgets.size
            Text(
                if (n == 0) "none set — add caps for food, fuel, tolls"
                else "$n categories capped · shown on Spending",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = { onEditBudgets() },
                enabled = !repo.readOnly,
                colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                shape = CircleShape,
            ) { Text("Set limits") }
        }
        }

        if (moreTab == MoreTab.APP) {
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
                    onClick = { createBackup() },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Backup now", style = MaterialTheme.typography.labelLarge ) }
                Button(
                    onClick = { pickRestore() },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Restore backup", style = MaterialTheme.typography.labelLarge ) }
            }
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = { backupPassMode = "create" },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                shape = CircleShape, modifier = Modifier.fillMaxWidth(),
            ) { Text("Encrypted backup", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.height(Space.s))
            Button(
                onClick = {
                    scope.launch {
                        val saved = withContext(Dispatchers.Default) { repo.saveRecoverySnapshot() }
                        ActionFeedback.show(
                            if (saved) "Local recovery snapshot saved"
                            else "Could not save recovery snapshot"
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.onSurface),
                shape = CircleShape, modifier = Modifier.fillMaxWidth(),
            ) { Text("Save local recovery snapshot", style = MaterialTheme.typography.labelLarge) }
            Spacer(Modifier.height(Space.xs))
            Text(
                "A local encrypted copy for recovery. This is not portable; Download or Encrypted backup is the off-device copy.",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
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
                    shape = CircleShape, modifier = Modifier.weight(1f),
                ) { Text("Export CSV", style = MaterialTheme.typography.labelLarge ) }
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
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Export routes (GPX · 30 days)", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.l))
        SectionTitle("Home screen")
        Spacer(Modifier.height(Space.s))
        Text(
            "The live shift widget mirrors the clock and payouts. Add it from the launcher; it never writes ledger records.",
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = { PlatformEffects.requestLiveWidget() },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer),
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Add the live widget", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.s))
        Button(
            onClick = { confirmReset = true },
            colors = ButtonDefaults.buttonColors(containerColor = scheme.surfaceContainerHigh, contentColor = scheme.error),
            shape = CircleShape, modifier = Modifier.fillMaxWidth(),
        ) { Text("Reset local device", style = MaterialTheme.typography.labelLarge ) }
        Spacer(Modifier.height(Space.l))
        SectionTitle("On this device")
        Spacer(Modifier.height(Space.s))
        ConnectedGroup(header = null, itemSpacing = GroupTokens.DefaultGap) {
            listOf(
                "Store" to repo.storagePath,
                "Records" to "${repo.store.entries.size} entries · ${repo.store.shifts.size} shifts",
                "Status" to repo.status,
            ).forEachIndexed { index, (label, value) ->
                RowCard(
                    label, value, "", scheme.onSurfaceVariant,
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
            color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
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
                add("Sync" to when {
                    h.status == "syncing" -> "syncing…"
                    h.lastSyncAt == null -> "${h.status} · never"
                    else -> "${h.status} · ${ago(now, h.lastSyncAt)}"
                })
                add("Upload" to when {
                    h.readOnly -> "read-only"
                    h.pendingPush -> "pending — retries on next sync"
                    h.lastPushAt == null -> "never"
                    else -> "ok · ${ago(now, h.lastPushAt)}"
                })
                StoreHealth.loadError?.let { add("Local store" to it) }
                StoreHealth.saveError?.let { add("Local save" to it) }
                add("Outbox" to "${repo.outboxDepth()} entry operation(s)")
                add("Notifications" to when {
                    !reliability.notificationsAllowed -> "blocked — enable Baki notifications"
                    reliability.notificationActive -> "allowed · live notification active"
                    else -> "allowed · no live notification"
                })
                add("Battery" to if (reliability.batteryUnrestricted) "unrestricted"
                    else "restricted — long shifts may be killed")
                add("GPS" to when {
                    h.tracker.provider.contains("desktop") -> "unavailable on desktop"
                    h.tracker.provider == "—" || h.tracker.fixes == 0 ->
                        "idle — tracking starts with a live shift"
                    else -> "${h.tracker.provider} · ${h.tracker.fixes} fixes · " +
                        "${h.tracker.rejected} rejected · ${ago(now, h.tracker.lastFixAt)}"
                })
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
            rows.forEachIndexed { index, (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = Space.s), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(k, color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    Text(v, color = scheme.onSurface, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).padding(start = Space.m), textAlign = TextAlign.End)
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
                val clipboard = LocalClipboardManager.current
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
        // keep the last card of every tab clear of the bottom bar / overlay
        Spacer(Modifier.height(bottomInset))
        }
    }
    }


    if (statementHistoryOpen) {
        StatementHistorySheet(repo = repo, onDismiss = { statementHistoryOpen = false })
    }

    StatementReview.pendingWeek?.let { week ->
        WeekCloseSheet(
            repo = repo,
            weekStart = week,
            initial = weekCloseView(repo.store, week),
            onDismiss = { StatementReview.pendingWeek = null },
        )
    }

    StatementImportGate.queue.firstOrNull()?.let { conflict ->
        BakiAlertDialog(
            onDismissRequest = { StatementImportGate.pop() },
            title = { Text("Replace week ${conflict.incoming.weekStart}?") },
            text = {
                Column {
                    Text("That week is already imported. Compare the incoming statement before replacing it.")
                    Spacer(Modifier.height(Space.m))
                    conflict.changes.forEach { change ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(change.label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${change.before} → ${change.after}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        repo.saveStatement(conflict.incoming)
                        StatementImportGate.pop()
                        StatementReview.pendingWeek = conflict.incoming.weekStart
                        ActionFeedback.show("Statement replaced")
                    }
                }) { Text("Replace", color = MaterialTheme.colorScheme.primary) }
            },
            dismissButton = { TextButton(onClick = { StatementImportGate.pop() }) { Text("Keep existing") } },
        )
    }

    backupPassMode?.let { mode ->
        BackupPassphraseDialog(
            title = if (mode == "create") "Create encrypted backup" else "Open encrypted backup",
            confirmLabel = if (mode == "create") "Create" else "Open",
            onConfirm = { passphrase ->
                backupPassMode = null
                if (mode == "create") {
                    scope.launch {
                        val json = runCatching { backupBundleJson(repo) }.getOrNull()
                        val sealed = json?.let { encryptBackup(it, passphrase) }
                        val check = sealed?.let { decryptBackup(it, passphrase) }?.let(::summarizeBackup)
                        if (json != null && sealed != null && check != null &&
                            check.entries == repo.store.entries.size && check.shifts == repo.store.shifts.size
                        ) {
                            if (PlatformEffects.exportFile("baki-${todayStamp()}-backup.bak", "application/octet-stream", sealed)) {
                                repo.markBackupExported(json)
                                PlatformEffects.successFeedback()
                                ActionFeedback.show("Encrypted backup saved to Downloads")
                            } else {
                                restoreError = "Encrypted backup could not be saved to Downloads"
                            }
                        } else {
                            restoreError = "Could not create encrypted backup"
                        }
                    }
                } else {
                    val text = encryptedRestore
                    val decoded = text?.let { decryptBackup(it, passphrase) }
                    val summary = decoded?.let { summarizeBackup(it) }
                    if (text == null || decoded == null || summary == null) {
                        restoreError = "Wrong passphrase or damaged encrypted backup"
                        encryptedRestore = null
                        PlatformEffects.haptic(Haptic.Warn)
                    } else {
                        encryptedRestore = null
                        restoreSummary = summary
                        pendingRestore = decoded
                    }
                }
            },
            onDismiss = { backupPassMode = null; encryptedRestore = null },
        )
    }

    restoreSummary?.let { summary ->
        BakiAlertDialog(
            onDismissRequest = { restoreSummary = null; pendingRestore = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.extraLarge,
            title = { BakiDialogHeader("Restore this backup?", "merge · never delete", "↺") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    Text(
                        "Exported ${summary.exportedAt.ifBlank { "unknown time" }}",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "${summary.entries} entries · ${summary.shifts} shifts · ${summary.bills} bills · ${summary.statements} statements · ${summary.routes} routes",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "This merges into this device. Existing records with the same id follow the newest edit; nothing is deleted. " +
                            (if (summary.hasDeviceConfig) "The backup also carries device settings, but writes stay off. " else "") +
                            "A backup copy of the current file is still recommended.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = pendingRestore
                        restoreSummary = null
                        pendingRestore = null
                        if (text != null) scope.launch {
                            val added = repo.importJson(text)
                            PlatformEffects.successFeedback()
                            ActionFeedback.show(if (added > 0) "Restored · $added new records" else "Backup merged · no new records")
                        }
                    },
                ) { Text("Restore", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { restoreSummary = null; pendingRestore = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }

    if (confirmReset) {
        BakiAlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                BakiDialogHeader(
                    "Reset this device?",
                    "local data only",
                    "!",
                    background = scheme.errorContainer,
                    ink = scheme.onErrorContainer,
                )
            },
            text = { Text("The local copy is forgotten and pulled again from the server. The server is not touched.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge ) },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { repo.resetLocal() }
                }) { Text("Reset", color = scheme.error, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel", color = scheme.onSurfaceVariant) } },
        )
    }

    if (editingProfit) {
        ProfitDialog(
            profit = repo.store.settings.profit,
            onDismiss = { editingProfit = false },
            onSave = { updated ->
                editingProfit = false
                scope.launch { repo.updateProfit(updated) }
            },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SwitchRow(
    title: String,
    sub: String,
    checked: Boolean,
    warn: Boolean = false,
    onChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (warn) scheme.secondary else scheme.primary),
            )
            Spacer(Modifier.width(Space.s))
            Column {
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold) )
                Text(sub, color = if (warn) scheme.secondary else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium )
            }
        }
        BakiSwitch(
            checked = checked,
            onCheckedChange = onChange,
        )
    }
}

