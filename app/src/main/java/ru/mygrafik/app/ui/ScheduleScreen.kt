package ru.mygrafik.app.ui

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime
import ru.mygrafik.app.domain.actualTotals
import ru.mygrafik.app.domain.parseRateKopecks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: ScheduleViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val amoled by vm.amoled.collectAsStateWithLifecycle()
    val backup by vm.pendingBackup.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var settings by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDate by rememberSaveable { mutableStateOf("") }
    var deleteDate by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) vm.exportBackup(it)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.readBackup(it)
    }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    fun edit(mode: String) { editorDate = state.selectedDate.toString(); editor = mode }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).testTag("main-screen")) {
            val landscape = maxWidth >= 480.dp && maxWidth > maxHeight
            val compact = maxHeight < 740.dp || LocalDensity.current.fontScale > 1.2f
            if (landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        MonthHeader(state, busy, vm::changeMonth, { settings = true }, showSettings = true)
                        Calendar(state, !busy && !state.loading, vm::selectDate, Modifier.weight(1f))
                        CalendarLegend(busy) { vm.selectDate(LocalDate.now()) }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                        MonthSummary(state, compact = false)
                        Spacer(Modifier.height(16.dp))
                        DaySummary(state, busy, compact = true, { edit("plan") }, { edit("fact") }, { details = true })
                    }
                }
            } else {
                Column(Modifier.widthIn(max = 600.dp).fillMaxSize().align(Alignment.TopCenter)
                    .padding(horizontal = if (compact) 12.dp else 20.dp).padding(top = 4.dp, bottom = 8.dp)) {
                    if (!compact) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Мой график", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                            IconButton(onClick = { settings = true }, enabled = !busy) {
                                Icon(Icons.Outlined.Settings, "Настройки и резервная копия")
                            }
                        }
                    }
                    MonthHeader(state, busy, vm::changeMonth, { settings = true }, showSettings = compact)
                    MonthSummary(state, compact)
                    Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
                    Calendar(state, !busy && !state.loading, vm::selectDate, Modifier.weight(1f))
                    CalendarLegend(busy) { vm.selectDate(LocalDate.now()) }
                    HorizontalDivider(Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    DaySummary(state, busy, compact, { edit("plan") }, { edit("fact") }, { details = true })
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }

    if (details && !state.loading) {
        ModalBottomSheet(onDismissRequest = { if (!busy) details = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
                SelectedDay(state, busy,
                    { details = false; edit("plan") }, { details = false; edit("fact") },
                    { details = false; deleteDate = state.selectedDate.toString() })
            }
        }
    }
    if (editor != null && !state.loading) {
        val date = LocalDate.parse(editorDate)
        val entry = state.shifts.find { it.date == date }
        val isFact = editor == "fact"
        ModalBottomSheet(onDismissRequest = { if (!busy) editor = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ShiftEditor(date, isFact, if (isFact) entry?.fact else entry?.plan,
                entry?.plan, state.defaultRate, busy, { editor = null }) { time ->
                vm.save(date, time, isFact) { editor = null }
            }
        }
    }
    if (settings) {
        ModalBottomSheet(onDismissRequest = { if (!busy) settings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            SettingsSheet(state.defaultRate, busy, amoled, vm::setAmoled,
                onSaveRate = { rate -> vm.setDefaultRate(rate) { settings = false } },
                onExport = { settings = false; export.launch("my-grafik-${LocalDate.now()}.json") },
                onImport = { settings = false; import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) })
        }
    }
    deleteDate?.let { date ->
        AlertDialog(onDismissRequest = { if (!busy) deleteDate = null },
            title = { Text("Удалить смену?") },
            text = { Text("План и фактическое время за ${LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Russian))} будут удалены.") },
            confirmButton = { TextButton(enabled = !busy, onClick = { vm.delete(LocalDate.parse(date)); deleteDate = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleteDate = null }) { Text("Отмена") } })
    }
    backup?.let { copy ->
        AlertDialog(onDismissRequest = vm::cancelRestore,
            title = { Text("Восстановить данные?") },
            text = { Text("Смен в копии: ${copy.shifts.size}. Все текущие смены и ставка по умолчанию будут заменены данными из файла. Это действие нельзя отменить.") },
            confirmButton = { TextButton(enabled = !busy, onClick = vm::restoreBackup) { Text("Заменить данные") } },
            dismissButton = { TextButton(enabled = !busy, onClick = vm::cancelRestore) { Text("Отмена") } })
    }
}

@Composable
private fun MonthHeader(state: ScheduleState, busy: Boolean, onChange: (Long) -> Unit, onSettings: () -> Unit, showSettings: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onChange(-1) }, enabled = !busy && (state.month.year > 1900 || state.month.monthValue > 1)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Предыдущий месяц")
        }
        Text(state.month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Russian)).replaceFirstChar { it.titlecase(Russian) },
            modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onChange(1) }, enabled = !busy && (state.month.year < 2100 || state.month.monthValue < 12)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, "Следующий месяц")
        }
        if (showSettings) IconButton(onClick = onSettings, enabled = !busy) { Icon(Icons.Outlined.Settings, "Настройки и резервная копия") }
    }
}

@Composable
private fun MonthSummary(state: ScheduleState, compact: Boolean) {
    val totals = state.shifts.actualTotals()
    val hours = if (state.loading) "—" else formatDuration(totals.paidMinutes)
    val earnings = if (state.loading) "—" else formatMoney(totals.earningsKopecks)
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(if (compact) 10.dp else 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (compact) {
                Text(hours, Modifier.weight(1f).semantics { contentDescription = "Отработано: $hours" }, style = MaterialTheme.typography.titleSmall)
                Text(earnings, Modifier.weight(1f).semantics { contentDescription = "Заработано: $earnings" }, textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
            } else {
                Total("Отработано", hours, Modifier.weight(1f))
                Total("Заработано", earnings, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun CalendarLegend(busy: Boolean, onToday: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Legend(false, "План")
        Spacer(Modifier.width(16.dp))
        Legend(true, "Отработано")
        Spacer(Modifier.weight(1f))
        TextButton(onClick = onToday, enabled = !busy) { Text("Сегодня") }
    }
}

@Composable
private fun DaySummary(state: ScheduleState, busy: Boolean, compact: Boolean, onPlan: () -> Unit, onFact: () -> Unit, onDetails: () -> Unit) {
    val entry = state.selectedShift
    val time = entry?.fact ?: entry?.plan
    Column(Modifier.fillMaxWidth().heightIn(min = if (compact) 112.dp else 152.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(state.selectedDate.format(DateTimeFormatter.ofPattern("d MMMM, EEE", Russian)),
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(when { entry?.fact != null -> "Отработано"; entry != null -> "План"; else -> "Нет смены" },
                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            if (time != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${clock(time.startMinute)}–${clock(time.endMinute)}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(formatMoney(time.earningsKopecks), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
                }
                if (!compact) Text("${formatDuration(time.paidMinutes)} · перерыв ${time.breakMinutes} мин", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            } else Text("Свободный день", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = if (entry == null) onPlan else onFact, enabled = !busy,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
                    Text(when { entry == null -> "Запланировать смену"; entry.fact != null -> "Изменить факт"; else -> "Подтвердить смену" })
                }
                if (entry != null) IconButton(onClick = onDetails, enabled = !busy) { Icon(Icons.Outlined.MoreHoriz, "Подробности смены") }
            }
        }
    }
}

@Composable
private fun Total(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Calendar(state: ScheduleState, enabled: Boolean, onSelect: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val month = state.month
    val offset = month.atDay(1).dayOfWeek.value - 1
    // Reserve six rows in every month so shorter months never stretch their days.
    val weeks = 6
    val entries = state.shifts.associateBy { it.date.dayOfMonth }
    BoxWithConstraints(modifier.fillMaxWidth().testTag("month-calendar")) {
    val showHours = (maxHeight - 24.dp - 4.dp * weeks) / weeks >= 30.dp && LocalDensity.current.fontScale < 1.6f
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth()) {
        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    repeat(weeks) { week ->
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(7) { column ->
                val day = week * 7 + column - offset + 1
                if (day !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).fillMaxHeight())
                else {
                    val date = month.atDay(day)
                    val shift = entries[day]
                    val time = shift?.fact ?: shift?.plan
                    val selected = date == state.selectedDate
                    val today = date == LocalDate.now()
                    val color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                            .background(when {
                                selected -> MaterialTheme.colorScheme.primary
                                today -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            })
                            .testTag("calendar-day-$day")
                            .clickable(enabled = enabled) { onSelect(date) }
                            .semantics(mergeDescendants = true) {
                                this.selected = selected
                                contentDescription = date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)) +
                                    when { shift?.fact != null -> ", отработано ${formatDuration(shift.fact.paidMinutes)}"
                                        time != null -> ", план ${formatDuration(time.paidMinutes)}"
                                        else -> ", нет смены" }
                            }.padding(vertical = 1.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Text(day.toString(), color = color, fontSize = 14.sp, lineHeight = 16.sp)
                        if (showHours) Row(Modifier.height(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (time != null) {
                                StatusDot(shift?.fact != null, if (selected) color else MaterialTheme.colorScheme.primary)
                                Text(calendarHours(time.paidMinutes), color = color, fontSize = 11.sp, lineHeight = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun StatusDot(filled: Boolean, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.size(5.dp).then(if (filled) Modifier.background(color, CircleShape) else Modifier.border(1.dp, color, CircleShape)))
}

@Composable
private fun Legend(filled: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusDot(filled, MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SelectedDay(state: ScheduleState, busy: Boolean, onPlan: () -> Unit, onFact: () -> Unit, onDelete: () -> Unit) {
    val entry = state.selectedShift
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(state.selectedDate.format(DateTimeFormatter.ofPattern("d MMMM, EEE", Russian)),
            style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(when { entry?.fact != null -> "Отработано"; entry != null -> "План"; else -> "Нет смены" },
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
    Spacer(Modifier.height(14.dp))
    if (entry != null) {
        DetailRow("План", "${clock(entry.plan.startMinute)}–${clock(entry.plan.endMinute)}")
        entry.fact?.let { DetailRow("Факт", "${clock(it.startMinute)}–${clock(it.endMinute)}") }
        val time = entry.fact ?: entry.plan
        DetailRow("Перерыв", "${time.breakMinutes} мин · ${if (time.paidBreak) "оплачиваемый" else "неоплачиваемый"}")
        DetailRow("Ставка", "${formatMoney(time.rateKopecks)}/ч")
        DetailRow("Оплачиваемое время", formatDuration(time.paidMinutes))
        DetailRow(if (entry.fact != null) "Заработано" else "Ожидается", formatMoney(time.earningsKopecks))
        Spacer(Modifier.height(14.dp))
        Button(onClick = onFact, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (entry.fact != null) "Изменить фактическое время" else "Подтвердить смену")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPlan, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Изменить план") }
            IconButton(onClick = onDelete, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Удалить смену") }
        }
    } else {
        Text("Свободный день", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onPlan, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
            Text("Запланировать смену")
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, modifier = Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ShiftEditor(date: LocalDate, isFact: Boolean, initial: ShiftTime?, plan: ShiftTime?, defaultRate: Long,
                        busy: Boolean, onClose: () -> Unit, onSave: (ShiftTime) -> Unit) {
    val source = initial ?: if (isFact) plan else null
    var start by rememberSaveable(date, isFact) { mutableStateOf(source?.startMinute) }
    var end by rememberSaveable(date, isFact) { mutableStateOf(source?.endMinute) }
    var pause by rememberSaveable(date, isFact) { mutableStateOf((initial?.breakMinutes ?: 30).toString()) }
    var paid by rememberSaveable(date, isFact) { mutableStateOf(initial?.paidBreak ?: if (isFact) plan?.paidBreak ?: false else false) }
    var rate by rememberSaveable(date, isFact) { mutableStateOf(rateInput(initial?.rateKopecks ?: if (isFact) plan?.rateKopecks ?: defaultRate else defaultRate)) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    fun entry(): ShiftTime? {
        val s = start ?: return null
        val e = end ?: return null
        val p = pause.toIntOrNull() ?: return null
        val r = parseRateKopecks(rate) ?: return null
        return ShiftTime(s, e, p, paid, r)
    }
    val time = entry()
    val valid = time != null && runCatching { time.validate() }.isSuccess
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isFact) "Фактическое время" else "План смены", style = MaterialTheme.typography.titleLarge)
                Text(date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClose, enabled = !busy) { Icon(Icons.Outlined.Close, "Закрыть форму") }
        }
        if (isFact && initial == null) Text("Время заполнено из плана. При необходимости измените его перед подтверждением.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TimeField("Начало", start, !busy, Modifier.weight(1f)) { start = it; error = null }
            TimeField("Конец", end, !busy, Modifier.weight(1f)) { end = it; error = null }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = pause, onValueChange = { pause = it; error = null }, label = { Text("Перерыв, мин") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !busy,
                modifier = Modifier.weight(1f), isError = pause.toIntOrNull() == null)
            OutlinedTextField(value = rate, onValueChange = { rate = it; error = null }, label = { Text("Ставка, ₽/ч") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !busy,
                modifier = Modifier.weight(1f), isError = parseRateKopecks(rate) == null)
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy) { paid = !paid }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = paid, onCheckedChange = { paid = it }, enabled = !busy)
            Text("Оплачиваемый перерыв", style = MaterialTheme.typography.bodyMedium)
        }
        if (valid) Text("${formatDuration(time.paidMinutes)} · ${formatMoney(time.earningsKopecks)}", color = MaterialTheme.colorScheme.primary)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button(onClick = {
            val candidate = entry()
            error = when {
                start == null || end == null -> "Укажите начало и конец смены"
                pause.toIntOrNull() == null -> "Укажите перерыв в целых минутах"
                parseRateKopecks(rate) == null -> "Укажите ставку от 0 до 10 000 000 ₽, до двух знаков после запятой"
                else -> runCatching { candidate!!.validate() }.exceptionOrNull()?.message
            }
            if (error == null && candidate != null) onSave(candidate)
        }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) {
            Text(if (busy) "Сохранение…" else if (isFact && initial == null) "Подтвердить" else "Сохранить")
        }
    }
}

@Composable
private fun TimeField(label: String, minutes: Int?, enabled: Boolean, modifier: Modifier, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    Column(modifier) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        OutlinedButton(onClick = {
            val current = minutes ?: (LocalTime.now().hour * 60)
            TimePickerDialog(context, { _, h, m -> onChange(h * 60 + m) }, current / 60, current % 60, true).show()
        }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .semantics { contentDescription = "$label смены" }, shape = RoundedCornerShape(8.dp)) {
            Text(minutes?.let(::clock) ?: "Указать", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SettingsSheet(defaultRate: Long, busy: Boolean, amoled: Boolean, onAmoled: (Boolean) -> Unit,
                          onSaveRate: (Long) -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    var rate by rememberSaveable(defaultRate) { mutableStateOf(rateInput(defaultRate)) }
    val parsed = parseRateKopecks(rate)
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Настройки", style = MaterialTheme.typography.titleLarge)
        Text("Оформление", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = amoled, enabled = !busy, role = Role.Switch, onValueChange = onAmoled)
            .padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("AMOLED-тема", style = MaterialTheme.typography.bodyLarge)
                Text(if (amoled) "Черный фон, синий акцент" else "Выключена · графитовый фон",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = amoled, onCheckedChange = null, enabled = !busy)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("Ставка для новых смен, ₽/ч") },
            supportingText = { Text("Ставка существующих смен не изменится") },
            isError = parsed == null, singleLine = true, enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Button(onClick = { parsed?.let(onSaveRate) }, enabled = !busy && parsed != null, modifier = Modifier.fillMaxWidth()) { Text("Сохранить ставку") }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
        Text("Сохраните файл, чтобы перенести смены на другой телефон или восстановить их после переустановки.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onExport, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Сохранить копию в файл") }
        OutlinedButton(onClick = onImport, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Восстановить из файла") }
        Text("Мой график · 0.1.4", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}
