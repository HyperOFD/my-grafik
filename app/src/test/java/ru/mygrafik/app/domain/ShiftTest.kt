package ru.mygrafik.app.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ShiftTest {
    private fun time(paid: Boolean = false, pause: Int = 30, rate: Long = 50_000) =
        ShiftTime(9 * 60, 17 * 60, pause, paid, rate)

    @Test fun unpaidBreakReducesHoursAndPay() {
        val shift = time()
        shift.validate()
        assertEquals(450, shift.paidMinutes)
        assertEquals(375_000L, shift.earningsKopecks)
    }
    @Test fun paidBreakDoesNotReducePay() {
        assertEquals(480, time(paid = true).paidMinutes)
        assertEquals(400_000L, time(paid = true).earningsKopecks)
    }
    @Test fun moneyRoundsOncePerShiftToNearestKopeck() {
        assertEquals(2L, ShiftTime(600, 601, 0, false, 100).earningsKopecks)
        assertEquals(1L, ShiftTime(600, 601, 0, false, 30).earningsKopecks)
    }
    @Test fun factsOnlyContributeToTotals() {
        val date = LocalDate.of(2026, 11, 1)
        val shifts = listOf(Shift(date, time()), Shift(date.plusDays(1), time(), time(rate = 60_000)))
        assertEquals(WorkTotals(450, 450_000), calculatePayroll(java.time.YearMonth.from(date), shifts, emptyMap()).worked)
    }
    @Test fun zeroRateAndFullUnpaidBreakAreAllowed() {
        time(pause = 480, rate = 0).validate()
        assertEquals(0L, time(pause = 480).earningsKopecks)
    }
    @Test fun nightWindowIsHalfOpenAndChargedInMinutes() {
        val shift = ShiftTime(22 * 60, 6 * 60, 0, false, 50_000)
        shift.validate()
        assertTrue(shift.overnight)
        assertEquals(WorkTotals(480, 400_000, 120, 20_000, 360, 120_000), shift.totals)
        assertEquals(540_000L, shift.earningsKopecks)
        assertEquals(0, shift.copy(startMinute = 360, endMinute = 1320).totals.nightMinutes)
        assertEquals(1, shift.copy(startMinute = 359, endMinute = 361).totals.nightMinutes)
        assertEquals(1, shift.copy(startMinute = 1319, endMinute = 1321).totals.nightMinutes)
        assertEquals(479, shift.copy(startMinute = 23 * 60, endMinute = 23 * 60 - 1).totals.nightMinutes)
        assertThrows(IllegalArgumentException::class.java) { shift.copy(endMinute = shift.startMinute).validate() }
    }

    @Test fun unpaidBreakIsSubtractedWhereItOccurredAndHigherPremiumIsHonoured() {
        val shift = ShiftTime(20 * 60, 8 * 60, 60, false, 50_000, 21 * 60, 4_000)
        assertEquals(WorkTotals(660, 550_000, 120, 40_000, 360, 120_000), shift.totals)
        assertEquals(450, shift.copy(breakStartMinute = 21 * 60 + 30).totals.nightMinutes)
        assertEquals(420, shift.copy(breakStartMinute = 60).totals.nightMinutes)
        assertEquals(420, shift.copy(breakStartMinute = null).totals.nightMinutes)
        assertEquals(480, shift.copy(paidBreak = true, breakStartMinute = 60).totals.nightMinutes)
        assertThrows(IllegalArgumentException::class.java) { shift.copy(eveningBasisPoints = 1999).validate() }
        assertThrows(IllegalArgumentException::class.java) { shift.copy(breakStartMinute = 7 * 60 + 1).validate() }
    }

    @Test fun midnightChangesThePremiumEvenForShiftsStartingAfterMidnight() {
        val time = ShiftTime(22 * 60, 0, 0, false, 50_000)
        assertEquals(20_000L, time.totals.nightKopecks)
        assertEquals(120_000L, time.copy(startMinute = 0, endMinute = 360).totals.nightKopecks)
        assertEquals(0L, time.copy(startMinute = 360, endMinute = 1320).totals.nightKopecks)
        assertEquals(150_000L, time.copy(startMinute = 0, endMinute = 360, morningBasisPoints = 5000).totals.nightKopecks)
        assertThrows(IllegalArgumentException::class.java) { time.copy(morningBasisPoints = 1999).validate() }
    }

    @Test fun invalidMinutesAndBreaksAreRejected() {
        listOf(time(pause = -1), time(pause = 481), time().copy(startMinute = -1), time().copy(endMinute = 1440))
            .forEach { assertThrows(IllegalArgumentException::class.java) { it.validate() } }
    }
    @Test fun excessiveRateIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { time(rate = Long.MAX_VALUE).validate() }
    }
    @Test fun ratesUseExactDecimalParsing() {
        assertEquals(45_050L, parseRateKopecks("450,50"))
        assertEquals(45_001L, parseRateKopecks("450.01"))
        assertEquals(0L, parseRateKopecks("0"))
        assertEquals(1_000_000_000L, parseRateKopecks("10000000"))
    }
    @Test fun malformedOrOverpreciseRatesAreRejected() {
        listOf("", "-1", "NaN", "1e3", "500.001", "10000000.01", "1.2.3").forEach {
            assertNull("Should reject: $it", parseRateKopecks(it))
        }
    }
}
