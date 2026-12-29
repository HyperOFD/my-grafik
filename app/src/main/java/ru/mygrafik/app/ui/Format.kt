package ru.mygrafik.app.ui

import ru.mygrafik.app.domain.Mentoring
import ru.mygrafik.app.domain.ShiftTime
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

val Russian: Locale = Locale.forLanguageTag("ru-RU")
fun formatMoney(kopecks: Long): String = NumberFormat.getNumberInstance(Russian).apply {
    minimumFractionDigits = if (kopecks % 100L == 0L) 0 else 2
    maximumFractionDigits = 2
}.format(BigDecimal.valueOf(kopecks, 2)) + " ₽"
fun rateInput(kopecks: Long): String = BigDecimal.valueOf(kopecks, 2).stripTrailingZeros().toPlainString()
fun formatDuration(minutes: Int): String = buildString {
    append(minutes / 60).append(" ч")
    if (minutes % 60 != 0) append(" ").append(minutes % 60).append(" мин")
}
fun calendarHours(minutes: Int): String = NumberFormat.getNumberInstance(Russian).apply {
    maximumFractionDigits = 1
}.format(minutes / 60.0)
fun clock(minutes: Int): String = "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

fun ShiftTime.timeRange() = "${clock(startMinute)}–${clock(endMinute)}" + if (overnight) " (+1)" else ""
fun Mentoring.timeRange() = "${clock(startMinute)}–${clock(endMinute)}" + if (endMinute < startMinute) " (+1)" else ""
