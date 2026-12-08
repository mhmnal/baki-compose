package app.baki

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Standard Material 3 modal bottom sheet.
 *
 * The sheet owns the scrim, drag handle, 28dp shape and dismiss gesture. The app deliberately
 * does not blur the content behind it: MD3 uses a standard scrim and tonal container instead.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BakiSheet(
    onDismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium.copy(
            bottomStart = androidx.compose.foundation.shape.CornerSize(0.dp),
            bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp),
        ),
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) },
        tonalElevation = 0.dp,
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxWidth().widthIn(max = 640.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState)
                    .padding(horizontal = Space.ml)
                    .padding(top = Space.xs),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                content()
            }
            if (footer != null) {
                val seamAlpha by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (scrollState.canScrollForward) 0.45f else 0f,
                    animationSpec = BakiMotion.tweenOrSnap(150),
                    label = "sheetSeam",
                )
                androidx.compose.material3.HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = seamAlpha),
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = Space.ml)
                        .padding(top = Space.m, bottom = Space.xl),
                ) {
                    footer()
                }
            } else {
                androidx.compose.foundation.layout.Spacer(
                    Modifier.imePadding().navigationBarsPadding().height(Space.ml),
                )
            }
        }
    }    }
}
