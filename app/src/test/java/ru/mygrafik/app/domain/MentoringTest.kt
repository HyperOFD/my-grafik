package ru.mygrafik.app.domain

import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MentoringTest {
    private val month = YearMonth.of(2026, 12)
    private val day = ShiftTime(9 * 60, 18 * 60, 0, false, 35_000,
        mentoring = Mentoring(9 * 60, 14 * 60, 45_000))

    @Test fun fiveOfNineHoursUseTheMentorRateOnce() {
        day.validate()
        assertEquals(WorkTotals(540, 365_000, mentoringMinutes = 300, mentoringKopecks = 50_000), day.totals)
        assertEquals(140_000L, day.ordinaryPayKopecks)
        assertEquals(225_000L, day.totals.baseKopecks - day.ordinaryPayKopecks)
        assertEquals(365_000L, day.earningsKopecks)
    }

    @Test fun onlyTheOverlappingPartOfAnUnpaidBreakReducesMentoring() {
        val time = day.copy(breakMinutes = 30, breakStartMinute = 13 * 60 + 45)
        time.validate()
        assertEquals(WorkTotals(510, 345_000, mentoringMinutes = 285, mentoringKopecks = 47_500), time.totals)
        assertEquals(day.totals, time.copy(paidBreak = true).totals)
    }

    @Test fun bothNightPremiumsUseTheRateOfEachPaidMinuteAcrossNewYear() {
        val time = ShiftTime(22 * 60, 3 * 60, 30, false, 50_000, breakStartMinute = 23 * 60 + 45,
            mentoring = Mentoring(23 * 60, 2 * 60, 70_000))
        time.validate()
        val shifts = listOf(Shift(month.atEndOfMonth(), time, time))
        val december = calculatePayroll(month, shifts, emptyMap()).worked
        val january = calculatePayroll(month.plusMonths(1), shifts, emptyMap()).worked
        // Each side of midnight includes one ordinary hour and 15 minutes of unpaid break.
        assertEquals(WorkTotals(105, 102_500, eveningMinutes = 105, eveningKopecks = 20_500,
            mentoringMinutes = 45, mentoringKopecks = 15_000), december)
        assertEquals(WorkTotals(165, 172_500, morningMinutes = 165, morningKopecks = 69_000,
            mentoringMinutes = 105, mentoringKopecks = 35_000), january)
        assertEquals(time.totals, december + january)
        assertEquals(364_500L, time.earningsKopecks)
    }

    @Test fun mentoringStartingAtMidnightRoundsCombinedWagesOnlyOnce() {
        val time = ShiftTime(1439, 1, 0, false, 35_010, mentoring = Mentoring(0, 1, 45_050))
        time.validate()
        val first = time.totalsUntil(MINUTES_PER_DAY)
        assertEquals(0, first.mentoringMinutes)
        assertEquals(1, (time.totals - first).mentoringMinutes)
        assertEquals(1_334L, time.totals.baseKopecks)
    }

    @Test fun reliabilityUsesConfirmedRatesAndExcludesNightPremiums() {
        val fact = ShiftTime(14 * 60, 0, 0, false, 35_000, mentoring = Mentoring(22 * 60, 0, 45_000))
        fact.validate()
        val shifts = (1..5).map { Shift(month.atDay(it), day, fact) } + Shift(month.atDay(6), day)
        val pay = calculatePayroll(month, shifts, mapOf(month to BonusRules(reliabilityEligible = true)))
        assertEquals(50 * 60, pay.worked.paidMinutes)
        assertEquals(10 * 60, pay.worked.mentoringMinutes)
        assertEquals(1_850_000L, pay.worked.baseKopecks)
        assertEquals(90_000L, pay.worked.nightKopecks)
        assertEquals(277_500L, pay.reliability)
        assertEquals(2_217_500L, pay.grossKopecks)
    }

    @Test fun mentoringMustFitTheShiftAndPayMoreThanTheOrdinaryRate() {
        val interval = day.mentoring!!
        listOf(
            interval.copy(startMinute = -1), interval.copy(endMinute = 1440),
            interval.copy(startMinute = day.startMinute - 1), interval.copy(endMinute = day.endMinute + 1),
            interval.copy(endMinute = interval.startMinute), interval.copy(endMinute = 60),
            interval.copy(rateKopecks = day.rateKopecks), interval.copy(rateKopecks = day.rateKopecks - 1),
            interval.copy(rateKopecks = ShiftTime.MAX_RATE_KOPECKS + 1),
        ).forEach { invalid ->
            assertThrows(invalid.toString(), IllegalArgumentException::class.java) {
                day.copy(mentoring = invalid).validate()
            }
        }
        val night = day.copy(startMinute = 22 * 60, endMinute = 6 * 60)
        assertThrows(IllegalArgumentException::class.java) {
            night.copy(mentoring = Mentoring(60, 23 * 60, 45_000)).validate()
        }
    }

    @Test fun mentoringEntirelyInsideAnUnpaidBreakIsRejected() {
        val time = day.copy(breakStartMinute = 12 * 60, breakMinutes = 30,
            mentoring = Mentoring(12 * 60, 12 * 60 + 30, 45_000))
        assertThrows(IllegalArgumentException::class.java) { time.validate() }
        time.copy(paidBreak = true).validate()
    }
}
