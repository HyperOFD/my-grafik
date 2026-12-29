package ru.mygrafik.app.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import ru.mygrafik.app.domain.BonusRules
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import ru.mygrafik.app.domain.Mentoring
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
        migration.runMigrationsAndValidate(name, 5, true).use { migrated ->
            migrated.query("SELECT fact_breakMinutes FROM shifts WHERE date = '2026-11-05'").use {
                assertTrue(it.moveToFirst())
                assertEquals(30, it.getInt(0))
            }
            migrated.query("SELECT * FROM monthly_bonuses").use { assertEquals(0, it.count) }
        }
    }

    @Test fun v4MigrationLeavesPlanAndFactWithoutMentoring() = runBlocking {
        val name = "mentoring-migration"
        migration.createDatabase(name, 4).use { old ->
            old.execSQL("""INSERT INTO shifts (date, plan_startMinute, plan_endMinute, plan_breakMinutes,
                plan_paidBreak, plan_rateKopecks, plan_nightBasisPoints, plan_morningBasisPoints,
                fact_startMinute, fact_endMinute, fact_breakMinutes, fact_paidBreak, fact_rateKopecks,
                fact_nightBasisPoints, fact_morningBasisPoints)
                VALUES ('2026-11-05', 540, 1080, 60, 0, 50000, 2000, 4000,
                    550, 1080, 30, 1, 52000, 3000, 5500)""")
        }
        val migrated = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), ShiftDatabase::class.java, name).build()
        try {
            val fact = ShiftTime(550, 1080, 30, true, 52_000, eveningBasisPoints = 3000, morningBasisPoints = 5500)
            assertEquals(Shift(date, plan, fact), ShiftRepository(migrated).find(date))
        } finally {
            migrated.close()
        }
    }

    @Test fun planAndFactMentoringCanBeSavedRestoredAndRemovedIndependently() = runBlocking {
        val planned = plan.copy(mentoring = Mentoring(540, 1080, 65_050))
        val actual = plan.copy(mentoring = Mentoring(600, 720, 70_000))
        val shift = Shift(date, planned, actual)
        repository.save(shift)
        val rates = DefaultRates(50_000, 60_000, mentorEnabled = true)
        val backup = repository.backup(rates)
        assertEquals(Backup(listOf(shift), rates), backup)
        assertEquals(backup.shifts, repository.backup(rates.copy(mentorEnabled = false)).shifts)
        repository.delete(date)
        repository.replaceAll(backup.shifts)
        assertEquals(shift, repository.find(date))
        val noFactMentoring = shift.copy(fact = plan)
        repository.save(noFactMentoring)
        assertEquals(noFactMentoring, repository.find(date))
    }

    @Test fun oldDatabaseRecalculatesAfterMidnightWhilePreservingHigherRates() = runBlocking {
        val name = "single-night-rate"
        migration.createDatabase(name, 3).use { old ->
            old.execSQL("""INSERT INTO shifts (date, plan_startMinute, plan_endMinute, plan_breakMinutes,
                plan_paidBreak, plan_rateKopecks, plan_nightBasisPoints,
                fact_startMinute, fact_endMinute, fact_breakMinutes, fact_paidBreak, fact_rateKopecks, fact_nightBasisPoints)
                VALUES ('2026-11-05', 1320, 360, 0, 0, 50000, 2000, 1320, 360, 0, 0, 50000, 5000)""")
        }
        val migrated = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), ShiftDatabase::class.java, name).build()
        try {
            val entry = ShiftRepository(migrated).find(date)!!
            assertEquals(540_000L, entry.plan.earningsKopecks)
            assertEquals(600_000L, entry.fact!!.earningsKopecks)
        } finally {
            migrated.close()
        }
    }

    @Test fun backupAndRestoreIncludeMonthlyRules() = runBlocking {
        val month = YearMonth.from(date)
        val rules = BonusRules(reliabilityEligible = true)
        repository.saveBonusRules(month, rules)
        repository.save(Shift(date, plan, plan))
        val rates = DefaultRates(50_000)
        val backup = repository.backup(rates)
        assertEquals(mapOf(month to rules), backup.bonusRules)
        repository.replaceAll(emptyList())
        assertTrue(repository.backup(rates).bonusRules.isEmpty())
        repository.replaceAll(backup.shifts, backup.bonusRules)
        assertEquals(backup, repository.backup(rates))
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
    @Test fun yearQueryIncludesPreviousNightAndRejectsOverlaps() = runBlocking {
        val lastDay = LocalDate.of(2026, 12, 31)
        val night = ShiftTime(1320, 360, 30, false, 50_000, 90, 3500, 5500)
        repository.save(Shift(lastDay, night, night))
        val january = repository.observePayrollInputs(YearMonth.of(2027, 1)).first()
        assertEquals(night, january.first.single().fact)
        val next = Shift(lastDay.plusDays(1), plan.copy(startMinute = 359))
        try { repository.save(next); fail("Overlapping plans should fail") } catch (_: IllegalArgumentException) { }
        assertNull(repository.find(next.date))
        repository.save(next.copy(plan = plan.copy(startMinute = 360)))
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
