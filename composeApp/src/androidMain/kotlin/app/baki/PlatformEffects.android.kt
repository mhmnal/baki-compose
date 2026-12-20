package app.baki

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

actual object PlatformEffects {
    actual fun reliabilityStatus(): ReliabilityStatus {
        val ctx = AppCtx.ctx ?: return ReliabilityStatus(true, false, true)
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val active = runCatching { nm.activeNotifications.any { it.id == LiveShiftService.NOTIF_ID } }.getOrDefault(false)
        val allowed = NotificationManagerCompat.from(ctx).areNotificationsEnabled()
        val power = ctx.getSystemService(android.os.PowerManager::class.java)
        val unrestricted = runCatching { power.isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false)
        return ReliabilityStatus(allowed, active, unrestricted)
    }

    actual fun openBatterySettings() {
        val ctx = AppCtx.ctx ?: return
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }


    @Suppress("unused")
    private fun vibrate(ms: Long, amplitude: Int) {
        val ctx = AppCtx.ctx ?: return
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!v.hasVibrator()) return
        // a missing permission must never break a data operation
        runCatching { v.vibrate(VibrationEffect.createOneShot(ms, amplitude)) }
    }

    actual fun liveChanged(startMs: Long?, totalCents: Long) {
        val ctx = AppCtx.ctx ?: return
        if (startMs == null) LiveShiftService.stop(ctx)
        else {
            MainActivity.requestLiveNotificationPermission()
            LiveShiftService.update(ctx, startMs, totalCents)
        }
        // the live widget mirrors the shift: start, pause, payout and end all land here
        BakiLiveWidget.refresh(ctx)
        BakiWidget.refresh(ctx)
        BakiPebbleWidget.refresh(ctx)
        BakiPulseWidget.refresh(ctx)
    }

    actual fun exportFile(name: String, mime: String, content: String): Boolean {
        val ctx = AppCtx.ctx ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = ctx.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Downloads stream unavailable")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    true
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                    false
                }
            } else {
                val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: ctx.filesDir
                dir.mkdirs()
                val file = java.io.File(dir, name)
                file.writeText(content)
                file.length() > 0L
            }
        }.getOrDefault(false)
    }

    actual fun portableBackupExists(): Boolean {
        val ctx = AppCtx.ctx ?: return false
        return runCatching {
            val resolver = ctx.contentResolver
            val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf("%baki-%backup%"),
                null,
            )?.use { c -> c.moveToFirst() } ?: false
        }.getOrDefault(false)
    }

    actual fun dataChanged() {
        AppCtx.ctx?.let {
            BakiWidget.refresh(it)
            BakiLiveWidget.refresh(it)
            BakiPebbleWidget.refresh(it)
            BakiPulseWidget.refresh(it)
        }
    }
    actual fun log(msg: String) { android.util.Log.i("BakiLive", msg) }
    actual fun haptic(kind: Haptic) {
        val ctx = AppCtx.ctx ?: return
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        if (!v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val composed = when (kind) {
                    Haptic.SegmentTick -> if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f)
                            .compose()
                    } else null
                    Haptic.ToggleOn -> if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.75f)
                            .compose()
                    } else null
                    Haptic.ToggleOff -> if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_FALL, 0.65f)
                            .compose()
                    } else null
                    Haptic.Confirm -> if (
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        v.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_CLICK,
                            VibrationEffect.Composition.PRIMITIVE_THUD,
                        )
                    ) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.60f, 45)
                            .compose()
                    } else null
                    Haptic.Warn -> if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f)
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.90f, 65)
                            .compose()
                    } else null
                    Haptic.Tick -> if (v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)) {
                        VibrationEffect.startComposition()
                            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.70f)
                            .compose()
                    } else null
                }
                if (composed != null) {
                    v.vibrate(composed)
                } else {
                    val effect = when (kind) {
                        Haptic.Tick, Haptic.SegmentTick, Haptic.ToggleOff -> VibrationEffect.EFFECT_TICK
                        Haptic.Confirm, Haptic.ToggleOn -> VibrationEffect.EFFECT_CLICK
                        Haptic.Warn -> VibrationEffect.EFFECT_DOUBLE_CLICK
                    }
                    v.vibrate(VibrationEffect.createPredefined(effect))
                }
            } else {
                val ms = when (kind) {
                    Haptic.Tick, Haptic.SegmentTick -> 8L
                    Haptic.ToggleOn, Haptic.ToggleOff -> 10L
                    Haptic.Confirm -> 20L
                    Haptic.Warn -> 12L
                }
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    actual fun tapFeedback() = haptic(Haptic.Tick)
    actual fun successFeedback() = haptic(Haptic.Confirm)

    actual fun printStatement(html: String) {}

    actual fun requestAtmosphereAccess() = MainActivity.requestAtmosphereAccess()

    actual fun notice(text: String) {
        val ctx = AppCtx.ctx ?: return
        runCatching {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(ctx, text, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }


    actual fun devToolsEnabled(): Boolean = false
    actual fun openPhonePreview() {}

    actual fun requestLiveWidget() {
        val ctx = AppCtx.ctx ?: return
        runCatching {
            val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
            if (!mgr.isRequestPinAppWidgetSupported) return
            val provider = android.content.ComponentName(ctx, BakiLiveWidget::class.java)
            mgr.requestPinAppWidget(provider, null, null)
        }
    }
}

@androidx.compose.runtime.Composable
actual fun PlatformSystemBars(dark: Boolean, surfaceArgb: Int) {
    val activity = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    androidx.compose.runtime.SideEffect {
        val act = activity ?: return@SideEffect
        val c = androidx.core.view.WindowCompat.getInsetsController(act.window, act.window.decorView)
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
        if (surfaceArgb != 0) {
            runCatching {
                val opaque = surfaceArgb or (0xFF shl 24)
                val desc = if (android.os.Build.VERSION.SDK_INT >= 33) {
                    android.app.ActivityManager.TaskDescription.Builder()
                        .setPrimaryColor(opaque)
                        .build()
                } else {
                    @Suppress("DEPRECATION")
                    android.app.ActivityManager.TaskDescription(null, 0, opaque)
                }
                act.setTaskDescription(desc)
            }
        }
    }
}

@androidx.compose.runtime.Composable
actual fun platformReducedMotion(): Boolean {
    val ctx = AppCtx.ctx ?: return false
    return runCatching {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}
