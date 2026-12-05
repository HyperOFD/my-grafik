package ru.mygrafik.app.domain

import java.time.YearMonth

enum class Availability(val limitKopecks: Long) {
    NONE(0), ANY(1_700_000), FULL(1_000_000)
}

/** Eligibility and the production-calendar norm refer to this particular month. */
data class BonusRules(
    val reliabilityEligible: Boolean = false,
    val availability: Availability = Availability.NONE,
    val normMinutes: Int = 0,
) {
    init {
        require(normMinutes in 0..(744 * 60) && (availability == Availability.NONE || normMinutes > 0)) {
            "Укажите норму часов за месяц"
        }
    }
}

data class Payroll(
    val worked: WorkTotals,
    val reliability: Long,
    val availability: Long,
    val taxKopecks: Long?,
) {
    val grossKopecks: Long get() = worked.totalKopecks + reliability + availability
    val netKopecks: Long? get() = taxKopecks?.let { grossKopecks - it }
}

private fun monthlyPay(totals: WorkTotals, rules: BonusRules): Payroll {
    val minutes = totals.paidMinutes
    val reliability = if (rules.reliabilityEligible && minutes >= 50 * 60) {
        (totals.baseKopecks * 15 + 50) / 100
    } else 0L
    val availability = when {
        rules.availability == Availability.NONE || minutes == 0 -> 0L
        minutes >= rules.normMinutes - 120 -> rules.availability.limitKopecks
        else -> (rules.availability.limitKopecks * minutes + rules.normMinutes / 2) / rules.normMinutes
    }
    return Payroll(totals, reliability, availability, null)
}

// Annual ordinary employment income of a Russian tax resident, from 2025.
// Values are kopecks. Round the total to whole rubles once, after all brackets.
private val taxBrackets = listOf(
    240_000_000L to 13, 500_000_000L to 15, 2_000_000_000L to 18,
    5_000_000_000L to 20, Long.MAX_VALUE to 22,
)

internal fun annualTaxKopecks(income: Long): Long {
    var lower = 0L
    var tax = 0L
    for ((upper, percent) in taxBrackets) {
        if (income <= lower) break
        tax += (minOf(upper, income) - lower) * percent
        lower = upper
    }
    return ((tax + 5_000) / 10_000) * 100
}

fun calculatePayroll(month: YearMonth, shifts: List<Shift>, rules: Map<YearMonth, BonusRules>): Payroll {
    val byMonth = mutableMapOf<YearMonth, WorkTotals>()
    fun add(period: YearMonth, totals: WorkTotals) {
        if (period.year == month.year && period <= month) {
            byMonth[period] = (byMonth[period] ?: WorkTotals()) + totals
        }
    }
    for (shift in shifts) {
        val time = shift.fact ?: continue
        val period = YearMonth.from(shift.date)
        if (time.overnight && shift.date.dayOfMonth == period.lengthOfMonth()) {
            val firstDay = time.totalsUntil(MINUTES_PER_DAY)
            add(period, firstDay)
            add(period.plusMonths(1), time.totals - firstDay)
        } else {
            add(period, time.totals)
        }
    }
    fun payFor(period: YearMonth) = monthlyPay(byMonth[period] ?: WorkTotals(), rules[period] ?: BonusRules())
    val current = payFor(month)
    if (month.year < 2025) return current
    val earlier = byMonth.keys.filter { it < month }.sumOf { payFor(it).grossKopecks }
    return current.copy(taxKopecks = annualTaxKopecks(earlier + current.grossKopecks) - annualTaxKopecks(earlier))
}
