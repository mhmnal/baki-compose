package app.baki

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.material3.MaterialTheme

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val QrInk = Color(0xFF1C2117)

/** Customer-facing only: a QR, a label selector, Close. No dashboard, no amounts, no route back. */
class QrActivity : ComponentActivity() {

    companion object {
        const val EXTRA_QR_ID = "app.baki.QR_ID"
    }

    private var requestedId by mutableStateOf<String?>(null)
    private var refreshTick by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedId = intent.getStringExtra(EXTRA_QR_ID)
        refreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        LocalStore.attach(filesDir)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finishAndRemoveTask()
        })

        requestedId = intent?.getStringExtra(EXTRA_QR_ID)
        setContent {
            BakiTheme(mode = "light") {
                val view = LocalView.current
                androidx.compose.runtime.SideEffect {
                    val bars = WindowCompat.getInsetsController(window, view)
                    bars.isAppearanceLightStatusBars = true
                    bars.isAppearanceLightNavigationBars = true
                }
                val liveNow = remember(refreshTick) { runCatching { loadLive() != null }.getOrDefault(false) }
                QrCustomerScreen(
                    initialId = requestedId,
                    refreshTick = refreshTick,
                    hasLiveShift = liveNow,
                    onLogFare = {
                        val i = Intent(this@QrActivity, MainActivity::class.java).apply {
                            action = "payout"
                            putExtra("scheme.action", "payout")
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(i)
                        finishAndRemoveTask()
                    },
                    onClose = { finishAndRemoveTask() },
                )
            }
        }
    }
}

@Composable
private fun QrCustomerScreen(
    initialId: String?,
    refreshTick: Int,
    hasLiveShift: Boolean,
    onLogFare: () -> Unit,
    onClose: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val items = remember(refreshTick) { loadQrIndex() }
    var selected by remember(initialId, refreshTick, items.size) {
        mutableIntStateOf(items.indexOfFirst { it.id == initialId }.takeIf { it >= 0 } ?: 0)
    }
    val meta = items.getOrNull(selected)

    Box(Modifier.fillMaxSize().background(scheme.surface)) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding()
                .padding(horizontal = Space.l, vertical = Space.l),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Receive payment", color = scheme.onSurface, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close", color = scheme.primary, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)) }
            }

            if (items.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.m),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = Space.m),
                ) {
                    items.forEachIndexed { index, item ->
                        val on = index == selected
                        Column(
                            Modifier.width(IntrinsicSize.Max).clickable { selected = index }
                                .heightIn(min = Control.primary)
                                .semantics { this.selected = on; role = Role.Tab },
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                item.label,
                                color = if (on) scheme.primary else scheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            if (on) Box(Modifier.fillMaxWidth().height(2.dp).background(scheme.primary))
                        }
                    }
                }
            }

            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                if (meta == null) {
                    Text("No QR saved", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                } else {
                    var loaded by remember(meta.id, refreshTick) { mutableStateOf(false) }
                    var bitmap by remember(meta.id, refreshTick) { mutableStateOf<android.graphics.Bitmap?>(null) }
                    LaunchedEffect(meta.id, refreshTick) {
                        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            loadQrBitmap(meta.id)
                        }
                        loaded = true
                    }
                    if (bitmap != null) {
                        // The QR stays a true white slip for camera contrast; the page around it is paper.
                        Box(
                            Modifier.fillMaxWidth(0.92f).aspectRatio(1f)
                                .background(Color.White)
                                .padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = bitmap!!.asImageBitmap(),
                                contentDescription = "Payment QR for ${meta.label}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else if (loaded) {
                        Text("This QR could not be read", color = scheme.onSurface, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }

            Text(
                "Scan with any banking or e-wallet app",
                color = scheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp),
            )
            if (hasLiveShift) {
                androidx.compose.material3.FilledTonalButton(
                    onClick = onLogFare,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(top = Space.xs),
                ) {
                    Text("Paid · Log fare", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}
