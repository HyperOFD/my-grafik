package ru.mygrafik.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class ShiftDatabaseTest {
    private lateinit var db: ShiftDatabase
    private lateinit var repository: ShiftRepository
    private val date = LocalDate.of(2026, 11, 5)
    private val plan = ShiftTime(540, 1080, 60, false, 50_000)
    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ShiftDatabase::class.java).build()
        repository = ShiftRepository(db)
    }
    @After fun close() { db.close() }
    @Test fun oneShiftPerDayAndFactCanBeEditedSeparately() = runBlocking {
        repository.save(Shift(date, plan))
        val fact = plan.copy(startMinute = 560, rateKopecks = 55_000)
        repository.save(Shift(date, plan, fact))
        val rows = repository.all()
        assertEquals(1, rows.size)
        assertEquals(plan, rows.single().plan)
        assertEquals(fact, rows.single().fact)
    }
    @Test fun monthQueryExcludesAdjacentMonths() = runBlocking {
        repository.save(Shift(date, plan))
        repository.save(Shift(date.minusMonths(1), plan))
        assertEquals(listOf(date), repository.observeMonth(YearMonth.from(date)).first().map { it.date })
    }
    @Test fun badRestoreLeavesCurrentDataIntact() = runBlocking {
        val original = Shift(date, plan)
        repository.save(original)
        try {
            repository.replaceAll(listOf(original.copy(date = date.plusDays(1)), original.copy(plan = plan.copy(breakMinutes = 2000))))
            fail("Invalid restore should fail")
        } catch (_: IllegalArgumentException) { }
        assertEquals(listOf(original), repository.all())
    }
    @Test fun restoreReplacesAllShiftsAndDeleteWorks() = runBlocking {
        repository.save(Shift(date, plan))
        val restored = Shift(date.plusDays(1), plan, plan)
        repository.replaceAll(listOf(restored))
        assertEquals(listOf(restored), repository.all())
        repository.delete(restored.date)
        assertTrue(repository.all().isEmpty())
    }
}
