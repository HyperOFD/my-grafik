package ru.mygrafik.app

import android.app.Application
import androidx.room.Room
import ru.mygrafik.app.data.SettingsRepository
import ru.mygrafik.app.data.ShiftDatabase
import ru.mygrafik.app.data.ShiftRepository

class WorkScheduleApp : Application() {
    val database by lazy {
        Room.databaseBuilder(this, ShiftDatabase::class.java, "work-schedule.db").build()
    }
    val repository by lazy { ShiftRepository(database) }
    val settings by lazy { SettingsRepository(this) }
}
