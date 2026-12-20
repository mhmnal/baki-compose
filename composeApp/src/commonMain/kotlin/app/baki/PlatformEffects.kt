package app.baki

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Side effects that only make sense on a real device: the live-shift notification
 * and haptics. Desktop implements them as no-ops.
 */
/** The haptic vocabulary: each kind means one thing, everywhere. */
enum class Haptic {
    /** navigation, selection, a chip press */
    Tick,
    /** light detent for chart scrubs, segmented pills, filter switches */
    SegmentTick,
    /** upward tactile rise: toggle enabled, shift started, hero expanded */
    ToggleOn,
    /** soft tactile fall: toggle disabled, shift paused */
    ToggleOff,
    /** something was saved or committed */
    Confirm,
    /** something was removed or a field is invalid */
    Warn,
}

data class ReliabilityStatus(
    val notificationsAllowed: Boolean,
    val notificationActive: Boolean,
    val batteryUnrestricted: Boolean,
)

expect object PlatformEffects {
    fun reliabilityStatus(): ReliabilityStatus
    fun openBatterySettings()
    /** Fire one of the vocabulary haptics; a device without a vibrator simply does nothing. */
    fun haptic(kind: Haptic)
    /** startMs = null means "no live shift": tear the notification down. */
    fun liveChanged(startMs: Long?, totalCents: Long)
    fun tapFeedback()
    fun log(msg: String)
    fun dataChanged()
    /** Save an export to the platform's Downloads location. True only after a successful write. */
    fun exportFile(name: String, mime: String, content: String): Boolean
    /** Whether at least one portable Baki backup still exists in Downloads. */
    fun portableBackupExists(): Boolean
    fun successFeedback()
    /** Save and open a print-ready document; phones have no printer workflow. */
    fun printStatement(html: String)
    /** Ask the launcher to place the live widget; desktop has no home screen. */
    fun requestLiveWidget()
    /** Desktop-only: whether developer tools (like Phone Preview) are enabled via BAKI_DEV=1 or -Dbaki.dev=true. */
    fun devToolsEnabled(): Boolean
    /** Desktop-only: launch the isolated interactive phone preview process. */
    fun openPhonePreview()
    /** Ask for the media permission needed to read the current wallpaper bitmap. */
    fun requestAtmosphereAccess()
    /** Short, non-blocking feedback (a Toast on Android, a log line on desktop). */
    fun notice(text: String)
}

/** Notification actions arrive as intents; the UI drains this (state, so Compose reacts). */
object BakiIntents {
    var pending by mutableStateOf<String?>(null)
        internal set

    fun deliver(action: String) { pending = action }
}

/** Update platform system bar icon brightness and recent-apps task surface color to match the resolved theme. */
@androidx.compose.runtime.Composable
expect fun PlatformSystemBars(dark: Boolean, surfaceArgb: Int = 0)

/** True when the OS itself requests reduced/disabled animations (e.g. Android ANIMATOR_DURATION_SCALE == 0). */
@androidx.compose.runtime.Composable
expect fun platformReducedMotion(): Boolean
