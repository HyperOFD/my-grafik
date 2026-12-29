package ru.mygrafik.app.ui

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import ru.mygrafik.app.R
import ru.mygrafik.app.data.ThemeMode
import ru.mygrafik.app.domain.DEFAULT_MORNING_BASIS_POINTS
import ru.mygrafik.app.domain.MINUTES_PER_DAY
import ru.mygrafik.app.domain.MIN_NIGHT_BASIS_POINTS
import ru.mygrafik.app.domain.Mentoring
import ru.mygrafik.app.domain.ShiftTime
import ru.mygrafik.app.domain.parseRateKopecks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen(vm: ScheduleViewModel, mode: ThemeMode, state: ScheduleState) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val backup by vm.pendingBackup.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var settings by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDate by rememberSaveable { mutableStateOf("") }
    var deleteDate by rememberSaveable { mutableStateOf<String?>(null) }
    var salary by rememberSaveable { mutableStateOf(false) }
    var bonusEditor by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) vm.exportBackup(it)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) vm.readBackup(it)
    }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    fun edit(mode: String) { editorDate = state.selectedDate.toString(); editor = mode }

    // Keep the shift action accessible right after saving the rates.
    Scaffold(snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = Layout.target + Layout.space)) }) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets).testTag("main-screen")) {
            val split = maxWidth >= 740.dp || (maxWidth >= 480.dp && maxWidth > maxHeight)
            val density = LocalDensity.current
            val overviewScale = when {
                maxHeight < 400.dp -> density.fontScale.coerceAtMost(1.35f)
                maxHeight < 620.dp && maxWidth < 380.dp -> density.fontScale.coerceAtMost(1.4f)
                else -> density.fontScale
            }
            CompositionLocalProvider(LocalDensity provides Density(density.density, overviewScale)) {
                val compact = maxHeight < 680.dp || LocalDensity.current.fontScale > 1.2f
                val showSettings = { settings = true }
                val day: @Composable () -> Unit = {
                    DaySummary(state, busy, compact, { edit("plan") }, { edit("fact") }, { details = true },
                        { vm.selectDate(state.selectedDate.minusDays(1)) })
                }
                if (split) {
                    Row(Modifier.widthIn(max = 1100.dp).fillMaxSize().align(Alignment.Center)
                        .padding(horizontal = Layout.inset, vertical = Layout.space),
                        horizontalArrangement = Arrangement.spacedBy(Layout.margin)) {
                        Column(Modifier.weight(1.25f).fillMaxHeight()) {
                            MonthHeader(state, busy, vm::changeMonth, compact)
                            Calendar(state, !busy && !state.loading, vm::selectDate, Modifier.weight(1f))
                            CalendarLegend(busy) { vm.selectDate(LocalDate.now()) }
                        }
                        Column(Modifier.weight(1f).align(Alignment.CenterVertically),
                            verticalArrangement = Arrangement.spacedBy(if (compact) Layout.small else Layout.gap)) {
                            AppHeader(busy, showSettings)
                            MonthSummary(state, compact) { salary = true }
                            day()
                        }
                    }
                } else {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxSize().align(Alignment.TopCenter)
                        .padding(horizontal = if (compact) Layout.inset else Layout.margin)
                        .padding(bottom = Layout.space)) {
                        if (!compact) {
                            AppHeader(busy, showSettings)
                            HorizontalDivider(Modifier.appearAt(35, lift = 4))
                        }
                        MonthHeader(state, busy, vm::changeMonth, compact, onSettings = if (compact) showSettings else null)
                        MonthSummary(state, compact) { salary = true }
                        Spacer(Modifier.height(if (compact) Layout.space else Layout.inset))
                        Calendar(state, !busy && !state.loading, vm::selectDate, Modifier.weight(1f))
                        CalendarLegend(busy) { vm.selectDate(LocalDate.now()) }
                        day()
                    }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }
    }

    if ((salary || bonusEditor) && !state.loading) {
        ModalBottomSheet(onDismissRequest = { if (!busy) { salary = false; bonusEditor = false } },
            containerColor = MaterialTheme.colorScheme.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            if (bonusEditor) {
                BonusEditor(state.month, state.rules, busy) { rules ->
                    vm.saveBonusRules(state.month, rules) { bonusEditor = false }
                }
            } else {
                PayrollDetails(state) { bonusEditor = true }
            }
        }
    }
    if (details && !state.loading) {
        ModalBottomSheet(onDismissRequest = { if (!busy) details = false }, containerColor = MaterialTheme.colorScheme.surface, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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
        ModalBottomSheet(onDismissRequest = { if (!busy) editor = null }, containerColor = MaterialTheme.colorScheme.surface, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            ShiftEditor(date, isFact, if (isFact) entry?.fact else entry?.plan,
                entry?.plan, state.defaultRate, state.defaultMentorRate, state.mentorEnabled, busy, mode, { editor = null }) { time ->
                vm.save(date, time, isFact) { editor = null }
            }
        }
    }
    if (settings) {
        ModalBottomSheet(onDismissRequest = { if (!busy) settings = false }, containerColor = MaterialTheme.colorScheme.surface, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            SettingsSheet(state.defaultRate, state.defaultMentorRate, state.mentorEnabled, busy, mode, vm::setTheme,
                onSaveRates = { rate, mentorRate, enabled -> vm.setDefaultRates(rate, mentorRate, enabled) { settings = false } },
                onExport = { settings = false; export.launch("my-grafik-${LocalDate.now()}.json") },
                onImport = { settings = false; import.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) })
        }
    }
    deleteDate?.let { date ->
        AlertDialog(onDismissRequest = { if (!busy) deleteDate = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Удалить смену?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("План и фактическое время за ${LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Russian))} будут удалены.") },
            confirmButton = { TextButton(enabled = !busy, onClick = { vm.delete(LocalDate.parse(date)); deleteDate = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleteDate = null }) { Text("Отмена") } })
    }
    backup?.let { copy ->
        AlertDialog(onDismissRequest = vm::cancelRestore,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Восстановить данные?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("Смен в копии: ${copy.shifts.size}. Смены, настройки ставок и условия премий будут заменены данными из файла. Это действие нельзя отменить.") },
            confirmButton = { TextButton(enabled = !busy, onClick = vm::restoreBackup) { Text("Заменить данные") } },
            dismissButton = { TextButton(enabled = !busy, onClick = vm::cancelRestore) { Text("Отмена") } })
    }
}

@Composable
private fun SelectedDay(state: ScheduleState, busy: Boolean, onPlan: () -> Unit, onFact: () -> Unit, onDelete: () -> Unit) {
    val entry = state.selectedShift
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(state.selectedDate.format(DateTimeFormatter.ofPattern("d MMMM, EEE", Russian)),
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        Text(when { entry?.fact != null -> "Отработано"; entry != null -> "План"; else -> "Нет смены" },
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
    Spacer(Modifier.height(14.dp))
    if (entry != null) {
        DetailRow("План", entry.plan.timeRange())
        entry.plan.mentoring?.let { DetailRow("Обучение по плану", it.timeRange()) }
        entry.fact?.let { DetailRow("Факт", it.timeRange()) }
        if (entry.fact != null && (entry.fact.mentoring != null || entry.plan.mentoring != null)) {
            DetailRow("Обучение по факту", entry.fact.mentoring?.timeRange() ?: "Не было")
        }
        val time = entry.fact ?: entry.plan
        DetailRow("Перерыв", "${time.breakMinutes} мин · ${if (time.paidBreak) "оплачиваемый" else "неоплачиваемый"}")
        DetailRow("Ставка", "${formatMoney(time.rateKopecks)}/ч")
        DetailRow("Оплачиваемое время", formatDuration(time.paidMinutes))
        if (time.mentoring != null) {
            DetailRow("Ставка наставника", "${formatMoney(time.mentoring.rateKopecks)}/ч")
            MentoringDetails(time)
        }
        if (time.hasNightTime) NightPremiumDetails(time)
        if ((time.hasNightTime || time.mentoring != null) && !time.paidBreak && time.breakMinutes > 0) {
            DetailRow("Начало перерыва", clock(time.breakStartOnTimeline % MINUTES_PER_DAY))
        }
        DetailRow(if (entry.fact != null) "Заработано" else "Ожидается", formatMoney(time.earningsKopecks))
        Spacer(Modifier.height(14.dp))
        PrimaryAction(if (entry.fact != null) "Изменить фактическое время" else "Подтвердить смену", !busy, onFact)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPlan, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Изменить план") }
            IconButton(onClick = onDelete, enabled = !busy) { Icon(Icons.Outlined.DeleteOutline, "Удалить смену") }
        }
    } else {
        Text("Свободный день", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        PrimaryAction("Запланировать смену", !busy, onPlan)
    }
}

@Composable
private fun MentoringDetails(time: ShiftTime) {
    val totals = time.totals
    val ordinaryMinutes = totals.paidMinutes - totals.mentoringMinutes
    val ordinaryPay = time.ordinaryPayKopecks
    if (ordinaryMinutes > 0) DetailRow("Обычная работа", "${formatDuration(ordinaryMinutes)} · ${formatMoney(ordinaryPay)}")
    DetailRow("Обучение", "${formatDuration(totals.mentoringMinutes)} · ${formatMoney(totals.baseKopecks - ordinaryPay)}")
}

@Composable
private fun NightPremiumDetails(time: ShiftTime) {
    val totals = time.totals
    if (totals.eveningMinutes > 0) DetailRow("22:00–00:00 · +${rateInput(time.eveningBasisPoints.toLong())}%",
        "${formatDuration(totals.eveningMinutes)} · +${formatMoney(totals.eveningKopecks)}")
    if (totals.morningMinutes > 0) DetailRow("00:00–06:00 · +${rateInput(time.morningBasisPoints.toLong())}%",
        "${formatDuration(totals.morningMinutes)} · +${formatMoney(totals.morningKopecks)}")
}

@Composable
internal fun DetailRow(label: String, value: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth().padding(vertical = Layout.space), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, modifier = Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ShiftEditor(date: LocalDate, isFact: Boolean, initial: ShiftTime?, plan: ShiftTime?, defaultRate: Long,
                        defaultMentorRate: Long?, mentorEnabled: Boolean,
                        busy: Boolean, mode: ThemeMode, onClose: () -> Unit, onSave: (ShiftTime) -> Unit) {
    val source = initial ?: if (isFact) plan else null
    var start by rememberSaveable(date, isFact) { mutableStateOf(source?.startMinute) }
    var end by rememberSaveable(date, isFact) { mutableStateOf(source?.endMinute) }
    var pause by rememberSaveable(date, isFact) {
        mutableStateOf((initial?.breakMinutes ?: source?.takeIf { it.hasNightTime || it.mentoring != null }?.breakMinutes ?: 30).toString())
    }
    var paid by rememberSaveable(date, isFact) { mutableStateOf(source?.paidBreak ?: false) }
    var rate by rememberSaveable(date, isFact) { mutableStateOf(rateInput(source?.rateKopecks ?: defaultRate)) }
    var training by rememberSaveable(date, isFact) { mutableStateOf(source?.mentoring != null) }
    var trainingStart by rememberSaveable(date, isFact) { mutableStateOf(source?.mentoring?.startMinute) }
    var trainingEnd by rememberSaveable(date, isFact) { mutableStateOf(source?.mentoring?.endMinute) }
    var mentorRate by rememberSaveable(date, isFact) {
        mutableStateOf((source?.mentoring?.rateKopecks ?: defaultMentorRate)?.let(::rateInput).orEmpty())
    }
    var breakStart by rememberSaveable(date, isFact) { mutableStateOf(source?.breakStartMinute) }
    var eveningPercent by rememberSaveable(date, isFact) {
        mutableStateOf(rateInput((source?.eveningBasisPoints ?: MIN_NIGHT_BASIS_POINTS).toLong()))
    }
    var morningPercent by rememberSaveable(date, isFact) {
        mutableStateOf(rateInput((source?.morningBasisPoints ?: DEFAULT_MORNING_BASIS_POINTS).toLong()))
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val interval = if (start != null && end != null) ShiftTime(start!!, end!!, 0, true, 0) else null
    val hasNight = interval?.hasNightTime == true
    val showBreakTime = hasNight || training
    val parsedRate = parseRateKopecks(rate)
    val parsedMentorRate = parseRateKopecks(mentorRate)
    val eveningRate = if (hasNight) parseRateKopecks(eveningPercent)?.toInt() else MIN_NIGHT_BASIS_POINTS
    val morningRate = if (hasNight) parseRateKopecks(morningPercent)?.toInt() else DEFAULT_MORNING_BASIS_POINTS
    fun entry(): ShiftTime? {
        val s = start ?: return null
        val e = end ?: return null
        val p = pause.toIntOrNull() ?: return null
        val r = parsedRate ?: return null
        val mentoring = if (training) Mentoring(trainingStart ?: s, trainingEnd ?: e, parsedMentorRate ?: return null) else null
        return ShiftTime(s, e, p, paid, r, breakStart.takeIf { showBreakTime && !paid && p > 0 },
            eveningRate ?: return null, morningRate ?: return null, mentoring)
    }
    val time = entry()
    val valid = time != null && runCatching { time.validate() }.isSuccess
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Layout.margin).padding(bottom = Layout.margin), verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (isFact) "Фактическое время" else "План смены", style = MaterialTheme.typography.headlineMedium)
                Text(date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Russian)), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onClose, enabled = !busy) { Icon(Icons.Outlined.Close, "Закрыть форму") }
        }
        if (isFact && initial == null) Text("Время заполнено из плана. При необходимости измените его перед подтверждением.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Column {
            AdaptiveFieldPair { fieldModifier ->
                TimeField("Начало", start, !busy, mode, fieldModifier, "Начало смены") { start = it; error = null }
                TimeField("Конец", end, !busy, mode, fieldModifier, "Конец смены") { end = it; error = null }
            }
            AnimatedFields(end == null) {
                Text("Для ночной смены укажите время окончания на следующее утро.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AnimatedFields(interval?.overnight == true) {
                Text("Окончание на следующий день · ${date.plusDays(1).format(DateTimeFormatter.ofPattern("d MMMM", Russian))}")
            }
        }
        AdaptiveFieldPair { fieldModifier ->
            OutlinedTextField(value = pause, onValueChange = { pause = it; error = null }, label = { Text("Перерыв, мин") },
                shape = MaterialTheme.shapes.small, colors = fieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, enabled = !busy,
                modifier = fieldModifier, isError = pause.toIntOrNull() == null)
            OutlinedTextField(value = rate, onValueChange = { rate = it; error = null }, label = { Text("Ставка, ₽/ч") },
                shape = MaterialTheme.shapes.small, colors = fieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, enabled = !busy,
                modifier = fieldModifier, isError = parsedRate == null)
        }
        Column {
            ShiftCheckbox("Оплачиваемый перерыв", paid, !busy) { paid = it; error = null }
            if (mentorEnabled || source?.mentoring != null) {
                Spacer(Modifier.height(Layout.gap))
                ShiftCheckbox("Обучение сотрудника", training, !busy) { training = it; error = null }
            }
            AnimatedFields(training) {
                AdaptiveFieldPair { fieldModifier ->
                    TimeField("Начало обучения", trainingStart ?: start, !busy, mode, fieldModifier) { trainingStart = it; error = null }
                    TimeField("Конец обучения", trainingEnd ?: end, !busy, mode, fieldModifier) { trainingEnd = it; error = null }
                }
                MentorRateField(mentorRate, parsedRate, !busy, optional = false) { mentorRate = it; error = null }
            }
            AnimatedFields(hasNight) {
                Text("Ночная доплата к часовой ставке", style = MaterialTheme.typography.titleSmall)
                AdaptiveFieldPair { fieldModifier ->
                    NightRateField("22:00–00:00, %", eveningPercent, !busy, fieldModifier) { eveningPercent = it; error = null }
                    NightRateField("00:00–06:00, %", morningPercent, !busy, fieldModifier) { morningPercent = it; error = null }
                }
            }
            val pauseMinutes = pause.toIntOrNull() ?: 0
            val showStart = showBreakTime && !paid && interval != null && pauseMinutes in 1..interval.duration
            AnimatedFields(showStart) {
                val automatic = interval?.let {
                    it.copy(breakMinutes = pauseMinutes.coerceIn(0, it.duration)).breakStartOnTimeline % MINUTES_PER_DAY
                }
                Column {
                    TimeField("Начало перерыва", breakStart ?: automatic, !busy, mode, Modifier.fillMaxWidth()) {
                        breakStart = it
                        error = null
                    }
                    AnimatedFields(breakStart == null) {
                        Text("По умолчанию перерыв стоит в середине смены. Укажите фактическое время, если оно отличалось.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().animateContentSize(tween(Motion.Enter)),
                verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
                if (valid) {
                    Surface(Modifier.padding(top = Layout.gap), shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(Layout.gap), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(formatDuration(time.paidMinutes), style = MaterialTheme.typography.titleSmall)
                            Text(formatMoney(time.earningsKopecks), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    if (training) MentoringDetails(time)
                    if (time.hasNightTime) NightPremiumDetails(time)
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        PrimaryAction(if (busy) "Сохранение…" else if (isFact && initial == null) "Подтвердить" else "Сохранить",
            enabled = !busy, onClick = {
            val candidate = entry()
            error = when {
                start == null || end == null -> "Укажите начало и конец смены"
                pause.toIntOrNull() == null -> "Укажите перерыв в целых минутах"
                parsedRate == null -> "Укажите ставку от 0 до 10 000 000 ₽, до двух знаков после запятой"
                training && parsedMentorRate == null -> "Укажите ставку наставника, до двух знаков после запятой"
                eveningRate == null || morningRate == null -> "Укажите ночную доплату от 20 до 10 000%, до двух знаков после запятой"
                else -> runCatching { candidate!!.validate() }.exceptionOrNull()?.message
            }
            if (error == null && candidate != null) onSave(candidate)
        })
    }
}

@Composable
private fun AnimatedFields(visible: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(Motion.Enter), expandFrom = Alignment.Top) + fadeIn(tween(Motion.Enter)),
        exit = shrinkVertically(tween(Motion.Exit), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.Quick)),
    ) {
        // Keep the gap inside the transition so it also collapses to zero.
        Column(Modifier.fillMaxWidth().padding(top = Layout.gap),
            verticalArrangement = Arrangement.spacedBy(Layout.gap), content = content)
    }
}

@Composable
private fun ShiftCheckbox(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
        .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onChange)
        .heightIn(min = Layout.target), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Layout.gap)) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun NightRateField(label: String, value: String, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), enabled = enabled,
        singleLine = true, modifier = modifier)
}

@Composable
private fun AdaptiveFieldPair(content: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 195.dp * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(Layout.gap)) { content(Modifier.fillMaxWidth()) }
        } else Row(horizontalArrangement = Arrangement.spacedBy(Layout.gap)) { content(Modifier.weight(1f)) }
    }
}

@Composable
private fun TimeField(label: String, minutes: Int?, enabled: Boolean, mode: ThemeMode, modifier: Modifier,
                      description: String = label, onChange: (Int) -> Unit) {
    val context = LocalContext.current
    Column(modifier) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        Surface(onClick = {
            val current = minutes ?: (LocalTime.now().hour * 60)
            val theme = when (mode) {
                ThemeMode.Light -> R.style.TimeDialogLight
                ThemeMode.Graphite -> R.style.TimeDialogDark
                ThemeMode.Amoled -> R.style.TimeDialogAmoled
            }
            TimePickerDialog(context, theme, { _, h, m -> onChange(h * 60 + m) }, current / 60, current % 60, true).show()
        }, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .semantics { contentDescription = description },
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.padding(horizontal = Layout.gap, vertical = Layout.space), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
                Icon(Icons.Outlined.Schedule, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(minutes?.let(::clock) ?: "Указать", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
internal fun PrimaryAction(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = Layout.target),
        shape = MaterialTheme.shapes.small, colors = ButtonDefaults.buttonColors(containerColor = Terracotta, contentColor = OnTerracotta)) {
        Text(text, textAlign = TextAlign.Center)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
)

@Composable
private fun ThemeChoice(mode: ThemeMode, current: ThemeMode, enabled: Boolean, onTheme: (ThemeMode) -> Unit, modifier: Modifier, stacked: Boolean = false) {
    val label = when (mode) {
        ThemeMode.Light -> "Светлая"
        ThemeMode.Graphite -> "Графит"
        ThemeMode.Amoled -> "AMOLED"
    }
    val swatch = when (mode) {
        ThemeMode.Light -> Color(0xFFF4EEE5)
        ThemeMode.Graphite -> Color(0xFF35322E)
        ThemeMode.Amoled -> Color.Black
    }
    val selected = current == mode
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
        val choice = Modifier.selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onTheme(mode) })
            .heightIn(min = Layout.target).padding(Layout.space)
        val swatchAndLabel: @Composable () -> Unit = {
            Box(Modifier.size(20.dp).background(swatch, CircleShape), contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(15.dp), tint = if (mode == ThemeMode.Light) OnTerracotta else Color.White)
            }
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
        if (stacked) Row(choice, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Layout.gap)) {
            swatchAndLabel()
        } else Column(choice, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Layout.small)) {
            swatchAndLabel()
        }
    }
}

@Composable
private fun MentorRateField(value: String, ordinaryRate: Long?, enabled: Boolean, optional: Boolean, onChange: (String) -> Unit) {
    val parsed = parseRateKopecks(value)
    val error = when {
        value.isBlank() -> null
        parsed == null -> "Введите сумму до 10 000 000 ₽/ч, до двух знаков после запятой"
        ordinaryRate != null && parsed <= ordinaryRate -> "Ставка наставника должна быть выше обычной"
        else -> null
    }
    val hint = error ?: if (optional) "Можно оставить пустой и указать ставку в смене." else "Действует только в часы обучения."
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text("Ставка наставника, ₽/ч") },
        supportingText = { Text(hint) }, shape = MaterialTheme.shapes.small, colors = fieldColors(),
        isError = error != null, singleLine = true, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SettingsSheet(defaultRate: Long, defaultMentorRate: Long?, mentorEnabled: Boolean,
                          busy: Boolean, mode: ThemeMode, onTheme: (ThemeMode) -> Unit,
                          onSaveRates: (Long, Long?, Boolean) -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    var rate by rememberSaveable(defaultRate) { mutableStateOf(rateInput(defaultRate)) }
    var mentoring by rememberSaveable(mentorEnabled) { mutableStateOf(mentorEnabled) }
    var mentorRate by rememberSaveable(defaultMentorRate) { mutableStateOf(defaultMentorRate?.let(::rateInput).orEmpty()) }
    val parsed = parseRateKopecks(rate)
    val parsedMentor = parseRateKopecks(mentorRate)
    val valid = parsed != null && (!mentoring || mentorRate.isBlank() || (parsedMentor != null && parsedMentor > parsed))
    Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = Layout.margin)
        .padding(bottom = Layout.margin), verticalArrangement = Arrangement.spacedBy(Layout.gap)) {
        Text("Настройки", style = MaterialTheme.typography.headlineMedium)
        Text("Оформление", style = MaterialTheme.typography.titleSmall)
        BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
            if (maxWidth < 210.dp * LocalDensity.current.fontScale) {
                Column(verticalArrangement = Arrangement.spacedBy(Layout.small)) {
                    ThemeMode.entries.forEach { ThemeChoice(it, mode, !busy, onTheme, Modifier.fillMaxWidth(), stacked = true) }
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(Layout.space)) {
                ThemeMode.entries.forEach { ThemeChoice(it, mode, !busy, onTheme, Modifier.weight(1f)) }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = Layout.small))
        OutlinedTextField(value = rate, onValueChange = { rate = it }, label = { Text("Ставка для новых смен, ₽/ч") },
            supportingText = { Text("Применяется при планировании новой смены") },
            shape = MaterialTheme.shapes.small, colors = fieldColors(), isError = parsed == null, singleLine = true, enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
        Column {
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                .toggleable(value = mentoring, enabled = !busy, role = Role.Switch, onValueChange = { mentoring = it })
                .heightIn(min = Layout.target), verticalAlignment = Alignment.CenterVertically) {
                Text("Наставник", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Switch(checked = mentoring, onCheckedChange = null, enabled = !busy)
            }
            AnimatedFields(mentoring) {
                Text("В плане и при подтверждении смены можно будет указать время обучения.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                MentorRateField(mentorRate, parsed, !busy, optional = true) { mentorRate = it }
            }
        }
        val saveLabel = if (mentoring || mentorEnabled) "Сохранить настройки" else "Сохранить ставку"
        PrimaryAction(saveLabel, !busy && valid, { parsed?.let { onSaveRates(it, parsedMentor, mentoring) } })
        HorizontalDivider(Modifier.padding(vertical = Layout.small))
        Text("Резервная копия", style = MaterialTheme.typography.titleLarge)
        Text("Сохраните смены, настройки ставок и условия премий в файл для переноса или восстановления.", color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column {
                BackupAction("Сохранить копию в файл", Icons.Outlined.FileUpload, !busy, onExport)
                HorizontalDivider(Modifier.padding(horizontal = Layout.inset))
                BackupAction("Восстановить из файла", Icons.Outlined.FileDownload, !busy, onImport)
            }
        }
        Text("Мой график · 0.1.10", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun BackupAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = enabled, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.fillMaxWidth().heightIn(min = Layout.target).padding(horizontal = Layout.inset),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Layout.gap)) {
            Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
