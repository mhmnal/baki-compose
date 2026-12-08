package app.baki

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.material3.MaterialTheme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * The app's only toast-like surface. A successful add gets a brief tick that scales in with the
 * snackbar; everything else stays quiet. The snackbar's Undo action is preserved.
 */
@Composable
fun BakiSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    SnackbarHost(hostState, modifier) { data ->
        val message = data.visuals.message
        val success = message.startsWith("Added ") || message.startsWith("Saved") || message.startsWith("Restored") || message.startsWith("Shift saved")
        var tick by remember(message) { mutableStateOf(false) }
        LaunchedEffect(message) { tick = true }
        val dismiss = androidx.compose.material3.rememberSwipeToDismissBoxState(
            confirmValueChange = { v ->
                if (v != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                    data.dismiss()
                    true
                } else false
            },
        )

        androidx.compose.material3.SwipeToDismissBox(
            state = dismiss,
            backgroundContent = {},
        ) {
        Column(Modifier.fillMaxWidth()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = scheme.surfaceContainerHigh,
                contentColor = scheme.onSurface,
                border = androidx.compose.foundation.BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val reduced = LocalReducedMotion.current
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        AnimatedVisibility(
                            visible = success && tick,
                            enter = if (reduced) androidx.compose.animation.EnterTransition.None else scaleIn(
                                initialScale = 0.6f,
                                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                            ) + fadeIn(),
                        ) {
                            Box(
                                Modifier.size(22.dp)
                                    .clip(CircleShape)
                                    .background(scheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.material3.Icon(
                                    BakiIcons.Check,
                                    contentDescription = null,
                                    tint = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        if (success) Spacer(Modifier.width(Space.s))
                        Text(message, style = MaterialTheme.typography.labelLarge)
                    }
                    data.visuals.actionLabel?.let { label ->
                        Box(
                            Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .heightIn(min = 48.dp)
                                .clickable {
                                    PlatformEffects.haptic(Haptic.Tick)
                                    data.performAction()
                                }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
        }
    }
}
