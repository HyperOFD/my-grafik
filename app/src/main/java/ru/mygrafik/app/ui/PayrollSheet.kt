package ru.mygrafik.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import ru.mygrafik.app.domain.Availability
import ru.mygrafik.app.domain.BonusRules

private val monthTitle = DateTimeFormatter.ofPattern("LLLL yyyy", Russian)

@Composable
internal fun PayrollDetails(state: ScheduleState, onEdit: () -> Unit) {
    val pay = state.payroll ?: return
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Layout.margin)
        .padding(bottom = Layout.margin), verticalArrangement = Arrangement.spacedBy(Layout.small)) {
        Text("Расчёт зарплаты", style = MaterialTheme.typography.headlineMedium)
        Text(state.month.format(monthTitle), style = MaterialTheme.typography.titleMedium)
        DetailRow("Оплачиваемое время", formatDuration(pay.worked.paidMinutes))
        DetailRow("Оплата часов", formatMoney(pay.worked.baseKopecks))
        if (pay.worked.mentoringMinutes > 0) {
            DetailRow("В том числе доплата за обучение",
                "${formatDuration(pay.worked.mentoringMinutes)} · ${formatMoney(pay.worked.mentoringKopecks)}")
        }
        if (pay.worked.eveningMinutes > 0) DetailRow("22:00–00:00 · ${formatDuration(pay.worked.eveningMinutes)}",
            "+${formatMoney(pay.worked.eveningKopecks)}")
        if (pay.worked.morningMinutes > 0) DetailRow("00:00–06:00 · ${formatDuration(pay.worked.morningMinutes)}",
            "+${formatMoney(pay.worked.morningKopecks)}")
        DetailRow("Доплата за ночные", formatMoney(pay.worked.nightKopecks))
        DetailRow("Премия надёжности", formatMoney(pay.reliability))
        DetailRow(when (state.rules.availability) {
            Availability.ANY -> "Любые временные возможности"
            Availability.FULL -> "Полные временные возможности"
            Availability.NONE -> "Премия за доступность"
        }, formatMoney(pay.availability))
        DetailRow("Всего начислено", formatMoney(pay.grossKopecks))
        pay.taxKopecks?.let { tax ->
            DetailRow("НДФЛ, оценка", formatMoney(tax))
            DetailRow("На руки, оценка", formatMoney(pay.grossKopecks - tax))
        }
        Text(if (pay.taxKopecks == null) "Оценка НДФЛ доступна с января 2025 года."
            else "Оценка для резидента РФ по обычной зарплате. Учитываем внесённые смены и премии с начала года, без налоговых вычетов. Предполагаем выплату в месяце смены.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PrimaryAction("Настроить премии", true, onEdit)
    }
}

@Composable
internal fun BonusEditor(month: YearMonth, initial: BonusRules, busy: Boolean, onSave: (BonusRules) -> Unit) {
    var reliable by rememberSaveable { mutableStateOf(initial.reliabilityEligible) }
    var availability by rememberSaveable { mutableStateOf(initial.availability) }
    var hours by rememberSaveable { mutableStateOf(if (initial.normMinutes > 0) (initial.normMinutes / 60).toString() else "") }
    var minutes by rememberSaveable { mutableStateOf((initial.normMinutes % 60).toString()) }
    val normHours = hours.toIntOrNull()?.takeIf { it in 0..744 }
    val normRest = minutes.ifEmpty { "0" }.toIntOrNull()?.takeIf { it in 0..59 }
    val norm = if (normHours != null && normRest != null) normHours * 60 + normRest else 0
    val needsNorm = availability != Availability.NONE
    val validNorm = !needsNorm || norm in 1..(744 * 60)
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Layout.margin)
        .padding(bottom = Layout.margin), verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
        Text("Премии за месяц", style = MaterialTheme.typography.headlineMedium)
        Text(month.format(monthTitle), style = MaterialTheme.typography.titleMedium)
        Text("Премия надёжности · 15%", style = MaterialTheme.typography.titleLarge)
        Text("От 50 оплаченных часов. Для уровней 1–2, включая свит-менеджеров. Нет отсутствий, кроме ежегодного отпуска, нет выговоров, не более одного КЛН с невыполненными пунктами.", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().toggleable(reliable, enabled = !busy, role = Role.Checkbox,
            onValueChange = { reliable = it }).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(reliable, onCheckedChange = null)
            Text("Условия надёжности выполнены", Modifier.padding(start = Layout.gap))
        }
        HorizontalDivider()
        Text("Временные возможности", style = MaterialTheme.typography.titleLarge)
        Text("Выберите один вариант, условия которого выполнены. Для уровней 1–2, включая свит-менеджеров. Общие условия — без прогулов и неявок за месяц, не более трёх выговоров за период с оговоркой по кассовой политике.", style = MaterialTheme.typography.bodyMedium)
        Column(Modifier.selectableGroup()) {
            Choice("Без премии", availability == Availability.NONE, !busy) { availability = Availability.NONE }
            Choice("Любые · до 17 000 ₽", availability == Availability.ANY, !busy) { availability = Availability.ANY }
            Choice("Полные · до 10 000 ₽", availability == Availability.FULL, !busy) { availability = Availability.FULL }
        }
        if (needsNorm) {
            Text(if (availability == Availability.ANY)
                "Для совершеннолетних, доступных в любой день и смену с 07:00 до 24:00 минимум 40 ч в неделю. Исключены работники и инструкторы бригады подготовки и открытия."
                else "Доступность 40 ч в неделю для совершеннолетних или 35 ч в 16–17 лет. Обязательна работа в субботу или воскресенье.",
                style = MaterialTheme.typography.bodyMedium)
            Text("Норма по производственному календарю", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
                NumberField("Часы нормы", hours, !busy, Modifier.weight(1f)) { hours = it }
                NumberField("Минуты нормы", minutes, !busy, Modifier.weight(1f)) { minutes = it }
            }
            Text("При недоработке до 2 ч включительно или переработке начисляется полная сумма. При большей недоработке — пропорционально часам.", style = MaterialTheme.typography.bodySmall)
            if (!validNorm) Text("Введите положительную норму и минуты от 0 до 59.", color = MaterialTheme.colorScheme.error)
        }
        PrimaryAction("Сохранить премии", !busy && validNorm, {
            onSave(BonusRules(reliable, availability, if (needsNorm) norm else 0))
        })
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(label, Modifier.padding(start = Layout.gap))
    }
}

@Composable
private fun NumberField(label: String, value: String, enabled: Boolean, modifier: Modifier, change: (String) -> Unit) {
    OutlinedTextField(value, change, modifier = modifier, label = { Text(label) }, singleLine = true,
        enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}
