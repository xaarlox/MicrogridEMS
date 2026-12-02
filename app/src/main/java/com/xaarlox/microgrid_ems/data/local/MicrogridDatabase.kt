package com.xaarlox.microgrid_ems.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.xaarlox.microgrid_ems.data.local.dao.AlarmDao
import com.xaarlox.microgrid_ems.data.local.dao.ForecastDao
import com.xaarlox.microgrid_ems.data.local.dao.ReadingDao
import com.xaarlox.microgrid_ems.data.local.dao.SettingsDao
import com.xaarlox.microgrid_ems.data.local.dao.SourceDao
import com.xaarlox.microgrid_ems.data.local.entity.AlarmEntity
import com.xaarlox.microgrid_ems.data.local.entity.EnergyReadingEntity
import com.xaarlox.microgrid_ems.data.local.entity.ForecastHourEntity
import com.xaarlox.microgrid_ems.data.local.entity.SettingsEntity
import com.xaarlox.microgrid_ems.data.local.entity.SourceEntity

@Database(
    entities = [
        SourceEntity::class,
        EnergyReadingEntity::class,
        AlarmEntity::class,
        ForecastHourEntity::class,
        SettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MicrogridDatabase : RoomDatabase() {
    abstract fun sourceDao(): SourceDao
    abstract fun readingDao(): ReadingDao
    abstract fun alarmDao(): AlarmDao
    abstract fun forecastDao(): ForecastDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        private const val DATABASE_NAME = "microgrid.db"

        fun build(context: Context): MicrogridDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                MicrogridDatabase::class.java,
                DATABASE_NAME
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}