package app.baki

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs

enum class StatementImportOutcome { IMPORTED, ALREADY, CONFLICT, BLOCKED }

data class StatementFieldChange(val label: String, val before: String, val after: String)

data class StatementConflict(
    val existing: Statement,
    val incoming: Statement,
    val changes: List<StatementFieldChange>,
)

private fun money(v: Double): String = "RM ${"%.2f".format(v)}"
private fun sameMoney(a: Double, b: Double): Boolean = abs(a - b) < 0.0001

/** Material fields only; timestamps and parser metadata do not count as a change. */
fun statementChanges(existing: Statement, incoming: Statement): List<StatementFieldChange> {
    val fields = mutableListOf(
        Triple("Weekly payout", existing.weekly, incoming.weekly),
        Triple("Income", existing.income, incoming.income),
        Triple("Deductions", existing.deductions, incoming.deductions),
        Triple("Transport net", existing.transportNet, incoming.transportNet),
        Triple("Delivery net", existing.deliveryNet, incoming.deliveryNet),
        Triple("Pickup fares", existing.pickupFares, incoming.pickupFares),
        Triple("Trip fares", existing.tripFares, incoming.tripFares),
        Triple("Other income", existing.otherIncome, incoming.otherIncome),
        Triple("Other payments", existing.otherPayments, incoming.otherPayments),
        Triple("Incentives", existing.incentives, incoming.incentives),
        Triple("Tips", existing.tips, incoming.tips),
    )
    // Parser leaves netGsf / netGsfRate / deliveryIncentive at 0.0; Repo.saveStatement preserves
    // manually-entered values when incoming is 0.0, so don't raise false conflicts on re-import.
    if (incoming.netGsf > 0.0 || existing.netGsf == 0.0) {
        fields += Triple("Net GSF", existing.netGsf, incoming.netGsf)
    }
    if (incoming.deliveryIncentive > 0.0 || existing.deliveryIncentive == 0.0) {
        fields += Triple("Delivery incentive", existing.deliveryIncentive, incoming.deliveryIncentive)
    }
    val out = mutableListOf<StatementFieldChange>()
    for ((label, before, after) in fields) {
        if (!sameMoney(before, after)) out += StatementFieldChange(label, money(before), money(after))
    }
    if (incoming.netGsfRate > 0.0 && !sameMoney(existing.netGsfRate, incoming.netGsfRate)) {
        out += StatementFieldChange("Net GSF rate", "${"%.2f".format(existing.netGsfRate)}%", "${"%.2f".format(incoming.netGsfRate)}%")
    }
    if (existing.insuranceCount != incoming.insuranceCount) {
        out += StatementFieldChange(
            "Insurance charges",
            existing.insuranceCount?.toString() ?: "—",
            incoming.insuranceCount?.toString() ?: "—",
        )
    }
    return out
}

fun sameStatement(existing: Statement, incoming: Statement): Boolean = statementChanges(existing, incoming).isEmpty()

/** A same-week replacement waits here until the user confirms it. */
object StatementImportGate {
    var queue by mutableStateOf<List<StatementConflict>>(emptyList())
        private set

    fun enqueue(conflict: StatementConflict) {
        if (queue.any { it.incoming.weekStart == conflict.incoming.weekStart && it.changes == conflict.changes }) return
        queue = queue + conflict
    }

    fun pop() {
        queue = queue.drop(1)
    }
}

suspend fun stageStatementImport(repo: BakiRepo, incoming: Statement): StatementImportOutcome {
    val existing = repo.store.statements[incoming.weekStart]
    return when {
        existing == null -> {
            if (repo.saveStatement(incoming)) StatementImportOutcome.IMPORTED
            else StatementImportOutcome.BLOCKED
        }
        sameStatement(existing, incoming) -> StatementImportOutcome.ALREADY
        else -> {
            StatementImportGate.enqueue(StatementConflict(existing, incoming, statementChanges(existing, incoming)))
            StatementImportOutcome.CONFLICT
        }
    }
}
