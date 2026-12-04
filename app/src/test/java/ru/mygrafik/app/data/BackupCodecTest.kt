package ru.mygrafik.app.data

import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime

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
        assertThrows(IllegalArgumentException::class.java) { BackupCodec.decode(mutated { it.put("version", 2) }) }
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
