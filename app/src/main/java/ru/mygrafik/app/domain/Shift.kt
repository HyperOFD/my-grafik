package ru.mygrafik.app.domain

import java.math.BigDecimal
import java.time.LocalDate

const val MINUTES_PER_DAY = 24 * 60
const val MIN_NIGHT_BASIS_POINTS = 2_000
const val DEFAULT_MORNING_BASIS_POINTS = 4_000

fun migratedMorningRate(previousRate: Int) = maxOf(DEFAULT_MORNING_BASIS_POINTS, previousRate)

/** Local clock times. An earlier end belongs to the following day. */
data class ShiftTime(
    val startMinute: Int,
    val endMinute: Int,
    val breakMinutes: Int,
    val paidBreak: Boolean,
    val rateKopecks: Long,
    val breakStartMinute: Int? = null,
    val eveningBasisPoints: Int = MIN_NIGHT_BASIS_POINTS,
    val morningBasisPoints: Int = DEFAULT_MORNING_BASIS_POINTS,
) {
    val overnight: Boolean get() = endMinute < startMinute
    val endOnTimeline: Int get() = if (overnight) endMinute + MINUTES_PER_DAY else endMinute
    val duration: Int get() = endOnTimeline - startMinute
    val hasNightTime: Boolean get() = NightPeriod.entries.any { it.minutesBetween(startMinute, endOnTimeline) > 0 }
    val breakStartOnTimeline: Int get() {
        val clock = breakStartMinute ?: return startMinute + (duration - breakMinutes) / 2
        return if (clock < startMinute) clock + MINUTES_PER_DAY else clock
    }

    fun validate() {
        require(startMinute in 0 until MINUTES_PER_DAY && endMinute in 0 until MINUTES_PER_DAY) {
            "Укажите корректные начало и конец смены"
        }
        require(duration > 0) { "Начало и конец смены должны различаться" }
        require(breakMinutes in 0..duration) { "Перерыв не может быть длиннее смены" }
        require(breakStartMinute == null || (breakStartMinute in 0 until MINUTES_PER_DAY &&
            breakStartOnTimeline in startMinute..(endOnTimeline - breakMinutes))) { "Перерыв должен помещаться в смену" }
        require(rateKopecks in 0..MAX_RATE_KOPECKS) { "Ставка должна быть от 0 до 10 000 000 ₽/ч" }
        val validRates = MIN_NIGHT_BASIS_POINTS..MAX_NIGHT_BASIS_POINTS
        require(eveningBasisPoints in validRates && morningBasisPoints in validRates) {
            "Укажите ночную доплату от 20 до 10 000%"
        }
    }

    // Prefix totals let a month boundary split the shift without rounding either component twice.
    fun totalsUntil(cutoff: Int): WorkTotals {
        val end = cutoff.coerceIn(startMinute, endOnTimeline)
        val pause = if (paidBreak) 0 else (end - breakStartOnTimeline).coerceIn(0, breakMinutes)
        val minutes = end - startMinute - pause
        fun paidIn(period: NightPeriod) = period.minutesBetween(startMinute, end) -
            period.minutesBetween(breakStartOnTimeline, breakStartOnTimeline + pause)
        val evening = paidIn(NightPeriod.EVENING)
        val morning = paidIn(NightPeriod.MORNING)
        fun premium(minutes: Int, basisPoints: Int) = (rateKopecks * minutes * basisPoints + 300_000) / 600_000
        return WorkTotals(minutes, (rateKopecks * minutes + 30) / 60,
            evening, premium(evening, eveningBasisPoints), morning, premium(morning, morningBasisPoints))
    }

    val totals: WorkTotals get() = totalsUntil(endOnTimeline)
    val paidMinutes: Int get() = duration - if (paidBreak) 0 else breakMinutes
    val earningsKopecks: Long get() = totals.totalKopecks

    companion object {
        const val MAX_RATE_KOPECKS = 1_000_000_000L
        const val MAX_NIGHT_BASIS_POINTS = 1_000_000
    }
}

private enum class NightPeriod(val from: Int, val until: Int) {
    EVENING(22 * 60, MINUTES_PER_DAY), MORNING(0, 6 * 60);

    private fun minutesBefore(minute: Int): Int {
        val width = until - from
        return minute / MINUTES_PER_DAY * width + (minute % MINUTES_PER_DAY - from).coerceIn(0, width)
    }

    fun minutesBetween(start: Int, end: Int) = minutesBefore(end) - minutesBefore(start)
}

data class Shift(val date: LocalDate, val plan: ShiftTime, val fact: ShiftTime? = null) {
    fun validate() {
        require(date.year in 1900..2100) { "Дата должна быть между 1900 и 2100 годом" }
        plan.validate()
        fact?.validate()
        if (date == LocalDate.of(2100, 12, 31)) {
            require(plan.endOnTimeline <= MINUTES_PER_DAY && (fact == null || fact.endOnTimeline <= MINUTES_PER_DAY)) {
                "Смена должна закончиться в пределах календаря"
            }
        }
    }

    val displayedTime: ShiftTime get() = fact ?: plan

    fun checkNext(next: Shift?) {
        if (next == null || next.date != date.plusDays(1)) return
        require(plan.endOnTimeline <= MINUTES_PER_DAY + next.plan.startMinute) {
            "План пересекается со сменой за ${next.date}"
        }
        if (fact != null && next.fact != null) {
            require(fact.endOnTimeline <= MINUTES_PER_DAY + next.fact.startMinute) {
                "Фактическое время пересекается со сменой за ${next.date}"
            }
        }
    }
}

fun validateSchedule(shifts: List<Shift>) {
    var previous: Shift? = null
    for (shift in shifts.sortedBy { it.date }) {
        shift.validate()
        require(previous?.date != shift.date) { "В копии повторяются даты" }
        previous?.checkNext(shift)
        previous = shift
    }
}

data class WorkTotals(
    val paidMinutes: Int = 0, val baseKopecks: Long = 0,
    val eveningMinutes: Int = 0, val eveningKopecks: Long = 0,
    val morningMinutes: Int = 0, val morningKopecks: Long = 0,
) {
    val nightMinutes: Int get() = eveningMinutes + morningMinutes
    val nightKopecks: Long get() = eveningKopecks + morningKopecks
    val totalKopecks: Long get() = baseKopecks + nightKopecks

    operator fun plus(other: WorkTotals) = WorkTotals(paidMinutes + other.paidMinutes, baseKopecks + other.baseKopecks,
        eveningMinutes + other.eveningMinutes, eveningKopecks + other.eveningKopecks,
        morningMinutes + other.morningMinutes, morningKopecks + other.morningKopecks)

    operator fun minus(other: WorkTotals) = WorkTotals(paidMinutes - other.paidMinutes, baseKopecks - other.baseKopecks,
        eveningMinutes - other.eveningMinutes, eveningKopecks - other.eveningKopecks,
        morningMinutes - other.morningMinutes, morningKopecks - other.morningKopecks)
}

fun parseRateKopecks(text: String): Long? = runCatching {
    val normalized = text.trim().replace(',', '.')
    if (!Regex("\\d{1,8}(\\.\\d{1,2})?").matches(normalized)) return null
    BigDecimal(normalized).movePointRight(2).longValueExact()
        .takeIf { it in 0..ShiftTime.MAX_RATE_KOPECKS }
}.getOrNull()
