package ru.mygrafik.app.data

import org.json.JSONArray
import org.json.JSONObject
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.migratedMorningRate
import ru.mygrafik.app.domain.MIN_NIGHT_BASIS_POINTS
import ru.mygrafik.app.domain.validateSchedule
import ru.mygrafik.app.domain.ShiftTime
import ru.mygrafik.app.domain.BonusRules
import java.time.YearMonth
import java.time.LocalDate

data class Backup(val shifts: List<Shift>, val defaultRateKopecks: Long, val bonusRules: Map<YearMonth, BonusRules> = emptyMap())

object BackupCodec {
    const val MAX_BYTES = 8 * 1024 * 1024
    private const val FORMAT = "ru.mygrafik.backup"
    fun encode(backup: Backup): String {
        val entries = JSONArray()
        backup.shifts.forEach { shift ->
            shift.validate()
            entries.put(JSONObject().put("date", shift.date.toString())
                .put("plan", encodeTime(shift.plan))
                .put("fact", shift.fact?.let(::encodeTime) ?: JSONObject.NULL))
        }
        val rules = JSONObject()
        backup.bonusRules.forEach { (month, value) -> rules.put(month.toString(), value.toJson()) }
        return JSONObject().put("format", FORMAT).put("version", 4).put("bonusRules", rules)
            .put("defaultRateKopecks", backup.defaultRateKopecks).put("shifts", entries).toString(2)
    }

    fun decode(text: String): Backup {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Файл больше 8 МБ" }
        val root = JSONObject(text)
        require(root.getString("format") == FORMAT) { "Это не резервная копия «Мой график»" }
        val version = root.strictLong("version")
        require(version in 1L..4L) { "Версия резервной копии не поддерживается" }
        val rate = root.strictLong("defaultRateKopecks")
        require(rate in 0..ShiftTime.MAX_RATE_KOPECKS) { "Некорректная ставка в копии" }
        val entries = root.getJSONArray("shifts")
        require(entries.length() <= 73_414) { "Слишком много смен" }
        val shifts = (0 until entries.length()).map { index ->
            val entry = entries.getJSONObject(index)
            Shift(LocalDate.parse(entry.getString("date")), decodeTime(entry.getJSONObject("plan"), version),
                if (entry.isNull("fact")) null else decodeTime(entry.getJSONObject("fact"), version))
        }
        validateSchedule(shifts)
        val rules = if (version == 1L) emptyMap() else {
            val data = root.getJSONObject("bonusRules")
            data.keys().asSequence().associate { key ->
                val month = YearMonth.parse(key)
                require(month.year in 1900..2100 && month.toString() == key) { "Некорректный месяц премий" }
                month to decodeBonusRules(data.getJSONObject(key))
            }
        }
        return Backup(shifts, rate, rules)
    }

    private fun encodeTime(t: ShiftTime) = JSONObject().put("startMinute", t.startMinute)
        .put("endMinute", t.endMinute).put("breakMinutes", t.breakMinutes)
        .put("paidBreak", t.paidBreak).put("rateKopecks", t.rateKopecks)
        .put("breakStartMinute", t.breakStartMinute ?: JSONObject.NULL)
        .put("eveningBasisPoints", t.eveningBasisPoints).put("morningBasisPoints", t.morningBasisPoints)
    private fun decodeTime(o: JSONObject, version: Long): ShiftTime {
        require(o.get("paidBreak") is Boolean) { "Некорректный тип перерыва" }
        val start = o.strictInt("startMinute")
        val end = o.strictInt("endMinute")
        require(version >= 3 || start < end) { "Некорректное время смены в старой копии" }
        val eveningRate = when (version) {
            1L, 2L -> MIN_NIGHT_BASIS_POINTS
            3L -> o.strictInt("nightBasisPoints")
            else -> o.strictInt("eveningBasisPoints")
        }
        return ShiftTime(start, end,
            o.strictInt("breakMinutes"), o.getBoolean("paidBreak"), o.strictLong("rateKopecks"),
            if (version < 3 || o.isNull("breakStartMinute")) null else o.strictInt("breakStartMinute"),
            eveningRate, if (version < 4) migratedMorningRate(eveningRate) else o.strictInt("morningBasisPoints"))
    }
}

internal fun JSONObject.strictLong(key: String): Long {
    val value = get(key)
    require(value is Int || value is Long) { "Некорректное целое число: $key" }
    return (value as Number).toLong()
}
internal fun JSONObject.strictInt(key: String): Int {
    val value = strictLong(key)
    require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "Число вне диапазона: $key" }
    return value.toInt()
}
