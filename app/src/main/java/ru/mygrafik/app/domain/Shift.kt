package ru.mygrafik.app.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** Minutes since midnight; one shift must fit within the same calendar day. */
data class ShiftTime(
    val startMinute: Int,
    val endMinute: Int,
    val breakMinutes: Int,
    val paidBreak: Boolean,
    val rateKopecks: Long,
) {
    fun validate() {
        require(startMinute in 0..1439) { "Укажите корректное начало смены" }
        require(endMinute in 0..1439 && endMinute > startMinute) {
            "Конец смены должен быть позже начала в пределах одного дня"
        }
        require(breakMinutes in 0..(endMinute - startMinute)) {
            "Перерыв не может быть длиннее смены"
        }
        require(rateKopecks in 0..MAX_RATE_KOPECKS) { "Ставка должна быть от 0 до 10 000 000 ₽/ч" }
    }

    val paidMinutes: Int get() = endMinute - startMinute - if (paidBreak) 0 else breakMinutes
    val earningsKopecks: Long get() = BigDecimal.valueOf(rateKopecks)
        .multiply(BigDecimal.valueOf(paidMinutes.toLong()))
        .divide(BigDecimal.valueOf(60), 0, RoundingMode.HALF_UP).longValueExact()

    companion object { const val MAX_RATE_KOPECKS = 1_000_000_000L }
}

data class Shift(val date: LocalDate, val plan: ShiftTime, val fact: ShiftTime? = null) {
    fun validate() {
        require(date.year in 1900..2100) { "Дата должна быть между 1900 и 2100 годом" }
        plan.validate()
        fact?.validate()
    }
}

data class MonthTotals(val paidMinutes: Int, val earningsKopecks: Long)

fun List<Shift>.actualTotals(): MonthTotals = MonthTotals(
    sumOf { it.fact?.paidMinutes ?: 0 },
    sumOf { it.fact?.earningsKopecks ?: 0L },
)

fun parseRateKopecks(text: String): Long? = runCatching {
    val normalized = text.trim().replace(',', '.')
    if (!Regex("\\d{1,8}(\\.\\d{1,2})?").matches(normalized)) return null
    BigDecimal(normalized).movePointRight(2).longValueExact()
        .takeIf { it in 0..ShiftTime.MAX_RATE_KOPECKS }
}.getOrNull()
