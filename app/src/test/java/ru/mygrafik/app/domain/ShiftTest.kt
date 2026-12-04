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
        assertEquals(2L, ShiftTime(0, 1, 0, false, 100).earningsKopecks)
        assertEquals(1L, ShiftTime(0, 1, 0, false, 30).earningsKopecks)
    }
    @Test fun factsOnlyContributeToTotals() {
        val date = LocalDate.of(2026, 11, 1)
        val shifts = listOf(Shift(date, time()), Shift(date.plusDays(1), time(), time(rate = 60_000)))
        assertEquals(MonthTotals(450, 450_000), shifts.actualTotals())
    }
    @Test fun zeroRateAndFullUnpaidBreakAreAllowed() {
        time(pause = 480, rate = 0).validate()
        assertEquals(0L, time(pause = 480).earningsKopecks)
    }
    @Test fun overnightAndZeroLengthShiftsAreRejected() {
        listOf(ShiftTime(1200, 480, 0, false, 500), ShiftTime(500, 500, 0, false, 500))
            .forEach { assertThrows(IllegalArgumentException::class.java) { it.validate() } }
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
