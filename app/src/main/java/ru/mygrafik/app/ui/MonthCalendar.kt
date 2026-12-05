package ru.mygrafik.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.MINUTES_PER_DAY

private val monthName = DateTimeFormatter.ofPattern("LLLL", Russian)
private val spokenDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)
private val dayHeading = DateTimeFormatter.ofPattern("d MMMM, EEE", Russian)
private val weekdays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

@Composable
internal fun AppHeader(busy: Boolean, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Мой график", Modifier.weight(1f).padding(start = Layout.space), style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = onSettings, enabled = !busy) {
            Icon(Icons.Outlined.Settings, "Настройки и резервная копия", Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun MonthHeader(state: ScheduleState, busy: Boolean, onChange: (Long) -> Unit, compact: Boolean, onSettings: (() -> Unit)? = null) {
    val month = state.month
    Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 0.dp else Layout.space),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(month.year.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val titleStyle = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge
            BasicText(month.format(monthName).replaceFirstChar { it.titlecase(Russian) },
                style = titleStyle.copy(color = MaterialTheme.colorScheme.onSurface), maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = titleStyle.fontSize))
        }
        Row(Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.medium)) {
            IconButton(onClick = { onChange(-1) }, enabled = !busy && (month.year > 1900 || month.monthValue > 1)) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Предыдущий месяц")
            }
            IconButton(onClick = { onChange(1) }, enabled = !busy && (month.year < 2100 || month.monthValue < 12)) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Следующий месяц")
            }
        }
        if (onSettings != null) IconButton(onClick = onSettings, enabled = !busy) {
            Icon(Icons.Outlined.Settings, "Настройки и резервная копия", Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun MonthSummary(state: ScheduleState, compact: Boolean, onOpen: () -> Unit) {
    val pay = state.payroll
    val shortLabels = compact && LocalDensity.current.fontScale > 1.5f
    Surface(onClick = onOpen, enabled = pay != null, color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.medium) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)
            .padding(horizontal = if (compact) Layout.gap else Layout.inset, vertical = if (compact) Layout.space else Layout.gap),
            horizontalArrangement = Arrangement.spacedBy(if (compact) Layout.space else Layout.inset)) {
            Total(if (shortLabels) "Часы" else "Отработано", pay?.let { formatDuration(it.worked.paidMinutes) } ?: "—", compact, Modifier.weight(1f))
            VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outlineVariant)
            Total(if (state.month.year >= 2025) "На руки ≈" else "Начислено",
                pay?.let { formatMoney(it.netKopecks ?: it.grossKopecks) } ?: "—", compact, Modifier.weight(1.2f))
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Расчёт зарплаты",
                Modifier.size(20.dp).align(Alignment.CenterVertically), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Total(label: String, value: String, compact: Boolean, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
    }
}

@Composable
internal fun Calendar(state: ScheduleState, enabled: Boolean, onSelect: (LocalDate) -> Unit, modifier: Modifier) {
    val month = state.month
    val offset = month.atDay(1).dayOfWeek.value - 1
    val entries = remember(state.shifts) { state.shifts.associateBy { it.date } }
    val today = LocalDate.now()
    BoxWithConstraints(modifier.fillMaxWidth().testTag("month-calendar")) {
        val scale = LocalDensity.current.fontScale
        val rowHeight = ((maxHeight - 22.dp * scale) / 6 - Layout.small).coerceIn(0.dp, 72.dp)
        val density = LocalDensity.current
        val availableDaySize = with(density) { (rowHeight * 0.78f).toSp() }
        val daySize = minOf(MaterialTheme.typography.bodyMedium.fontSize.value, availableDaySize.value).sp
        val showHours = rowHeight >= 34.dp * scale
        Column(verticalArrangement = Arrangement.spacedBy(Layout.small)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
                weekdays.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // All months use the same six-row measure, including those with only four weeks.
            repeat(6) { week ->
                Row(Modifier.height(rowHeight), horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
                    repeat(7) { column ->
                        val day = week * 7 + column - offset + 1
                        if (day in 1..month.lengthOfMonth()) {
                            val date = month.atDay(day)
                            val continuing = entries[date.minusDays(1)]?.takeIf { it.displayedTime.overnight && it.displayedTime.endMinute > 0 }
                            DayCell(date, entries[date], continuing, date == state.selectedDate, date == today, showHours, daySize, enabled,
                                { onSelect(date) }, Modifier.weight(1f).fillMaxHeight())
                        } else Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, shift: Shift?, continuing: Shift?, isSelected: Boolean, today: Boolean, showHours: Boolean, daySize: TextUnit,
                    enabled: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val time = shift?.displayedTime
    val hasShift = shift != null || continuing != null
    val carryMinutes = continuing?.displayedTime?.let { it.paidMinutes - it.totalsUntil(MINUTES_PER_DAY).paidMinutes } ?: 0
    val minutes = carryMinutes + (time?.totalsUntil(MINUTES_PER_DAY)?.paidMinutes ?: 0)
    val confirmed = hasShift && (shift == null || shift.fact != null) && (continuing == null || continuing.fact != null)
    val background by animateColorAsState(when {
        isSelected -> Terracotta
        today -> colors.primaryContainer
        hasShift -> colors.surfaceContainerHighest
        else -> colors.surfaceContainerLow
    }, tween(120), label = "day selection")
    val ink = if (isSelected) OnTerracotta else if (today) colors.onPrimaryContainer else colors.onSurface
    val marker = if (isSelected) OnTerracotta else colors.primary
    Column(modifier.clip(MaterialTheme.shapes.extraSmall).background(background)
        .testTag("calendar-day-${date.dayOfMonth}").clickable(enabled = enabled, onClick = onSelect)
        .semantics(mergeDescendants = true) {
            selected = isSelected
            contentDescription = date.format(spokenDate) + (if (today) ", сегодня" else "") +
                when { confirmed -> ", отработано ${formatDuration(minutes)}"
                    hasShift -> ", по графику ${formatDuration(minutes)}"
                    else -> ", нет смены" }
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!showHours && hasShift) StatusDot(confirmed, marker)
            Text(date.dayOfMonth.toString(), color = ink, style = MaterialTheme.typography.bodyMedium, fontSize = daySize, lineHeight = daySize * 1.15f, maxLines = 1)
        }
        if (hasShift && showHours) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                StatusDot(confirmed, marker)
                Text(calendarHours(minutes), color = ink, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun StatusDot(filled: Boolean, color: Color) {
    Box(Modifier.size(5.dp).then(if (filled) Modifier.background(color, CircleShape) else Modifier.border(1.dp, color, CircleShape)))
}

@Composable
internal fun CalendarLegend(busy: Boolean, onToday: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val iconOnly = maxWidth < 220.dp * LocalDensity.current.fontScale
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
            StatusDot(false, MaterialTheme.colorScheme.primary)
            Text("План", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(Layout.space))
            StatusDot(true, MaterialTheme.colorScheme.primary)
            Text("Отработано", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (iconOnly) IconButton(onClick = onToday, enabled = !busy) {
                Icon(Icons.Outlined.Today, "Сегодня", tint = MaterialTheme.colorScheme.primary)
            } else TextButton(onClick = onToday, enabled = !busy) { Text("Сегодня") }
        }
    }
}

@Composable
internal fun DaySummary(state: ScheduleState, busy: Boolean, compact: Boolean, onPlan: () -> Unit, onFact: () -> Unit, onDetails: () -> Unit, onPrevious: () -> Unit) {
    val entry = state.selectedShift
    val time = entry?.fact ?: entry?.plan
    HorizontalDivider()
    Column(Modifier.fillMaxWidth().padding(top = if (compact) Layout.space else Layout.gap),
        verticalArrangement = Arrangement.spacedBy(Layout.small)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
            BasicText(state.selectedDate.format(dayHeading), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, MaterialTheme.typography.titleLarge.fontSize))
            if (entry != null) Text(if (entry.fact == null) "План" else "Отработано",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            state.continuingShift?.let { previous ->
                Text("Ночная смена до ${clock(previous.displayedTime.endMinute)} ↗",
                    Modifier.clickable(onClickLabel = "Открыть начало смены", onClick = onPrevious),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (time == null) {
                if (state.continuingShift == null) Text("Свободный день", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!compact) {
                    // Reserve the same line used for the break on working days.
                    Spacer(Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }))
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
                    Text(time.timeRange(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(formatMoney(time.earningsKopecks), style = MaterialTheme.typography.titleSmall)
                }
                if (!compact) Text("${formatDuration(time.paidMinutes)} · перерыв ${time.breakMinutes} мин",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth().padding(top = Layout.small), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
                PrimaryAction(when { entry == null -> "Запланировать смену"; entry.fact == null -> "Подтвердить смену"; else -> "Изменить факт" },
                    enabled = !busy, onClick = if (entry == null) onPlan else onFact, modifier = Modifier.weight(1f))
                if (entry != null) OutlinedIconButton(onClick = onDetails, enabled = !busy, shape = MaterialTheme.shapes.small) {
                    Icon(Icons.Outlined.MoreHoriz, "Подробности смены")
                }
            }
        }
    }
}
