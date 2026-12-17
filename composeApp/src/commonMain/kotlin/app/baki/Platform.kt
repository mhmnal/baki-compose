package app.baki

/** Small platform shims so the domain code stays common. */
expect fun nowMillis(): Long
expect fun nowIso(): String

/** Cryptographically secure random bytes, hex encoded. */
expect fun secureRandomHex(bytes: Int): String

/** True on Android 12+ where Material You wallpaper palettes are available. */
expect fun supportsDynamicColor(): Boolean

/** Platform Material You dynamic color scheme, or null when unsupported. */
@androidx.compose.runtime.Composable
expect fun platformDynamicColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme?

/** Short human-readable device name sent in X-Baki-Device for server health diagnostics. */
expect fun platformDeviceLabel(): String
