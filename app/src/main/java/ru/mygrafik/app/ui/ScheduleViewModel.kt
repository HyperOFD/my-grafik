package ru.mygrafik.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.mygrafik.app.WorkScheduleApp
import ru.mygrafik.app.data.Backup
import ru.mygrafik.app.data.DefaultRates
import ru.mygrafik.app.data.ThemeMode
import ru.mygrafik.app.data.BackupCodec
import ru.mygrafik.app.domain.BonusRules
import ru.mygrafik.app.domain.Payroll
import ru.mygrafik.app.domain.calculatePayroll
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime

data class ScheduleState(
    val selectedDate: LocalDate = LocalDate.now(),
    val shifts: List<Shift> = emptyList(),
    val defaultRate: Long = 50_000,
    val defaultMentorRate: Long? = null,
    val mentorEnabled: Boolean = false,
    val loading: Boolean = true,
    val payroll: Payroll? = null,
    val rules: BonusRules = BonusRules(),
) {
    val month: YearMonth get() = YearMonth.from(selectedDate)
    val selectedShift: Shift? get() = shifts.find { it.date == selectedDate }
    val continuingShift: Shift? get() = shifts.find { it.date == selectedDate.minusDays(1) &&
        it.displayedTime.overnight && it.displayedTime.endMinute > 0 }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduleViewModel(application: Application, private val savedStateHandle: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as WorkScheduleApp
    private val selectedDate = MutableStateFlow(
        runCatching { LocalDate.parse(savedStateHandle.get<String>("selectedDate")) }.getOrNull() ?: LocalDate.now()
    )
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()
    val busy = MutableStateFlow(false)
    val pendingBackup = MutableStateFlow<Backup?>(null)
    val theme = app.settings.theme.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val amoled = app.settings.amoled.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val monthState = selectedDate.map { YearMonth.from(it) }.distinctUntilChanged()
        .flatMapLatest { month ->
            val empty = ScheduleState(selectedDate = month.atDay(1))
            app.repository.observePayrollInputs(month).map { (shifts, rules) ->
                empty.copy(shifts = shifts.filter { it.date >= month.atDay(1).minusDays(1) }, loading = false,
                    payroll = calculatePayroll(month, shifts, rules), rules = rules[month] ?: BonusRules())
            }.flowOn(Dispatchers.Default)
                .onStart { emit(empty) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    messageChannel.send("Не удалось прочитать данные месяца. Перезапустите приложение.")
                    emit(empty)
                }
        }
    val state = combine(selectedDate, monthState, app.settings.defaultRates) { date, snapshot, rates ->
        val current = if (snapshot.month == YearMonth.from(date)) snapshot else ScheduleState()
        current.copy(selectedDate = date, defaultRate = rates.rate, defaultMentorRate = rates.mentorRate,
            mentorEnabled = rates.mentorEnabled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScheduleState(selectedDate = selectedDate.value))

    fun saveBonusRules(month: YearMonth, rules: BonusRules, onSaved: () -> Unit) = operation {
        app.repository.saveBonusRules(month, rules)
        onSaved()
    }

    fun selectDate(date: LocalDate) {
        if (date.year in 1900..2100 && !busy.value) {
            selectedDate.value = date
            savedStateHandle["selectedDate"] = date.toString()
        }
    }
    fun changeMonth(delta: Long) = selectDate(selectedDate.value.withDayOfMonth(1).plusMonths(delta))

    private fun operation(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                messageChannel.send(error.message?.take(180) ?: "Не удалось выполнить действие")
            } finally { busy.value = false }
        }
    }

    fun save(date: LocalDate, time: ShiftTime, fact: Boolean, onSaved: () -> Unit) = operation {
        val existing = app.repository.find(date)
        val shift = if (fact) {
            requireNotNull(existing) { "Сначала запланируйте смену" }.copy(fact = time)
        } else Shift(date, time, existing?.fact)
        app.repository.save(shift)
        onSaved()
    }

    fun delete(date: LocalDate) = operation {
        app.repository.delete(date)
        messageChannel.send("Смена удалена")
    }

    fun setDefaultRates(rate: Long, mentorRate: Long?, mentorEnabled: Boolean, onSaved: () -> Unit) = operation {
        val savedMentorRate = if (mentorEnabled) mentorRate else app.settings.defaultRates.first().mentorRate
        app.settings.setDefaultRates(DefaultRates(rate, savedMentorRate, mentorEnabled))
        onSaved()
        messageChannel.send("Ставки для новых смен сохранены")
    }

    fun setTheme(mode: ThemeMode) = operation { app.settings.setTheme(mode) }
    fun setAmoled(enabled: Boolean) = operation { app.settings.setAmoled(enabled) }

    fun exportBackup(uri: Uri) = operation {
        withContext(Dispatchers.IO) {
            val text = BackupCodec.encode(app.repository.backup(app.settings.defaultRates.first()))
            require(text.toByteArray(Charsets.UTF_8).size <= BackupCodec.MAX_BYTES) { "Копия превышает 8 МБ" }
            val stream = requireNotNull(app.contentResolver.openOutputStream(uri, "wt")) { "Не удалось открыть файл" }
            stream.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
        }
        messageChannel.send("Резервная копия сохранена")
    }

    fun readBackup(uri: Uri) = operation {
        pendingBackup.value = withContext(Dispatchers.IO) {
            val input = requireNotNull(app.contentResolver.openInputStream(uri)) { "Не удалось открыть файл" }
            val bytes = input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= BackupCodec.MAX_BYTES) { "Файл больше 8 МБ" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            try { BackupCodec.decode(bytes.toString(Charsets.UTF_8)) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { throw IllegalArgumentException("Копия не прочитана: ${e.message ?: "неверный формат"}") }
        }
    }

    fun cancelRestore() { if (!busy.value) pendingBackup.value = null }
    fun restoreBackup() {
        val backup = pendingBackup.value ?: return
        operation {
            app.repository.replaceAll(backup.shifts, backup.bonusRules)
            app.settings.setDefaultRates(backup.defaultRates)
            pendingBackup.value = null
            messageChannel.send("Восстановлено смен: ${backup.shifts.size}")
        }
    }
}
