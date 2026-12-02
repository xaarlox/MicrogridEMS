package com.xaarlox.microgrid_ems.di

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.xaarlox.microgrid_ems.MicrogridApplication
import com.xaarlox.microgrid_ems.ui.alarms.AlarmsViewModel
import com.xaarlox.microgrid_ems.ui.analytics.AnalyticsViewModel
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardViewModel
import com.xaarlox.microgrid_ems.ui.forecast.ForecastViewModel
import com.xaarlox.microgrid_ems.ui.settings.SettingsViewModel
import com.xaarlox.microgrid_ems.ui.sources.SourceEditViewModel
import com.xaarlox.microgrid_ems.ui.sources.SourcesViewModel

/**
 * ViewModel factories: dependencies come from [AppContainer]
 */
object AppViewModelProvider {

    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { DashboardViewModel(container().engine, container().alarmRepository) }
        initializer { SourcesViewModel(container().sourceRepository) }
        initializer {
            ForecastViewModel(
                container().forecastRepository,
                container().settingsRepository,
                container().sourceRepository
            )
        }
        initializer { AnalyticsViewModel(container().readingRepository) }
        initializer { AlarmsViewModel(container().alarmRepository) }
        initializer { SettingsViewModel(container().settingsRepository) }
    }

    /** Factory for the edit form with an id parameter (null — new asset) */
    fun sourceEditFactory(sourceId: Long?): ViewModelProvider.Factory = viewModelFactory {
        initializer { SourceEditViewModel(sourceId, container().sourceRepository) }
    }

    private fun CreationExtras.container(): AppContainer =
        (this[APPLICATION_KEY] as MicrogridApplication).container
}