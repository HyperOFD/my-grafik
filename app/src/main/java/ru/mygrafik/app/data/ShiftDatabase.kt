package ru.mygrafik.app.data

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
import ru.mygrafik.app.domain.Shift
import ru.mygrafik.app.domain.ShiftTime
import java.time.LocalDate
import java.time.YearMonth

data class TimeColumns(
    val startMinute: Int,
    val endMinute: Int,
    val breakMinutes: Int,
    val paidBreak: Boolean,
    val rateKopecks: Long,
) {
    fun toDomain() = ShiftTime(startMinute, endMinute, breakMinutes, paidBreak, rateKopecks)
}

@Entity(tableName = "shifts")
data class ShiftEntity(
    @PrimaryKey val date: String,
    @Embedded(prefix = "plan_") val plan: TimeColumns,
    @Embedded(prefix = "fact_") val fact: TimeColumns?,
) {
    fun toDomain() = Shift(LocalDate.parse(date), plan.toDomain(), fact?.toDomain())
}

private fun ShiftTime.toColumns() = TimeColumns(startMinute, endMinute, breakMinutes, paidBreak, rateKopecks)
private fun Shift.toEntity() = ShiftEntity(date.toString(), plan.toColumns(), fact?.toColumns())

@Dao
interface ShiftDao {
    @Query("SELECT * FROM shifts WHERE date BETWEEN :first AND :last ORDER BY date")
    fun observeMonth(first: String, last: String): Flow<List<ShiftEntity>>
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

@Database(entities = [ShiftEntity::class], version = 1, exportSchema = true)
abstract class ShiftDatabase : RoomDatabase() { abstract fun shifts(): ShiftDao }

class ShiftRepository(private val db: ShiftDatabase) {
    fun observeMonth(month: YearMonth): Flow<List<Shift>> = db.shifts()
        .observeMonth(month.atDay(1).toString(), month.atEndOfMonth().toString())
        .map { rows -> rows.map { it.toDomain() } }
    suspend fun all(): List<Shift> = db.shifts().all().map { it.toDomain() }
    suspend fun find(date: LocalDate): Shift? = db.shifts().find(date.toString())?.toDomain()
    suspend fun save(shift: Shift) { shift.validate(); db.shifts().upsert(shift.toEntity()) }
    suspend fun delete(date: LocalDate) = db.shifts().delete(date.toString())
    suspend fun replaceAll(shifts: List<Shift>) {
        shifts.forEach { it.validate() }
        require(shifts.map { it.date }.distinct().size == shifts.size) { "Повторяющиеся даты в копии" }
        db.withTransaction {
            db.shifts().deleteAll()
            db.shifts().insertAll(shifts.map { it.toEntity() })
        }
    }
}
