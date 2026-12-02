package com.xaarlox.microgrid_ems.di

import android.content.Context
import com.xaarlox.microgrid_ems.data.local.MicrogridDatabase
import com.xaarlox.microgrid_ems.data.remote.NetworkModule
import com.xaarlox.microgrid_ems.data.repository.AlarmRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.ForecastRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.ReadingRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.SettingsRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.SourceRepositoryImpl
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.repository.ForecastRepository
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.repository.TimeProvider
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency injection (an Application-level service locator).
 * All dependencies are created lazily and exist as single instances per process
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** Application-level coroutine scope (lives as long as the process) */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val timeProvider = TimeProvider { System.currentTimeMillis() }

    private val database: MicrogridDatabase by lazy { MicrogridDatabase.build(appContext) }

    val sourceRepository: SourceRepository by lazy {
        SourceRepositoryImpl(database.sourceDao(), timeProvider)
    }
    val readingRepository: ReadingRepository by lazy { ReadingRepositoryImpl(database.readingDao()) }
    val alarmRepository: AlarmRepository by lazy { AlarmRepositoryImpl(database.alarmDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepositoryImpl(database.settingsDao()) }
    val forecastRepository: ForecastRepository by lazy {
        ForecastRepositoryImpl(
            NetworkModule.createOpenMeteoApi(),
            database.forecastDao(),
            timeProvider
        )
    }

    val engine: MicrogridEngine by lazy {
        MicrogridEngine(
            scope = applicationScope,
            sourceRepository = sourceRepository,
            settingsRepository = settingsRepository,
            readingRepository = readingRepository,
            alarmRepository = alarmRepository,
            timeProvider = timeProvider
        )
    }
}