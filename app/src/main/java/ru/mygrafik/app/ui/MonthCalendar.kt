package ru.mygrafik.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.hypot
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.MINUTES_PER_DAY
import ru.mygrafik.app.domain.WorkTotals

private val monthName = DateTimeFormatter.ofPattern("LLLL", Russian)
private val spokenDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)
private val dayHeading = DateTimeFormatter.ofPattern("d MMMM, EEE", Russian)
private val weekdays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

@Composable
internal fun AppHeader(busy: Boolean, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().appearAt(0, lift = 6), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp).appearAt(0, lift = 0, icon = true),
            tint = MaterialTheme.colorScheme.primary)
        Text("Мой график", Modifier.weight(1f).padding(start = Layout.space), style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = onSettings, enabled = !busy) {
            Icon(Icons.Outlined.Settings, "Настройки и резервная копия", Modifier.size(20.dp))
        }
    }
}

private fun monthSlide(from: YearMonth, to: YearMonth): ContentTransform {
    val direction = if (to > from) 1 else -1
    val enter = slideInHorizontally(tween(Motion.Enter, easing = LinearOutSlowInEasing)) { direction * it / 6 } +
        fadeIn(tween(160, delayMillis = 50))
    val exit = slideOutHorizontally(tween(Motion.Exit)) { -direction * it / 8 } + fadeOut(tween(Motion.Quick))
    return enter togetherWith exit
}

@Composable
internal fun MonthHeader(state: ScheduleState, busy: Boolean, onChange: (Long) -> Unit, compact: Boolean, onSettings: (() -> Unit)? = null) {
    val month = state.month
    Row(Modifier.fillMaxWidth().padding(vertical = if (compact) 0.dp else Layout.space).appearAt(30),
        verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(month, Modifier.weight(1f).clipToBounds(), label = "Month title",
            transitionSpec = { monthSlide(initialState, targetState) using null }) { shown ->
            Column(Modifier.fillMaxWidth().then(if (shown == month) Modifier else Modifier.clearAndSetSemantics { })) {
                Text(shown.year.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val titleStyle = if (compact) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge
                BasicText(shown.format(monthName).replaceFirstChar { it.titlecase(Russian) },
                    style = titleStyle.copy(color = MaterialTheme.colorScheme.onSurface), maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = titleStyle.fontSize))
            }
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
    Surface(onClick = onOpen, modifier = Modifier.appearAt(70), enabled = pay != null, color = MaterialTheme.colorScheme.surfaceContainerLow,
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
        Text(value, Modifier.refreshValue(value), style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
    }
}

// Show the current amount or day immediately, without counting through invented amounts
// or retaining a second interactive copy of the previous day's actions.
@Composable
private fun Modifier.refreshValue(key: Any): Modifier {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(Motion.Enter, easing = LinearOutSlowInEasing))
    }
    return graphicsLayer {
        alpha = 0.35f + 0.65f * progress.value
        translationY = 7.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun Calendar(state: ScheduleState, enabled: Boolean, onSelect: (LocalDate) -> Unit, modifier: Modifier) {
    val today = LocalDate.now()
    BoxWithConstraints(modifier.fillMaxWidth().testTag("month-calendar")) {
        val scale = LocalDensity.current.fontScale
        val rowHeight = ((maxHeight - 22.dp * scale) / 6 - Layout.small).coerceIn(0.dp, 72.dp)
        val density = LocalDensity.current
        val availableDaySize = with(density) { (rowHeight * 0.78f).toSp() }
        val daySize = minOf(MaterialTheme.typography.bodyMedium.fontSize.value, availableDaySize.value).sp
        val showHours = rowHeight >= 34.dp * scale
        Column(verticalArrangement = Arrangement.spacedBy(Layout.small)) {
            Row(Modifier.appearAt(95, lift = 8), horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
                weekdays.forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            AnimatedContent(state, Modifier.fillMaxWidth().clipToBounds(), contentKey = { it.month },
                transitionSpec = { monthSlide(initialState.month, targetState.month) using null },
                label = "Calendar month") { page ->
                val month = page.month
                val active = month == state.month
                val offset = month.atDay(1).dayOfWeek.value - 1
                val entries = remember(page.shifts) { page.shifts.associateBy { it.date } }
                // The outgoing month is decorative. Only the new grid accepts input.
                Column(if (active) Modifier else Modifier.clearAndSetSemantics { },
                    verticalArrangement = Arrangement.spacedBy(Layout.small)) {
                    repeat(6) { week ->
                        Row(Modifier.height(rowHeight).appearAt(110 + week * 23, lift = 16),
                            horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
                            repeat(7) { column ->
                                val day = week * 7 + column - offset + 1
                                if (day in 1..month.lengthOfMonth()) {
                                    val date = month.atDay(day)
                                    val continuing = entries[date.minusDays(1)]?.takeIf { it.displayedTime.overnight && it.displayedTime.endMinute > 0 }
                                    DayCell(date, entries[date], continuing, date == page.selectedDate, date == today,
                                        showHours, daySize, enabled && active, { onSelect(date) }, Modifier.weight(1f).fillMaxHeight())
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

// A date can contain the end of yesterday's shift and the start of today's shift.
private fun dayTotals(shift: Shift?, continuing: Shift?): WorkTotals {
    val today = shift?.displayedTime?.totalsUntil(MINUTES_PER_DAY) ?: WorkTotals()
    val previous = continuing?.displayedTime ?: return today
    return today + (previous.totals - previous.totalsUntil(MINUTES_PER_DAY))
}

@Composable
private fun DayCell(date: LocalDate, shift: Shift?, continuing: Shift?, isSelected: Boolean, today: Boolean, showHours: Boolean, daySize: TextUnit,
                    enabled: Boolean, onSelect: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val hasShift = shift != null || continuing != null
    val totals = dayTotals(shift, continuing)
    val minutes = totals.paidMinutes
    val mentoring = totals.mentoringMinutes
    val confirmed = hasShift && (shift == null || shift.fact != null) && (continuing == null || continuing.fact != null)
    val background = when {
        today -> colors.primaryContainer
        hasShift -> colors.surfaceContainerHighest
        else -> colors.surfaceContainerLow
    }
    val selection = animateFloatAsState(if (isSelected) 1f else 0f,
        tween(if (isSelected) Motion.Enter else Motion.Exit, easing = LinearOutSlowInEasing), label = "Date highlight")
    val highlighted by remember { derivedStateOf { selection.value > 0.42f } }
    val ink = if (highlighted) OnTerracotta else if (today) colors.onPrimaryContainer else colors.onSurface
    val marker = if (highlighted) OnTerracotta else colors.primary
    Column(modifier.clip(MaterialTheme.shapes.extraSmall).background(background).drawBehind {
        val amount = selection.value
        if (amount > 0f) {
            drawCircle(Terracotta, radius = (hypot(size.width, size.height) / 2f + 1f) * amount)
        }
    }
        .testTag("calendar-day-${date.dayOfMonth}").clickable(enabled = enabled, onClick = onSelect)
        .semantics(mergeDescendants = true) {
            selected = isSelected
            contentDescription = date.format(spokenDate) + (if (today) ", сегодня" else "") +
                when { confirmed -> ", отработано ${formatDuration(minutes)}"
                    hasShift -> ", по графику ${formatDuration(minutes)}"
                    else -> ", нет смены" } +
                if (mentoring > 0) ", из них обучение ${formatDuration(mentoring)}" else ""
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!showHours && hasShift) StatusDot(confirmed, marker)
            BasicText(date.dayOfMonth.toString(), modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodyMedium.copy(color = ink, fontSize = daySize, lineHeight = daySize * 1.15f),
                maxLines = 1, autoSize = if (mentoring > 0) TextAutoSize.StepBased(daySize * 0.5f, daySize) else null)
            if (mentoring > 0) Icon(Icons.Outlined.School, null, Modifier.size(12.dp), tint = marker)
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
    BoxWithConstraints(Modifier.fillMaxWidth().appearAt(230, lift = 8)) {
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
    val time = entry?.displayedTime
    val mentoring = dayTotals(entry, state.continuingShift).mentoringMinutes
    HorizontalDivider(Modifier.appearAt(235, lift = 6))
    Column(Modifier.fillMaxWidth().padding(top = if (compact) Layout.space else Layout.gap).appearAt(250),
        verticalArrangement = Arrangement.spacedBy(Layout.small)) {
        Row(Modifier.refreshValue(state.selectedDate), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
            BasicText(state.selectedDate.format(dayHeading), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                maxLines = 1, autoSize = TextAutoSize.StepBased(10.sp, MaterialTheme.typography.titleLarge.fontSize))
            if (mentoring > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Layout.small)) {
                    Icon(Icons.Outlined.School, if (compact) "Обучение" else null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text((if (compact) "" else "Обучение ") + formatDuration(mentoring),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (entry != null) Text(if (entry.fact == null) "План" else "Отработано",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (state.loading) {
            // Reserve the same two lines and action row while the next month's shifts load.
            val line = with(LocalDensity.current) { MaterialTheme.typography.bodyMedium.lineHeight.toDp() }
            Box(Modifier.fillMaxWidth().height(line), contentAlignment = Alignment.Center) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (!compact) Spacer(Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }))
            Spacer(Modifier.height(Layout.target + Layout.small))
        } else {
            state.continuingShift?.let { previous ->
                Text("Ночная смена до ${clock(previous.displayedTime.endMinute)} ↗",
                    Modifier.clickable(onClickLabel = "Открыть начало смены", onClick = onPrevious),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (time == null) {
                if (state.continuingShift == null) Text("Свободный день", Modifier.refreshValue(state.selectedDate), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!compact) {
                    // Reserve the same line used for the break on working days.
                    Spacer(Modifier.height(with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }))
                }
            } else {
                Row(Modifier.fillMaxWidth().refreshValue(state.selectedDate to time), horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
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
