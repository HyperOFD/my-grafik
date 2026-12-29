package ru.mygrafik.app.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import ru.mygrafik.app.domain.BonusRules
import ru.mygrafik.app.domain.Mentoring
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.migratedMorningRate
import ru.mygrafik.app.domain.MIN_NIGHT_BASIS_POINTS
import ru.mygrafik.app.domain.validateSchedule
import ru.mygrafik.app.domain.ShiftTime
import java.time.LocalDate
import java.time.YearMonth

data class TimeColumns(
    val startMinute: Int,
    val endMinute: Int,
    val breakMinutes: Int,
    val paidBreak: Boolean,
    val rateKopecks: Long,
    val breakStartMinute: Int?,
    val nightBasisPoints: Int?, // Stored column name from schema 3, now the evening rate.
    val morningBasisPoints: Int?,
    @Embedded(prefix = "mentoring_") val mentoring: Mentoring?,
) {
    fun toDomain(): ShiftTime {
        val eveningRate = nightBasisPoints ?: MIN_NIGHT_BASIS_POINTS
        return ShiftTime(startMinute, endMinute, breakMinutes, paidBreak, rateKopecks, breakStartMinute,
            eveningRate, morningBasisPoints ?: migratedMorningRate(eveningRate), mentoring)
    }
}

@Entity(tableName = "shifts")
data class ShiftEntity(
    @PrimaryKey val date: String,
    @Embedded(prefix = "plan_") val plan: TimeColumns,
    @Embedded(prefix = "fact_") val fact: TimeColumns?,
) {
    fun toDomain() = Shift(LocalDate.parse(date), plan.toDomain(), fact?.toDomain())
}

private fun ShiftTime.toColumns() = TimeColumns(startMinute, endMinute, breakMinutes, paidBreak, rateKopecks,
    breakStartMinute, eveningBasisPoints, morningBasisPoints, mentoring)
private fun Shift.toEntity() = ShiftEntity(date.toString(), plan.toColumns(), fact?.toColumns())

@Entity(tableName = "monthly_bonuses")
data class MonthlyBonusEntity(@PrimaryKey val month: String, val rulesJson: String)

private fun List<MonthlyBonusEntity>.rulesByMonth() =
    associate { YearMonth.parse(it.month) to decodeBonusRules(JSONObject(it.rulesJson)) }

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shifts WHERE date BETWEEN :first AND :last ORDER BY date")
    fun observeMonth(first: String, last: String): Flow<List<ShiftEntity>>
    @Query("SELECT * FROM shifts WHERE date BETWEEN :first AND :last ORDER BY date")
    suspend fun shiftsBetween(first: String, last: String): List<ShiftEntity>
    @Query("SELECT * FROM monthly_bonuses WHERE month BETWEEN :first AND :last")
    suspend fun bonusesBetween(first: String, last: String): List<MonthlyBonusEntity>
    @Query("SELECT * FROM monthly_bonuses")
    suspend fun allBonuses(): List<MonthlyBonusEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveBonuses(entries: List<MonthlyBonusEntity>)
    @Query("DELETE FROM monthly_bonuses")
    suspend fun deleteBonuses()
    @Query("SELECT * FROM shifts ORDER BY date")
    suspend fun all(): List<ShiftEntity>
    @Query("SELECT * FROM shifts WHERE date = :date LIMIT 1")
    suspend fun find(date: String): ShiftEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(shift: ShiftEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(shifts: List<ShiftEntity>)
    @Query("DELETE FROM shifts WHERE date = :date")
    suspend fun delete(date: String)
    @Query("DELETE FROM shifts")
    suspend fun deleteAll()
}

@Database(entities = [ShiftEntity::class, MonthlyBonusEntity::class], version = 5,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5)], exportSchema = true)
abstract class ShiftDatabase : RoomDatabase() { abstract fun shifts(): ShiftDao }

class ShiftRepository(private val db: ShiftDatabase) {
    fun observeMonth(month: YearMonth): Flow<List<Shift>> = db.shifts()
        .observeMonth(month.atDay(1).toString(), month.atEndOfMonth().toString())
        .map { rows -> rows.map { it.toDomain() } }
    suspend fun all(): List<Shift> = db.shifts().all().map { it.toDomain() }
    suspend fun find(date: LocalDate): Shift? = db.shifts().find(date.toString())?.toDomain()
    suspend fun save(shift: Shift) {
        shift.validate()
        db.withTransaction {
            find(shift.date.minusDays(1))?.checkNext(shift)
            shift.checkNext(find(shift.date.plusDays(1)))
            db.shifts().upsert(shift.toEntity())
        }
    }
    suspend fun delete(date: LocalDate) = db.shifts().delete(date.toString())
    fun observePayrollInputs(month: YearMonth) = db.invalidationTracker
        .createFlow("shifts", "monthly_bonuses").map {
            val january = month.withMonth(1)
            db.withTransaction {
                val shifts = db.shifts().shiftsBetween(january.atDay(1).minusDays(1).toString(), month.atEndOfMonth().toString())
                val rules = db.shifts().bonusesBetween(january.toString(), month.toString())
                shifts.map { it.toDomain() } to rules.rulesByMonth()
            }
        }

    suspend fun saveBonusRules(month: YearMonth, rules: BonusRules) {
        db.shifts().saveBonuses(listOf(MonthlyBonusEntity(month.toString(), rules.toJson().toString())))
    }

    suspend fun backup(rates: DefaultRates): Backup = db.withTransaction {
        Backup(all(), rates, db.shifts().allBonuses().rulesByMonth())
    }

    suspend fun replaceAll(shifts: List<Shift>, rules: Map<YearMonth, BonusRules> = emptyMap()) {
        validateSchedule(shifts)
        db.withTransaction {
            db.shifts().deleteBonuses()
            db.shifts().saveBonuses(rules.map { (month, value) -> MonthlyBonusEntity(month.toString(), value.toJson().toString()) })
            db.shifts().deleteAll()
            db.shifts().insertAll(shifts.map { it.toEntity() })
        }
    }
}
