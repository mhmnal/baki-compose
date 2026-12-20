package app.baki

/**
 * Parses a Grab weekly driver statement ("Penyata Pemandu" / "Driver Statement").
 *
 * The statement carries two sides: income (fare breakdown) and deductions (daily insurance, service
 * fees). Tolls are **not** a line item — Grab folds the reimbursement into the fare — so the parser
 * never invents one. English and Bahasa Malaysia labels are both accepted, in both position-sorted
 * (`Penerangan Jumlah` inline) and unsorted split-column PDF extraction layouts.
 */
object StatementParse {

    private val MONTHS = mapOf(
        "januari" to 1, "februari" to 2, "mac" to 3, "april" to 4, "mei" to 5, "jun" to 6,
        "julai" to 7, "ogos" to 8, "september" to 9, "oktober" to 10, "november" to 11, "disember" to 12,
        "january" to 1, "february" to 2, "march" to 3, "may" to 5, "june" to 6, "july" to 7,
        "august" to 8, "october" to 10, "december" to 12,
    )

    private fun num(raw: String): Double? =
        raw.replace(",", "").replace("RM", "", ignoreCase = true).replace(" ", "").trim().toDoubleOrNull()

    /** "26 Oktober, 2026 - 1 November, 2026" → "2026-10-26". */
    fun weekStart(text: String): String? {
        val m = Regex(
            """(\d{1,2})\s+([A-Za-z]+)\s*,?\s*(\d{4})\s*[-–—]\s*(\d{1,2})\s+([A-Za-z]+)\s*,?\s*(\d{4})""",
        ).find(text) ?: return null
        val (day, month, year) = m.destructured
        val mo = MONTHS[month.lowercase()] ?: return null
        val iso = "%04d-%02d-%02d".format(year.toInt(), mo, day.toInt())
        return iso.takeIf(::isValidIsoDate)
    }

    private val MONEY_RE = Regex("""-\s*(?:RM\s*)?\d[\d,]*\.\d{2}|\d[\d,]*\.\d{2}""", RegexOption.IGNORE_CASE)
    private val PURE_MONEY_RE = Regex("""^(?:-\s*)?(?:RM\s*)?\d[\d,]*\.\d{2}$""", RegexOption.IGNORE_CASE)

    private fun isAmountHeader(line: String): Boolean {
        val lower = line.lowercase()
        return lower == "jumlah" || lower == "amount"
    }

    private fun isDescriptionHeader(line: String): Boolean {
        val lower = line.lowercase()
        return lower == "penerangan" || lower == "description"
    }

    private fun isWeeklyTotalLabel(line: String): Boolean {
        val lower = line.lowercase()
        return lower == "jumlah mingguan" || lower == "weekly total"
    }

    private fun isBreakdownHeading(line: String): Boolean {
        val lower = line.lowercase()
        return lower == "butiran pendapatan" || lower == "earnings breakdown" || lower == "income details"
    }

    /**
     * Unsorted PDFBox extraction (`sortByPosition = false`) emits Grab's two-column
     * `Butiran pendapatan` table as two stacked blocks: `Jumlah` + N money values, followed by
     * `Butiran pendapatan` + `Penerangan` + N label rows ending at `Jumlah Mingguan` (or labels
     * first, then amounts). Pair those columns back into `"<label> <value>"` rows so both sorted
     * and unsorted extractors produce identical results.
     */
    private fun pairSplitBreakdownColumns(lines: List<String>): List<String> {
        // Pattern A: Jumlah -> [money...] -> (Butiran pendapatan) -> Penerangan -> [labels... Jumlah Mingguan]
        for (i in lines.indices) {
            if (!isAmountHeader(lines[i])) continue
            var j = i + 1
            while (j < lines.size && PURE_MONEY_RE.matches(lines[j])) j++
            val values = lines.subList(i + 1, j)
            if (values.size < 3) continue
            var k = j
            while (k < lines.size && k <= j + 2 && isBreakdownHeading(lines[k])) k++
            if (k >= lines.size || !isDescriptionHeader(lines[k])) continue
            val labelStart = k + 1
            val endOffset = lines.subList(labelStart, lines.size).indexOfFirst(::isWeeklyTotalLabel)
            if (endOffset < 0) continue
            val labelEnd = labelStart + endOffset + 1
            val labels = lines.subList(labelStart, labelEnd)
            if (labels.size == values.size) {
                val paired = labels.zip(values) { label, value -> "$label $value" }
                return buildList {
                    addAll(lines.subList(0, i))
                    addAll(paired)
                    addAll(lines.subList(labelEnd, lines.size))
                }
            }
        }
        // Pattern B: Penerangan -> [labels... Jumlah Mingguan] -> Jumlah -> [money...]
        for (i in lines.indices) {
            if (!isDescriptionHeader(lines[i])) continue
            val labelStart = i + 1
            val endOffset = lines.subList(labelStart, lines.size).indexOfFirst(::isWeeklyTotalLabel)
            if (endOffset < 0) continue
            val labelEnd = labelStart + endOffset + 1
            val labels = lines.subList(labelStart, labelEnd)
            var j = labelEnd
            while (j < lines.size && j <= labelEnd + 2 && !isAmountHeader(lines[j])) j++
            if (j >= lines.size || !isAmountHeader(lines[j])) continue
            var k = j + 1
            while (k < lines.size && PURE_MONEY_RE.matches(lines[k])) k++
            val values = lines.subList(j + 1, k)
            if (labels.size == values.size) {
                val paired = labels.zip(values) { label, value -> "$label $value" }
                return buildList {
                    addAll(lines.subList(0, i))
                    addAll(paired)
                    addAll(lines.subList(k, lines.size))
                }
            }
        }
        return lines
    }

    /** Limit summary label scanning to lines before per-incentive/tip/booking detail tables. */
    private fun summaryLines(lines: List<String>): List<String> {
        val cut = lines.indexOfFirst { line ->
            val lower = line.lowercase()
            val hasMoney = MONEY_RE.containsMatchIn(line)
            (!hasMoney && (lower == "insentif" || lower == "incentives" || lower == "tip" || lower == "tips")) ||
                lower.startsWith("tidak layak") ||
                lower.startsWith("ineligible") ||
                lower.contains("id insentif") ||
                lower.contains("incentive id") ||
                lower.startsWith("tarikh / masa") ||
                lower.startsWith("date / time") ||
                lower.startsWith("butiran tempahan") ||
                lower.startsWith("booking details") ||
                lower.startsWith("pengeluaran wang") ||
                lower.startsWith("withdrawals")
        }
        return if (cut > 0) lines.take(cut) else lines
    }

    /** The last money amount on the first matching line whose label matches one of [labels]. */
    private fun amountAfter(lines: List<String>, wordBoundary: Boolean = false, vararg labels: String): Double? {
        val matchers = labels.map { lbl ->
            if (wordBoundary) Regex("""\b${Regex.escape(lbl)}\b""", RegexOption.IGNORE_CASE) else null
        }
        for (line in lines) {
            val lower = line.lowercase()
            val hit = if (wordBoundary) matchers.any { it!!.containsMatchIn(line) }
            else labels.any { lower.contains(it.lowercase()) }
            if (hit) {
                val amount = MONEY_RE.findAll(line).lastOrNull()?.value ?: continue
                return num(amount)
            }
        }
        return null
    }

    /**
     * null when the text is not a statement (no week range or no income total), so the importer can say
     * "that doesn't look like a Grab statement" instead of saving zeros.
     */
    fun parse(text: String): Statement? {
        val normalised = text.replace('\u00A0', ' ')
        val rawLines = normalised.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val lines = pairSplitBreakdownColumns(rawLines)
        val summary = summaryLines(lines)
        val start = weekStart(normalised) ?: return null

        val income = amountAfter(summary, false, "Jumlah Pendapatan", "Total Income")
            ?: amountAfter(lines, false, "Jumlah Pendapatan", "Total Income")
        val weekly = amountAfter(summary, false, "Jumlah Mingguan", "Weekly Total")
            ?: amountAfter(lines, false, "Jumlah Mingguan", "Weekly Total")
        if (income == null && weekly == null) return null

        val deductions = amountAfter(summary, false, "Jumlah Penolakan", "Total Deductions")
            ?: amountAfter(lines, false, "Jumlah Penolakan", "Total Deductions")
        // two labels for the same daily charge: the newer "Grab Daily E-hailing Insurance-<date>" and
        // the older "ZTM GRAB DAILY INSURANCE DEDUCT"
        val insurance = Regex(
            """Grab Daily E-hailing Insurance|ZTM GRAB DAILY INSURANCE DEDUCT""",
            RegexOption.IGNORE_CASE,
        ).findAll(normalised).count()

        fun amount(vararg labels: String) = amountAfter(summary, false, *labels) ?: 0.0

        return Statement(
            weekStart = start,
            rangeText = Regex("""\d{1,2}\s+[A-Za-z]+\s*,?\s*\d{4}\s*[-–—]\s*\d{1,2}\s+[A-Za-z]+\s*,?\s*\d{4}""")
                .find(normalised)?.value ?: "",
            income = income ?: weekly ?: 0.0,
            deductions = deductions ?: 0.0,
            weekly = weekly ?: ((income ?: 0.0) + (deductions ?: 0.0)),
            transportNet = amount("Pendapatan bersih pengangkutan", "Transport Net Income", "Transport net"),
            deliveryNet = amount("Pendapatan bersih penghantaran", "Delivery Net Income", "Delivery net"),
            pickupFares = amount("Tambang pengambilan", "Pickup Fares", "Pickup fares"),
            tripFares = amount("Tambang perjalanan", "Trip Fares", "Trip fares"),
            otherIncome = amount("Pendapatan lain", "Other Income", "Other income"),
            otherPayments = amount("Bayaran lain-lain", "Other payments", "Other Payments"),
            incentives = amountAfter(summary, true, "Insentif", "Incentives") ?: 0.0,
            tips = amountAfter(summary, true, "Tip", "Tips") ?: 0.0,
            insuranceCount = insurance,
            // the statement must balance: gross income plus (negative) deductions equals the weekly payout
            consistent = weekly != null && deductions != null &&
                kotlin.math.abs((income ?: 0.0) + deductions - weekly) < 0.02,
            importedAt = nowIso(),
        )
    }
}
