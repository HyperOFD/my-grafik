package ru.mygrafik.app.domain

import java.math.BigDecimal
import java.time.LocalDate

const val MINUTES_PER_DAY = 24 * 60
const val MIN_NIGHT_BASIS_POINTS = 2_000
const val DEFAULT_MORNING_BASIS_POINTS = 4_000

fun migratedMorningRate(previousRate: Int) = maxOf(DEFAULT_MORNING_BASIS_POINTS, previousRate)

/** Clock times within the shift. The hourly rate is saved with the interval. */
data class Mentoring(val startMinute: Int, val endMinute: Int, val rateKopecks: Long)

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
    val mentoring: Mentoring? = null,
) {
    private fun onTimeline(clock: Int) = if (clock < startMinute) clock + MINUTES_PER_DAY else clock
    val overnight: Boolean get() = endMinute < startMinute
    val endOnTimeline: Int get() = onTimeline(endMinute)
    val duration: Int get() = endOnTimeline - startMinute
    val hasNightTime: Boolean get() = NightPeriod.entries.any { it.minutesBetween(startMinute, endOnTimeline) > 0 }
    val breakStartOnTimeline: Int get() = breakStartMinute?.let(::onTimeline)
        ?: (startMinute + (duration - breakMinutes) / 2)

    fun validate() {
        require(startMinute in 0 until MINUTES_PER_DAY && endMinute in 0 until MINUTES_PER_DAY) {
            "Укажите корректные начало и конец смены"
        }
        require(duration > 0) { "Начало и конец смены должны различаться" }
        require(breakMinutes in 0..duration) { "Перерыв не может быть длиннее смены" }
        require(breakStartMinute == null || (breakStartMinute in 0 until MINUTES_PER_DAY &&
            breakStartOnTimeline in startMinute..(endOnTimeline - breakMinutes))) { "Перерыв должен помещаться в смену" }
        require(rateKopecks in 0..MAX_RATE_KOPECKS) { "Ставка должна быть от 0 до 10 000 000 ₽/ч" }
        mentoring?.let {
            require(it.rateKopecks in (rateKopecks + 1)..MAX_RATE_KOPECKS) {
                "Ставка наставника должна быть выше обычной и не больше 10 000 000 ₽/ч"
            }
            require(it.startMinute in 0 until MINUTES_PER_DAY && it.endMinute in 0 until MINUTES_PER_DAY) {
                "Укажите корректные начало и конец обучения"
            }
            val from = onTimeline(it.startMinute)
            val until = onTimeline(it.endMinute)
            require(from < until && until <= endOnTimeline) { "Обучение должно проходить в пределах смены" }
            require(paidBetween(from, until) > 0) { "Всё обучение попадает на неоплачиваемый перерыв" }
        }
        val validRates = MIN_NIGHT_BASIS_POINTS..MAX_NIGHT_BASIS_POINTS
        require(eveningBasisPoints in validRates && morningBasisPoints in validRates) {
            "Укажите ночную доплату от 20 до 10 000%"
        }
    }

    private fun paidBetween(from: Int, until: Int, period: NightPeriod? = null): Int {
        if (from >= until) return 0
        fun minutes(a: Int, b: Int) = period?.minutesBetween(a, b) ?: (b - a)
        val total = minutes(from, until)
        if (paidBreak || breakMinutes == 0) return total
        val pause = breakStartOnTimeline
        return total - minutes(pause.coerceIn(from, until), (pause + breakMinutes).coerceIn(from, until))
    }

    // Prefix totals let a month boundary split the shift without rounding either component twice.
    fun totalsUntil(cutoff: Int): WorkTotals {
        val end = cutoff.coerceIn(startMinute, endOnTimeline)
        fun mentored(period: NightPeriod? = null) = mentoring?.let {
            paidBetween(onTimeline(it.startMinute), minOf(end, onTimeline(it.endMinute)), period)
        } ?: 0
        val extraRate = (mentoring?.rateKopecks ?: rateKopecks) - rateKopecks
        val minutes = paidBetween(startMinute, end)
        val training = mentored()
        val evening = paidBetween(startMinute, end, NightPeriod.EVENING)
        val morning = paidBetween(startMinute, end, NightPeriod.MORNING)
        // Weight each paid minute by its own rate before rounding wages or night premiums.
        fun weighted(count: Int, trainingCount: Int) = rateKopecks * count + extraRate * trainingCount
        fun premium(count: Int, period: NightPeriod, basisPoints: Int) =
            (weighted(count, mentored(period)) * basisPoints + 300_000) / 600_000
        return WorkTotals(minutes, (weighted(minutes, training) + 30) / 60,
            evening, premium(evening, NightPeriod.EVENING, eveningBasisPoints),
            morning, premium(morning, NightPeriod.MORNING, morningBasisPoints),
            training, (extraRate * training + 30) / 60)
    }

    val totals: WorkTotals get() = totalsUntil(endOnTimeline)
    val paidMinutes: Int get() = duration - if (paidBreak) 0 else breakMinutes
    val earningsKopecks: Long get() = totals.totalKopecks
    // The remaining part of baseKopecks belongs to mentoring, including any rounding difference.
    val ordinaryPayKopecks: Long get() {
        val mentoringMinutes = mentoring?.let { paidBetween(onTimeline(it.startMinute), onTimeline(it.endMinute)) } ?: 0
        return (rateKopecks * (paidMinutes - mentoringMinutes) + 30) / 60
    }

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

/** baseKopecks covers both hourly rates. mentoringKopecks is the raise already included in that amount. */
data class WorkTotals(
    val paidMinutes: Int = 0, val baseKopecks: Long = 0,
    val eveningMinutes: Int = 0, val eveningKopecks: Long = 0,
    val morningMinutes: Int = 0, val morningKopecks: Long = 0,
    val mentoringMinutes: Int = 0, val mentoringKopecks: Long = 0,
) {
    val nightMinutes: Int get() = eveningMinutes + morningMinutes
    val nightKopecks: Long get() = eveningKopecks + morningKopecks
    val totalKopecks: Long get() = baseKopecks + nightKopecks

    operator fun plus(other: WorkTotals) = WorkTotals(paidMinutes + other.paidMinutes, baseKopecks + other.baseKopecks,
        eveningMinutes + other.eveningMinutes, eveningKopecks + other.eveningKopecks,
        morningMinutes + other.morningMinutes, morningKopecks + other.morningKopecks,
        mentoringMinutes + other.mentoringMinutes, mentoringKopecks + other.mentoringKopecks)

    operator fun minus(other: WorkTotals) = WorkTotals(paidMinutes - other.paidMinutes, baseKopecks - other.baseKopecks,
        eveningMinutes - other.eveningMinutes, eveningKopecks - other.eveningKopecks,
        morningMinutes - other.morningMinutes, morningKopecks - other.morningKopecks,
        mentoringMinutes - other.mentoringMinutes, mentoringKopecks - other.mentoringKopecks)
}

fun parseRateKopecks(text: String): Long? = runCatching {
    val normalized = text.trim().replace(',', '.')
    if (!Regex("\\d{1,8}(\\.\\d{1,2})?").matches(normalized)) return null
    BigDecimal(normalized).movePointRight(2).longValueExact()
        .takeIf { it in 0..ShiftTime.MAX_RATE_KOPECKS }
}.getOrNull()
