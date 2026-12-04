package ru.mygrafik.app.data

import org.json.JSONArray
import org.json.JSONObject
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime
import java.time.LocalDate

data class Backup(val shifts: List<Shift>, val defaultRateKopecks: Long)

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
        return JSONObject().put("format", FORMAT).put("version", 1)
            .put("defaultRateKopecks", backup.defaultRateKopecks).put("shifts", entries).toString(2)
    }

    fun decode(text: String): Backup {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "Файл больше 8 МБ" }
        val root = JSONObject(text)
        require(root.getString("format") == FORMAT) { "Это не резервная копия «Мой график»" }
        require(root.strictLong("version") == 1L) { "Версия резервной копии не поддерживается" }
        val rate = root.strictLong("defaultRateKopecks")
        require(rate in 0..ShiftTime.MAX_RATE_KOPECKS) { "Некорректная ставка в копии" }
        val entries = root.getJSONArray("shifts")
        require(entries.length() <= 73_414) { "Слишком много смен" }
        val shifts = (0 until entries.length()).map { index ->
            val entry = entries.getJSONObject(index)
            Shift(LocalDate.parse(entry.getString("date")), decodeTime(entry.getJSONObject("plan")),
                if (entry.isNull("fact")) null else decodeTime(entry.getJSONObject("fact")))
                .also { it.validate() }
        }
        require(shifts.map { it.date }.distinct().size == shifts.size) { "В копии повторяются даты" }
        return Backup(shifts, rate)
    }

    private fun encodeTime(t: ShiftTime) = JSONObject().put("startMinute", t.startMinute)
        .put("endMinute", t.endMinute).put("breakMinutes", t.breakMinutes)
        .put("paidBreak", t.paidBreak).put("rateKopecks", t.rateKopecks)
    private fun decodeTime(o: JSONObject): ShiftTime {
        require(o.get("paidBreak") is Boolean) { "Некорректный тип перерыва" }
        return ShiftTime(o.strictInt("startMinute"), o.strictInt("endMinute"),
            o.strictInt("breakMinutes"), o.getBoolean("paidBreak"), o.strictLong("rateKopecks"))
    }
    private fun JSONObject.strictLong(key: String): Long {
        val value = get(key)
        require(value is Int || value is Long) { "Некорректное целое число: $key" }
        return (value as Number).toLong()
    }
    private fun JSONObject.strictInt(key: String): Int {
        val value = strictLong(key)
        require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) { "Число вне диапазона: $key" }
        return value.toInt()
    }
}
