package ru.mygrafik.app.data

import ru.mygrafik.app.domain.*
import java.time.YearMonth
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BackupCodecTest {
    private val shift = Shift(LocalDate.of(2026, 11, 5), ShiftTime(540, 1080, 60, false, 45_050),
        ShiftTime(550, 1090, 30, true, 50_000))
    private fun encoded() = BackupCodec.encode(Backup(listOf(shift), 45_050))
    private fun mutated(change: (JSONObject) -> Unit): String = JSONObject(encoded()).also(change).toString()

    @Test fun roundTripPreservesPlanFactBreakAndMoney() {
        assertEquals(Backup(listOf(shift), 45_050), BackupCodec.decode(encoded()))
    }
    @Test fun emptyBackupAndPlannedOnlyShiftRoundTrip() {
        listOf(Backup(emptyList(), 0), Backup(listOf(shift.copy(fact = null)), 500)).forEach {
            assertEquals(it, BackupCodec.decode(BackupCodec.encode(it)))
        }
    }
    @Test fun unknownVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("version", 3) }) }
    }
    @Test fun v1RestoresShiftsWithoutBonusRules() {
        val old = mutated { it.put("version", 1); it.remove("bonusRules") }
        assertEquals(Backup(listOf(shift), 45_050), BackupCodec.decode(old))
    }
    @Test fun v2PreservesRulesForEachMonthAndRejectsBrokenThresholds() {
        val rules = BonusRules(true, Availability.FULL, 9570, TierMode.SUM, listOf(BonusTier(80, 300_050)))
        val month = YearMonth.from(shift.date)
        val backup = Backup(listOf(shift), 45_050, mapOf(month to rules))
        val json = JSONObject(BackupCodec.encode(backup))
        assertEquals(backup, BackupCodec.decode(json.toString()))
        json.getJSONObject("bonusRules").getJSONObject(month.toString()).getJSONArray("tiers")
            .getJSONObject(0).put("hours", 80.5)
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(json.toString()) }
    }
    @Test fun wrongApplicationIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("format", "other") }) }
    }
    @Test fun duplicateDatesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(mutated { it.getJSONArray("shifts").put(it.getJSONArray("shifts").get(0)) })
        }
    }
    @Test fun badFactDoesNotProducePartialBackup() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(mutated { it.getJSONArray("shifts").getJSONObject(0).getJSONObject("fact").put("endMinute", 1) })
        }
    }
    @Test fun fractionalAndOverflowMinutesAreRejected() {
        listOf<Number>(540.5, Long.MAX_VALUE).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                BackupCodec.decode(mutated { it.getJSONArray("shifts").getJSONObject(0).getJSONObject("plan").put("startMinute", bad) })
            }
        }
    }
    @Test fun stringNumberIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("defaultRateKopecks", "50000") }) }
    }
    @Test fun oversizedFileIsRejectedBeforeParsing() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(" ".repeat(BackupCodec.MAX_BYTES + 1)) }
    }
}
