package com.xaarlox.microgrid_ems.ui

import com.xaarlox.microgrid_ems.domain.logic.SettingsField
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.testutil.FakeAlarmRepository
import com.xaarlox.microgrid_ems.testutil.FakeMonitor
import com.xaarlox.microgrid_ems.testutil.FakeReadingRepository
import com.xaarlox.microgrid_ems.testutil.FakeSettingsRepository
import com.xaarlox.microgrid_ems.testutil.MainDispatcherRule
import com.xaarlox.microgrid_ems.testutil.snapshot
import com.xaarlox.microgrid_ems.ui.alarms.AlarmsViewModel
import com.xaarlox.microgrid_ems.ui.analytics.AnalyticsPeriod
import com.xaarlox.microgrid_ems.ui.analytics.AnalyticsViewModel
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardViewModel
import com.xaarlox.microgrid_ems.ui.settings.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DashboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val monitor = FakeMonitor()
    private val alarms = FakeAlarmRepository(
        listOf(Alarm(1, 0, AlarmType.GRID_LOSS, AlarmSeverity.WARNING, "test", 0.0))
    )
    private val viewModel by lazy { DashboardViewModel(monitor, alarms) }

    @Test
    fun `is loading until first snapshot arrives`() {
        assertTrue(viewModel.uiState.value.isLoading)
        monitor.latest.value = snapshot(pvKw = 12.0, loadKw = 10.0)
        monitor.capacity.value = InstalledCapacity(solarKw = 50.0)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(12.0, state.snapshot!!.pvKw, 0.0)
        assertEquals(50.0, state.capacity.solarKw, 0.0)
        assertEquals(1, state.unacknowledgedAlarms)
    }

    @Test
    fun `fault toggles are forwarded to monitor`() {
        viewModel.setGridOutage(true)
        viewModel.setPeakLoad(true)
        assertTrue(viewModel.uiState.value.faults.gridOutage)
        assertTrue(viewModel.uiState.value.faults.peakLoad)

        viewModel.resetFaults()
        assertFalse(viewModel.uiState.value.faults.anyActive)
    }

    @Test
    fun `engine error is exposed`() {
        monitor.lastError.value = "Помилка збереження даних"
        assertEquals("Помилка збереження даних", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isLoading)
    }
}

class AnalyticsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val hour = 3_600_000L
    private val readings = FakeReadingRepository(
        (0 until 48).map { i ->
            snapshot(
                timestamp = i * hour,
                intervalMinutes = 60,
                pvKw = 10.0,
                loadKw = 20.0,
                gridKw = 10.0
            )
        }
    )
    private val viewModel by lazy { AnalyticsViewModel(readings, mainDispatcherRule.dispatcher) }

    @Test
    fun `day period summarizes last 24 hours`() {
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(AnalyticsPeriod.DAY, state.period)
        assertEquals(24, state.summary.readingsCount)
        assertEquals(240.0, state.summary.pvKwh, 1e-9)
        assertEquals(50.0, state.summary.selfSufficiencyPercent, 1e-9)
        assertEquals(24, state.buckets.size)
    }

    @Test
    fun `changing period re-queries window`() {
        viewModel.selectPeriod(AnalyticsPeriod.HOURS_6)
        assertEquals(6, viewModel.uiState.value.summary.readingsCount)
        viewModel.selectPeriod(AnalyticsPeriod.WEEK)
        assertEquals(48, viewModel.uiState.value.summary.readingsCount)
    }

    @Test
    fun `clearing history leads to empty state`() {
        viewModel.clearHistory()
        assertTrue(viewModel.uiState.value.isEmpty)
        assertEquals("Історію вимірювань очищено", viewModel.message.value)
    }
}

class AlarmsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeAlarmRepository(
        listOf(
            Alarm(1, 100, AlarmType.LOW_SOC, AlarmSeverity.WARNING, "SoC 15 %", 15.0),
            Alarm(2, 200, AlarmType.LOAD_SHEDDING, AlarmSeverity.CRITICAL, "5 кВт", 5.0),
            Alarm(
                3,
                300,
                AlarmType.CURTAILMENT,
                AlarmSeverity.INFO,
                "2 кВт",
                2.0,
                acknowledged = true
            )
        )
    )
    private val viewModel by lazy { AlarmsViewModel(repository) }

    @Test
    fun `alarms are sorted newest first with counters`() {
        val state = viewModel.uiState.value
        assertEquals(listOf(3L, 2L, 1L), state.alarms.map { it.id })
        assertEquals(2, state.unacknowledgedCount)
        assertEquals(1, state.countBySeverity[AlarmSeverity.CRITICAL])
    }

    @Test
    fun `filters by severity and acknowledgement`() {
        viewModel.onFilterChange(AlarmSeverity.CRITICAL)
        assertEquals(listOf(2L), viewModel.uiState.value.alarms.map { it.id })

        viewModel.onFilterChange(null)
        viewModel.onOnlyUnacknowledgedChange(true)
        assertEquals(listOf(2L, 1L), viewModel.uiState.value.alarms.map { it.id })
    }

    @Test
    fun `acknowledge single and all`() {
        viewModel.acknowledge(viewModel.uiState.value.alarms.first { it.id == 2L })
        assertEquals(1, viewModel.uiState.value.unacknowledgedCount)

        viewModel.acknowledgeAll()
        assertEquals(0, viewModel.uiState.value.unacknowledgedCount)
        assertEquals("Усі тривоги підтверджено", viewModel.message.value)
    }

    @Test
    fun `clear removes all alarms`() {
        viewModel.clear()
        assertTrue(viewModel.uiState.value.alarms.isEmpty())
    }
}

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSettingsRepository(MicrogridSettings(baseLoadKw = 30.0))
    private val viewModel by lazy { SettingsViewModel(repository) }

    @Test
    fun `loads current settings into form`() {
        assertEquals("30.0", viewModel.state.value.input!!.baseLoadKw)
    }

    @Test
    fun `invalid input is not saved`() {
        viewModel.onFieldChange(SettingsField.LATITUDE, "123")
        viewModel.save()

        assertTrue(SettingsField.LATITUDE in viewModel.state.value.errors)
        assertEquals(0, repository.updateCalls)

        viewModel.onFieldChange(SettingsField.LATITUDE, "49.8")
        assertFalse(SettingsField.LATITUDE in viewModel.state.value.errors)
    }

    @Test
    fun `valid input is saved`() {
        viewModel.onFieldChange(SettingsField.BASE_LOAD, "55,5")
        viewModel.onSimulationEnabledChange(false)
        viewModel.save()

        assertEquals(1, repository.updateCalls)
        assertEquals(55.5, repository.state.value.baseLoadKw, 0.0)
        assertFalse(repository.state.value.simulationEnabled)
        assertEquals("Налаштування збережено", viewModel.state.value.message)

        viewModel.consumeMessage()
        assertNull(viewModel.state.value.message)
    }

    @Test
    fun `reset restores defaults in form`() {
        viewModel.resetToDefaults()
        assertEquals(
            MicrogridSettings().baseLoadKw.toString(),
            viewModel.state.value.input!!.baseLoadKw
        )
    }
}