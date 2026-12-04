package ru.mygrafik.app.domain

import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class PayrollTest {
    private val month = YearMonth.of(2026, 12)
    private fun shifts(minutes: Int, rate: Long = 50_000, period: YearMonth = month): List<Shift> {
        var remaining = minutes
        return buildList {
            while (remaining > 0) {
                val duration = minOf(remaining, 8 * 60)
                val time = ShiftTime(0, duration, 0, false, rate)
                add(Shift(period.atDay(size + 1), time, time))
                remaining -= duration
            }
        }
    }

    private fun pay(minutes: Int, rules: BonusRules) =
        calculatePayroll(month, shifts(minutes), mapOf(month to rules))

    @Test fun flyerExampleAt160Hours() {
        val pay = pay(160 * 60, BonusRules(true, Availability.ANY, 160 * 60))
        assertEquals(8_000_000L, pay.worked.earningsKopecks)
        assertEquals(1_200_000L, pay.reliability)
        assertEquals(1_700_000L, pay.availability)
        assertEquals(10_900_000L, pay.grossKopecks)
        assertEquals(1_417_000L, pay.taxKopecks!!)
        assertEquals(9_483_000L, pay.netKopecks!!)
    }

    @Test fun reliabilityNeedsEligibilityAndFiftyPaidHours() {
        val rules = BonusRules(reliabilityEligible = true)
        assertEquals(0L, pay(50 * 60 - 1, rules).reliability)
        assertEquals(375_000L, pay(50 * 60, rules).reliability)
        assertEquals(0L, pay(51 * 60, BonusRules()).reliability)
        val rows = shifts(50 * 60).toMutableList()
        val last = rows.removeAt(rows.lastIndex)
        rows += last.copy(fact = last.fact!!.copy(breakMinutes = 1))
        rows += last.copy(date = last.date.plusDays(1), fact = null)
        assertEquals(0L, calculatePayroll(month, rows, mapOf(month to rules)).reliability)
    }

    @Test fun availabilityPaysProportionallyWithTwoHourToleranceAndCap() {
        for (option in listOf(Availability.ANY, Availability.FULL)) {
            val rules = BonusRules(availability = option, normMinutes = 160 * 60)
            assertEquals(0L, pay(0, rules).availability)
            assertEquals(option.limitKopecks / 2, pay(80 * 60, rules).availability)
            assertEquals((option.limitKopecks * 9479 + 4800) / 9600, pay(158 * 60 - 1, rules).availability)
            for (minutes in listOf(158 * 60, 158 * 60 + 1, 160 * 60, 170 * 60)) {
                assertEquals(option.limitKopecks, pay(minutes, rules).availability)
            }
        }
        assertThrows(IllegalArgumentException::class.java) { BonusRules(availability = Availability.ANY) }
    }

    @Test fun customTiersUsePaidMinutesAndHighestThresholdOrSum() {
        val rules = BonusRules(tiers = listOf(BonusTier(160, 300_000), BonusTier(80, 500_000)))
        assertEquals(0L, pay(80 * 60 - 1, rules).extra)
        assertEquals(500_000L, pay(80 * 60, rules).extra)
        assertEquals(500_000L, pay(160 * 60 - 1, rules).extra)
        assertEquals(300_000L, pay(160 * 60, rules).extra)
        assertEquals(800_000L, pay(160 * 60, rules.copy(tierMode = TierMode.SUM)).extra)
    }

    @Test fun allMarginalBracketsAndWholeRubleRounding() {
        val cutoffs = mapOf(2_400_000L to 312_000L, 5_000_000L to 702_000L,
            20_000_000L to 3_402_000L, 50_000_000L to 9_402_000L, 50_000_100L to 9_402_022L)
        for ((gross, tax) in cutoffs) assertEquals(tax * 100, annualTaxKopecks(gross * 100))
        assertEquals(0L, annualTaxKopecks(384))
        assertEquals(100L, annualTaxKopecks(385))
    }

    @Test fun monthlyTaxIncludesEarlierBonusesAndResetsInJanuary() {
        val november = month.minusMonths(1)
        val months = shifts(60, 239_000_000, november) + shifts(60, 1_000_000)
        val rules = mapOf(november to BonusRules(tiers = listOf(BonusTier(1, 2_000_000))))
        val december = calculatePayroll(month, months, rules)
        assertEquals(150_000L, december.taxKopecks!!)
        val january = month.plusMonths(1)
        assertEquals(130_000L, calculatePayroll(january, months + shifts(60, 1_000_000, january), rules).taxKopecks!!)
        assertNull(calculatePayroll(YearMonth.of(2024, 12), emptyList(), emptyMap()).taxKopecks)
    }

    @Test fun monthThatCrossesThresholdUsesBothRates() {
        val months = shifts(60, 239_000_000, month.minusMonths(1)) + shifts(60, 3_000_000)
        assertEquals(430_000L, calculatePayroll(month, months, emptyMap()).taxKopecks!!)
    }
}
