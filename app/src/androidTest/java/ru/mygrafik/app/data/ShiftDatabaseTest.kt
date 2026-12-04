package ru.mygrafik.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import ru.mygrafik.app.domain.BonusRules
import ru.mygrafik.app.domain.BonusTier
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
    @get:Rule val migration = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), ShiftDatabase::class.java)
    private lateinit var db: ShiftDatabase
    private lateinit var repository: ShiftRepository
    private val date = LocalDate.of(2026, 11, 5)
    private val plan = ShiftTime(540, 1080, 60, false, 50_000)
    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ShiftDatabase::class.java).build()
        repository = ShiftRepository(db)
    }
    @After fun close() { db.close() }
    @Test fun migrateFromV1PreservesConfirmedShift() {
        val name = "payroll-migration-test"
        migration.createDatabase(name, 1).use { old ->
            old.execSQL("INSERT INTO shifts VALUES ('2026-11-05', 540, 1080, 60, 0, 50000, 540, 1080, 30, 0, 50000)")
        }
        migration.runMigrationsAndValidate(name, 2, true).use { migrated ->
            migrated.query("SELECT fact_breakMinutes FROM shifts WHERE date = '2026-11-05'").use {
                assertTrue(it.moveToFirst())
                assertEquals(30, it.getInt(0))
            }
            migrated.query("SELECT * FROM monthly_bonuses").use { assertEquals(0, it.count) }
        }
    }

    @Test fun backupAndRestoreIncludeMonthlyRules() = runBlocking {
        val month = YearMonth.from(date)
        val rules = BonusRules(tiers = listOf(BonusTier(8, 200_000)))
        repository.saveBonusRules(month, rules)
        repository.save(Shift(date, plan, plan))
        val backup = repository.backup(50_000)
        assertEquals(mapOf(month to rules), backup.bonusRules)
        repository.replaceAll(emptyList())
        assertTrue(repository.backup(50_000).bonusRules.isEmpty())
        repository.replaceAll(backup.shifts, backup.bonusRules)
        assertEquals(backup, repository.backup(50_000))
    }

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
