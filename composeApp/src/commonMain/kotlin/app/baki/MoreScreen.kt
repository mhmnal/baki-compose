package app.baki

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MoreScreen(
    repo: BakiRepo,
    initialMoreTab: MoreTab? = null,
    onConsumedInitialTab: () -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomInset: Dp = 188.dp,
    onEditBudgets: () -> Unit,
    onAddService: () -> Unit = {},
    onOpenWeek: () -> Unit = {},
    onPayouts: (Shift) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var editingProfit by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var manualOdometerOpen by remember { mutableStateOf(false) }
    var moreTab by remember { mutableStateOf(initialMoreTab ?: MoreTab.MONEY) }
    LaunchedEffect(initialMoreTab) {
        if (initialMoreTab != null) {
            moreTab = initialMoreTab
            onConsumedInitialTab()
        }
    }
    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingRestorePassphrase by remember { mutableStateOf("") }
    var restoreSummary by remember { mutableStateOf<BackupSummary?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var backupPassMode by remember { mutableStateOf<String?>(null) }
    var encryptedRestore by remember { mutableStateOf<String?>(null) }
    val moreScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(moreTab) { moreScroll.scrollTo(0) }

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

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = Space.l),
        ) {
            // The More header and its tabs stay put; only the settings body scrolls.
            MoreTabs(moreTab, onSelect = { moreTab = it })
            Spacer(Modifier.height(Space.m))
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(moreScroll)) {
                when (moreTab) {
                    MoreTab.MONEY -> MoreMoneyTab(
                        repo = repo,
                        snackbar = snackbar,
                        onEditBudgets = onEditBudgets,
                        onOpenWeek = onOpenWeek,
                        onPayouts = onPayouts,
                        onOpenOdometer = { manualOdometerOpen = true },
                        onCreateBackup = { createBackup() },
                    )
                    MoreTab.SHIFT -> MoreWorkTab(
                        repo = repo,
                        onAddService = onAddService,
                        onOpenOdometer = { manualOdometerOpen = true },
                        onEditProfit = { editingProfit = true },
                    )
                    MoreTab.APP -> MoreAppTab(
                        repo = repo,
                        restoreError = restoreError,
                        onCreateBackup = { createBackup() },
                        onPickRestore = { pickRestore() },
                        onEncryptedBackup = { backupPassMode = "create" },
                        onRequestReset = { confirmReset = true },
                    )
                }
                // keep the last card of every tab clear of the bottom bar / overlay
                Spacer(Modifier.height(bottomInset))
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

    backupPassMode?.let { mode ->
        BackupPassphraseDialog(
            title = if (mode == "create") "Create encrypted backup" else "Open encrypted backup",
            confirmLabel = if (mode == "create") "Create" else "Open",
            onConfirm = { passphrase ->
                backupPassMode = null
                if (mode == "create") {
                    scope.launch {
                        val (json, sealed, check) = withContext(Dispatchers.Default) {
                            val j = runCatching { backupBundleJson(repo) }.getOrNull()
                            val s = j?.let { encryptBackup(it, passphrase) }
                            val c = s?.let { decryptBackup(it, passphrase) }?.let(::summarizeBackup)
                            Triple(j, s, c)
                        }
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
                    encryptedRestore = null
                    scope.launch {
                        val (decoded, summary) = withContext(Dispatchers.Default) {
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
                        val pass = pendingRestorePassphrase
                        restoreSummary = null
                        pendingRestore = null
                        pendingRestorePassphrase = ""
                        if (text != null) scope.launch {
                            val added = repo.importJson(text, pass)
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
            text = { Text("The local copy is forgotten and pulled again from the server. The server is not touched.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge) },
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SwitchRow(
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
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                Text(sub, color = if (warn) scheme.secondary else scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        BakiSwitch(
            checked = checked,
            onCheckedChange = onChange,
        )
    }
}
