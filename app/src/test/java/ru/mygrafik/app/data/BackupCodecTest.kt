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
    private val rates = DefaultRates(45_050)
    private fun encoded() = BackupCodec.encode(Backup(listOf(shift), rates))
    private fun mutated(change: (JSONObject) -> Unit): String = JSONObject(encoded()).also(change).toString()

    @Test fun roundTripPreservesPlanFactBreakAndMoney() {
        assertEquals(Backup(listOf(shift), rates), BackupCodec.decode(encoded()))
    }
    @Test fun emptyBackupAndPlannedOnlyShiftRoundTrip() {
        listOf(Backup(emptyList(), DefaultRates(0)), Backup(listOf(shift.copy(fact = null)), DefaultRates(500))).forEach {
            assertEquals(it, BackupCodec.decode(BackupCodec.encode(it)))
        }
    }
    @Test fun unknownVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("version", 6) }) }
    }
    @Test fun v5PreservesDefaultAndDifferentPlanAndFactMentoringRates() {
        val plan = ShiftTime(1320, 360, 30, false, 50_000, 60, 3500, 5500,
            mentoring = Mentoring(1380, 120, 65_050))
        val fact = plan.copy(mentoring = Mentoring(30, 150, 70_000))
        val enabled = DefaultRates(50_000, 60_000, mentorEnabled = true)
        val backup = Backup(listOf(shift.copy(plan = plan, fact = fact)), enabled)
        val json = BackupCodec.encode(backup)
        assertEquals(5, JSONObject(json).getInt("version"))
        assertEquals(backup, BackupCodec.decode(json))
        val noDefault = backup.copy(defaultRates = enabled.copy(mentorRate = null))
        assertEquals(noDefault, BackupCodec.decode(BackupCodec.encode(noDefault)))
        val disabled = backup.copy(defaultRates = enabled.copy(rate = 70_000, mentorEnabled = false))
        assertEquals(disabled, BackupCodec.decode(BackupCodec.encode(disabled)))
    }
    @Test fun disabledMentorRateCanBeLowerButMustStillBeValid() {
        listOf(0, -1, ShiftTime.MAX_RATE_KOPECKS + 1, "65000").forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                BackupCodec.decode(mutated { it.put("defaultMentorRateKopecks", bad) })
            }
        }
    }
    @Test fun enabledMentorRateMustExceedBaseRate() {
        listOf(45_049, 45_050).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) {
                BackupCodec.decode(mutated { it.put("mentorEnabled", true).put("defaultMentorRateKopecks", bad) })
            }
        }
    }
    @Test fun mentorEnabledMustBeABoolean() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(mutated { it.put("mentorEnabled", "true") })
        }
    }
    @Test fun invalidMentoringIntervalAndRateInFactAreRejected() {
        val valid = JSONObject().put("startMinute", 560).put("endMinute", 620).put("rateKopecks", 60_000)
        listOf("startMinute" to 540, "endMinute" to 1100, "startMinute" to 555.5,
            "rateKopecks" to 50_000, "rateKopecks" to "65000").forEach { (key, bad) ->
            val invalid = JSONObject(valid.toString()).put(key, bad)
            assertThrows(IllegalArgumentException::class.java) {
                BackupCodec.decode(mutated {
                    it.getJSONArray("shifts").getJSONObject(0).getJSONObject("fact").put("mentoring", invalid)
                })
            }
        }
    }
    @Test fun v1RestoresShiftsWithoutBonusRules() {
        val old = mutated { it.put("version", 1); it.remove("bonusRules") }
        assertEquals(Backup(listOf(shift), rates), BackupCodec.decode(old))
    }
    @Test fun oldBonusTiersAreIgnoredWhenRestoringV2() {
        val rules = BonusRules(true, Availability.FULL, 9570)
        val month = YearMonth.from(shift.date)
        val backup = Backup(listOf(shift), rates, mapOf(month to rules))
        val json = JSONObject(BackupCodec.encode(backup)).put("version", 2)
        val oldRules = json.getJSONObject("bonusRules").getJSONObject(month.toString())
        oldRules.put("tierMode", "SUM").put("tiers", org.json.JSONArray("[{\"hours\":1,\"kopecks\":500000}]"))
        assertEquals(backup, BackupCodec.decode(json.toString()))
        assertFalse(BackupCodec.encode(BackupCodec.decode(json.toString())).contains("tiers"))
    }
    @Test fun v4PreservesNightRatesWithoutAddingMentoring() {
        val plan = ShiftTime(1320, 360, 30, false, 50_000, 60, 3500, 5500)
        val backup = Backup(listOf(shift.copy(plan = plan, fact = plan.copy(breakStartMinute = 80))), DefaultRates(50_500))
        val json = JSONObject(BackupCodec.encode(backup)).put("version", 4)
        json.remove("defaultMentorRateKopecks")
        json.remove("mentorEnabled")
        val row = json.getJSONArray("shifts").getJSONObject(0)
        row.getJSONObject("plan").remove("mentoring")
        row.getJSONObject("fact").remove("mentoring")
        assertEquals(backup, BackupCodec.decode(json.toString()))
        assertThrows(IllegalArgumentException::class.java) {
            BackupCodec.decode(json.put("version", 2).toString())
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
