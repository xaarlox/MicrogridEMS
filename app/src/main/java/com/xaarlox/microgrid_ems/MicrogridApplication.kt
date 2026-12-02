package com.xaarlox.microgrid_ems

import android.app.Application
import android.util.Log
import com.xaarlox.microgrid_ems.di.AppContainer
import kotlinx.coroutines.launch

/**
 * Application class: creates the dependency container, seeds the registry
 * with demo assets (on first launch) and starts the monitoring engine
 */
class MicrogridApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.applicationScope.launch {
            try {
                container.sourceRepository.seedDefaultsIfEmpty()
            } catch (e: Exception) {
                Log.e(TAG, "Не вдалося наповнити реєстр", e)
            }
            container.engine.start()
        }
    }

    private companion object {
        const val TAG = "MicrogridApp"
    }
}