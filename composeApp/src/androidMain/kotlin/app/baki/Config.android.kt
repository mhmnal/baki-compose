package app.baki

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The laptop's LAN address: the phone has never been able to reach 127.0.0.1 here. */
actual val defaultServerUrl: String
    get() = if (AppCtx.ctx?.packageName?.endsWith(".verify") == true) "" else "http://192.168.1.18:8787"
actual fun todayIso(): String =
    Instant.fromEpochMilliseconds(System.currentTimeMillis())
        .toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()
