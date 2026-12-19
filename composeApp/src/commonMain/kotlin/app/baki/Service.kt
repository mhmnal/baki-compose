package app.baki

/** Last logged service and the user-set next target. No interval is inferred. */
data class ServiceInfo(
    val last: Entry?,
    val latestOdo: Int?,
    val targetKm: Int?,
    val targetOn: String?,
) {
    val remainingKm: Int? get() = if (targetKm != null && latestOdo != null) targetKm - latestOdo else null
    val overdue: Boolean get() = (remainingKm != null && remainingKm!! <= 0) ||
        (!targetOn.isNullOrBlank() && targetOn < todayIso())
}

/** Maintenance/repair history, newest first. There is no inferred service interval here. */
fun serviceHistory(store: Store, limit: Int = 5): List<Entry> =
    store.entries
        .filter { it.cat == "maintenance" }
        .sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.loggedAt.ifBlank { it.updated } })
        .take(limit)

fun serviceInfo(store: Store, baseOdo: Int? = null, baseOn: String? = null): ServiceInfo {
    val last = store.entries
        .filter { it.cat == "maintenance" }
        .maxWithOrNull(compareBy<Entry> { it.date }.thenBy { it.loggedAt.ifBlank { it.updated } })
    val entryOdos = store.entries
        .filter { baseOn == null || it.date >= baseOn }
        .mapNotNull { it.odo?.takeIf { o -> o > 0 } }
    val readingOdos = store.odometerReadings
        .filter { baseOn == null || it.date >= baseOn }
        .mapNotNull { it.km.toInt().takeIf { o -> o > 0 } }
    val shiftOdos = store.shifts
        .filter { baseOn == null || it.date >= baseOn }
        .mapNotNull { it.odoEnd?.toInt()?.takeIf { o -> o > 0 } }
    val latestOdo = (listOfNotNull(baseOdo?.takeIf { it > 0 }) + entryOdos + readingOdos + shiftOdos).maxOrNull()
    return ServiceInfo(
        last = last,
        latestOdo = latestOdo,
        targetKm = store.settings.nextServiceKm,
        targetOn = store.settings.nextServiceOn,
    )
}
