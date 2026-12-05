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
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("version", 5) }) }
    }
    @Test fun v1RestoresShiftsWithoutBonusRules() {
        val old = mutated { it.put("version", 1); it.remove("bonusRules") }
        assertEquals(Backup(listOf(shift), 45_050), BackupCodec.decode(old))
    }
    @Test fun oldBonusTiersAreIgnoredWhenRestoringV2() {
        val rules = BonusRules(true, Availability.FULL, 9570)
        val month = YearMonth.from(shift.date)
        val backup = Backup(listOf(shift), 45_050, mapOf(month to rules))
        val json = JSONObject(BackupCodec.encode(backup)).put("version", 2)
        val oldRules = json.getJSONObject("bonusRules").getJSONObject(month.toString())
        oldRules.put("tierMode", "SUM").put("tiers", org.json.JSONArray("[{\"hours\":1,\"kopecks\":500000}]"))
        assertEquals(backup, BackupCodec.decode(json.toString()))
        assertFalse(BackupCodec.encode(BackupCodec.decode(json.toString())).contains("tiers"))
    }
    @Test fun nightShiftWithDifferentRatesRoundTripsInV4() {
        val plan = ShiftTime(1320, 360, 30, false, 50_000, 60, 3500, 5500)
        val backup = Backup(listOf(shift.copy(plan = plan, fact = plan.copy(breakStartMinute = 80))), 50500)
        val json = BackupCodec.encode(backup)
        assertEquals(backup, BackupCodec.decode(json))
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(JSONObject(json).put("version", 2).toString())
        }
    }
    @Test fun oldSingleRateIsUpgradedForBothPlanAndFact() {
        val json = JSONObject(encoded()).put("version", 3)
        val row = json.getJSONArray("shifts").getJSONObject(0)
        fun oldRate(key: String, rate: Int) = row.getJSONObject(key).apply {
            remove("eveningBasisPoints")
            remove("morningBasisPoints")
            put("nightBasisPoints", rate)
        }
        oldRate("plan", 2_000)
        oldRate("fact", 5_000)
        val restored = BackupCodec.decode(json.toString()).shifts.single()
        assertEquals(2_000, restored.plan.eveningBasisPoints)
        assertEquals(4_000, restored.plan.morningBasisPoints)
        assertEquals(5_000, restored.fact!!.eveningBasisPoints)
        assertEquals(5_000, restored.fact.morningBasisPoints)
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
            BackupCodec.decode(mutated { it.getJSONArray("shifts").getJSONObject(0).getJSONObject("fact").put("endMinute", 1440) })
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
