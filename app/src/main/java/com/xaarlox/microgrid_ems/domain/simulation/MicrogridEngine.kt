package com.xaarlox.microgrid_ems.domain.simulation

import com.xaarlox.microgrid_ems.domain.logic.AlarmDetector
import com.xaarlox.microgrid_ems.domain.logic.AlarmThresholds
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.repository.TimeProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Contract of the real-time monitoring data source.
 * The interface allows testing DashboardViewModel without running the simulation
 */
interface MicrogridMonitor {
    val latest: StateFlow<MicrogridSnapshot?>
    val history: StateFlow<List<MicrogridSnapshot>>
    val faults: StateFlow<FaultState>
    val capacity: StateFlow<InstalledCapacity>
    val lastError: StateFlow<String?>
    fun updateFaults(transform: (FaultState) -> FaultState)
}

/**
 * Microgrid monitoring engine.
 *
 * Every [tickMillis] ms of real time it runs a simulation step equal to
 * `minutesPerTick` minutes of simulated time, and:
 *  1) publishes the snapshot to [latest] / [history] (StateFlow for the UI);
 *  2) stores it in Room (history for analytics);
 *  3) checks alarm conditions and writes new events to the log.
 *
 * The configuration (settings + asset registry + fault scenarios) is combined
 * reactively via `combine`, so registry changes affect the simulation immediately
 */
class MicrogridEngine(
    private val scope: CoroutineScope,
    sourceRepository: SourceRepository,
    settingsRepository: SettingsRepository,
    private val readingRepository: ReadingRepository,
    private val alarmRepository: AlarmRepository,
    private val timeProvider: TimeProvider,
    private val simulator: MicrogridSimulator = MicrogridSimulator(),
    private val tickMillis: Long = 1_000L,
    private val historySize: Int = 96
) : MicrogridMonitor {

    private val _latest = MutableStateFlow<MicrogridSnapshot?>(null)
    override val latest: StateFlow<MicrogridSnapshot?> = _latest.asStateFlow()

    private val _history = MutableStateFlow<List<MicrogridSnapshot>>(emptyList())
    override val history: StateFlow<List<MicrogridSnapshot>> = _history.asStateFlow()

    private val _faults = MutableStateFlow(FaultState())
    override val faults: StateFlow<FaultState> = _faults.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    override val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val config: StateFlow<SimulationConfig?> = combine(
        settingsRepository.settings,
        sourceRepository.observeSources(),
        _faults
    ) { settings, sources, faults ->
        SimulationConfig(settings, InstalledCapacity.from(sources), faults)
    }.stateIn(scope, SharingStarted.Eagerly, null)

    private val _capacity = MutableStateFlow(InstalledCapacity())
    override val capacity: StateFlow<InstalledCapacity> = _capacity.asStateFlow()

    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { runLoop() }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    override fun updateFaults(transform: (FaultState) -> FaultState) {
        _faults.update(transform)
    }

    private suspend fun runLoop() {
        // Restore simulated time and SoC from the last stored record
        val last = safely { readingRepository.getLatest() }
        var timestamp = last?.let { it.timestamp + it.intervalMinutes * 60_000L }
            ?: (timeProvider.now() / 60_000L * 60_000L)
        var soc = last?.socPercent ?: 60.0
        _history.value = safely { readingRepository.getRecent(historySize) }.orEmpty()
        _latest.value = last

        var activeAlarms = emptySet<Pair<AlarmType, AlarmSeverity>>()
        var ticks = 0L

        while (currentCoroutineContext().isActive) {
            val cfg = config.filterNotNull().first()
            _capacity.value = cfg.capacity

            if (cfg.settings.simulationEnabled) {
                val snapshot = simulator.step(timestamp, cfg, soc)
                soc = snapshot.socPercent
                timestamp += cfg.settings.minutesPerTick * 60_000L

                _latest.value = snapshot
                _history.update { (it + snapshot).takeLast(historySize) }

                val detector = AlarmDetector(
                    AlarmThresholds(
                        lowSocPercent = cfg.settings.lowSocAlarmPercent,
                        socMinPercent = cfg.settings.socMinPercent,
                        gridLimitKw = cfg.settings.gridLimitKw
                    )
                )
                val detected = detector.evaluate(snapshot, cfg.capacity.hasBattery)
                val fresh = AlarmDetector.newAlarms(detected, activeAlarms)
                activeAlarms = detected.map { it.key }.toSet()

                safely {
                    readingRepository.save(snapshot)
                    if (fresh.isNotEmpty()) alarmRepository.add(fresh.map { it.toAlarm(snapshot.timestamp) })
                    // Every ~1000 steps delete history older than 30 simulated days
                    if (++ticks % 1000 == 0L) {
                        readingRepository.deleteOlderThan(snapshot.timestamp - RETENTION_MILLIS)
                    }
                }
            }
            delay(tickMillis)
        }
    }

    /** A database write error must not stop monitoring — expose it to the UI instead */
    private suspend fun <T> safely(block: suspend () -> T): T? = try {
        block().also { _lastError.value = null }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        _lastError.value = "Помилка збереження даних: ${e.message ?: e::class.simpleName}"
        null
    }

    companion object {
        const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}