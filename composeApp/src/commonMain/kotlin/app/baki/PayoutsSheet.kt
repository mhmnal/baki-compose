package app.baki

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.material3.MaterialTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.toShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The payout breakdown for one shift — live or already stored.
 *
 * Payouts are identified by index: `Payout` carries only (cents, timestamp) so it has no stable id
 * to address; the list order is the identity.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PayoutsSheet(
    title: String,
    payouts: List<Payout>,
    recordedCents: Long? = null,
    editable: Boolean,
    onEdit: (index: Int, cents: Long) -> Unit,
    onDelete: (index: Int) -> Unit,
    onAdd: (cents: Long) -> Unit,
    onAllocateStatement: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf<Int?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(payouts.size) {
        if (editing != null && editing !in payouts.indices) editing = null
    }
    val total = payouts.sumOf { it.c }

    BakiSheet(
        onDismiss = onDismiss,
        footer = if (editable) {
            {
                Button(
                    onClick = { adding = true },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text("Add payout", fontWeight = FontWeight.Bold) }
            }
        } else {
            null
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.width(Space.m))
            Column {
                Text("PAYOUTS", color = scheme.onSurfaceVariant, letterSpacing = 1.2.sp, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                Text(title, color = scheme.onSurface, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                if (payouts.size == 1) "1 payout" else "${payouts.size} payouts",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
            )
            Text("RM ${rm(total)}", color = scheme.onSurface, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
        }
        if (recordedCents != null) {
            val truth = PayoutTruth(
                recorded = recordedCents,
                received = total,
                outstanding = (recordedCents - total).coerceAtLeast(0L),
                count = payouts.size,
            )
            Spacer(Modifier.height(Space.s))
            val boxBg = if (truth.isSettled) scheme.tertiaryContainer else scheme.secondaryContainer
            val boxFg = if (truth.isSettled) scheme.onTertiaryContainer else scheme.onSecondaryContainer
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = boxBg,
                contentColor = boxFg,
                border = androidx.compose.foundation.BorderStroke(1.dp, boxFg.copy(alpha = 0.22f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = Space.m, vertical = Space.s)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("Recorded", color = boxFg.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("RM ${rm(truth.recorded)}", color = boxFg, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text("Received", color = boxFg.copy(alpha = 0.78f), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("RM ${rm(truth.received)}", color = boxFg, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
                    }
                    Row(Modifier.fillMaxWidth()) {
                        Text(if (truth.isSettled) "Settled" else "Still due", color = boxFg, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f))
                        Text("RM ${rm(truth.outstanding)}", color = boxFg, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
        if (onAllocateStatement != null) {
            TextButton(onClick = onAllocateStatement, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                Text("Allocate statement payout…", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        if (editable) Text("Tap a payout to edit it · swipe left to delete", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Space.s))

        val reduceMotion = LocalReducedMotion.current
        payouts.forEachIndexed { index, payout ->
            key("${payout.at}-${payout.c}-$index") {
                ReceiptLine(index, reduceMotion, shown = true, onDelete = { if (editable) onDelete(index) }) { requestDelete ->
                    val dismiss = rememberSwipeToDismissBoxState()
                    SwipeToDismissBox(
                        state = dismiss,
                        modifier = Modifier.clip(MaterialTheme.shapes.medium),
                        enableDismissFromStartToEnd = false,
                        enableDismissFromEndToStart = editable,
                        backgroundContent = {
                            Row(
                                Modifier.fillMaxSize()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(scheme.error.copy(alpha = 0.22f))
                                    .padding(horizontal = Space.ml),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.End,
                            ) {
                                Text("Delete", color = scheme.error, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            }
                        },
                        onDismiss = { if (editable) requestDelete() },
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .background(scheme.surfaceContainerHigh)
                                .clickable(enabled = editable) { editing = index }
                                .semantics {
                                    if (editable) {
                                        role = androidx.compose.ui.semantics.Role.Button
                                        contentDescription = "Payout RM ${rm(payout.c)} at ${clockTime(payout.at)}; tap to edit"
                                        customActions = listOf(
                                            CustomAccessibilityAction("Delete payout") { requestDelete(); true },
                                        )
                                    }
                                }
                                .heightIn(min = Control.primary)
                                .padding(horizontal = Space.m, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(28.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(scheme.tertiaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("•", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.labelLarge)
                            }
                            Spacer(Modifier.width(Space.m))
                            Text(
                                clockTime(payout.at),
                                color = scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            )
                            Spacer(Modifier.width(Space.m))
                            Text(
                                "RM ${rm(payout.c)}",
                                color = scheme.onSurface,
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(1f),
                            )
                            if (payout.source.isNotBlank()) {
                                Text("allocated", color = scheme.tertiary, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            } else if (editable) {
                                Text("Edit", color = scheme.primary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    adding.takeIf { it }?.let {
        PayoutAmountDialog(
            title = "Add payout",
            initialCents = 0,
            confirm = "Add",
            onConfirm = { cents -> onAdd(cents); adding = false },
            onDismiss = { adding = false },
        )
    }

    editing?.let { index ->
        payouts.getOrNull(index)?.let { payout ->
            PayoutAmountDialog(
                title = "Fix payout",
                initialCents = payout.c,
                confirm = "Save",
                onConfirm = { cents -> onEdit(index, cents); editing = null },
                onDismiss = { editing = null },
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PayoutAmountDialog(
    title: String,
    initialCents: Long,
    confirm: String,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var text by remember { mutableStateOf(centsDigits(initialCents)) }
    val amount = centsFromDigits(text)
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(250)
        runCatching { focus.requestFocus() }
    }
    BakiSheet(
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Button(
                    enabled = amount > 0,
                    onClick = { onConfirm(amount) },
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("$confirm RM ${rm(amount)}", fontWeight = FontWeight.Bold) }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(scheme.tertiaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", color = scheme.onTertiaryContainer, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.width(Space.m))
            Column {
                Text(title.uppercase(), color = scheme.onSurface, letterSpacing = 1.sp, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text("log the cash.", color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            listOf(5_000L, 10_000L, 15_000L).forEach { preset ->
                val inter = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = scheme.surfaceContainerLow,
                    border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .bakiPressSquish(inter)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(interactionSource = inter, indication = androidx.compose.foundation.LocalIndication.current) {
                            PlatformEffects.haptic(Haptic.Tick)
                            text = centsDigits(preset)
                        },
                ) {
                    Text(
                        "RM ${rm(preset)}",
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = Space.m, vertical = 6.dp),
                    )
                }
            }
        }
        CentsField(
            digits = text,
            onDigitsChange = { text = it },
            label = "HOW MUCH?",
            isError = text.isNotBlank() && amount <= 0,
            supportingText = if (text.isNotBlank() && amount <= 0) "Enter an amount greater than zero" else null,
            textStyle = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
            shape = MaterialTheme.shapes.small,
            filled = true,
            contentDescription = "Payout amount in Malaysian ringgit",
            focusRequester = focus,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = scheme.primaryContainer,
                unfocusedContainerColor = scheme.surfaceContainerHigh,
                focusedTextColor = scheme.onPrimaryContainer,
                unfocusedTextColor = scheme.onSurface,
                focusedLabelColor = scheme.onPrimaryContainer.copy(alpha = 0.72f),
                unfocusedLabelColor = scheme.onSurfaceVariant,
                cursorColor = scheme.onPrimaryContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
        )
    }
}

/** Local HH:mm for a payout timestamp. */
fun clockTime(at: Long): String {
    val local = Instant.fromEpochMilliseconds(at)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    return "%02d:%02d".format(local.hour, local.minute)
}
