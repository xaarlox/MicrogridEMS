package com.xaarlox.microgrid_ems

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.ui.alarms.AlarmsContent
import com.xaarlox.microgrid_ems.ui.alarms.AlarmsUiState
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardContent
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardUiState
import com.xaarlox.microgrid_ems.ui.sources.SourceForm
import com.xaarlox.microgrid_ems.ui.sources.SourceFormState
import com.xaarlox.microgrid_ems.ui.theme.MicrogridTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests of stateless composables (no ViewModel or database involved)
 */
@RunWith(AndroidJUnit4::class)
class ScreensUiTest {

    @get:Rule
    val compose = createComposeRule()

    private fun snapshot(gridAvailable: Boolean = true) = MicrogridSnapshot(
        timestamp = 1_764_662_400_000L,
        intervalMinutes = 5,
        pvKw = 32.5,
        windKw = 8.0,
        loadKw = 45.0,
        batteryKw = -4.5,
        gridKw = 0.0,
        curtailedKw = 0.0,
        unservedKw = 0.0,
        socPercent = 64.0,
        voltageV = 229.4,
        frequencyHz = 50.01,
        gridAvailable = gridAvailable,
        irradianceWm2 = 410.0,
        windSpeedMs = 7.2,
        ambientTempC = 3.0
    )

    @Test
    fun dashboard_showsLoadingBeforeFirstSnapshot() {
        compose.setContent { MicrogridTheme { DashboardContent(DashboardUiState()) } }
        compose.onNodeWithText("Запуск моніторингу…").assertIsDisplayed()
    }

    @Test
    fun dashboard_showsIslandModeAndMetrics() {
        compose.setContent {
            MicrogridTheme {
                DashboardContent(
                    DashboardUiState(
                        snapshot = snapshot(gridAvailable = false),
                        history = listOf(snapshot(false), snapshot(false)),
                        capacity = InstalledCapacity(
                            solarKw = 80.0,
                            batteryPowerKw = 40.0,
                            batteryCapacityKwh = 120.0
                        )
                    )
                )
            }
        }
        compose.onNodeWithTag("mode_badge").assertIsDisplayed()
        compose.onAllNodesWithText("Острівний режим").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Сонячна генерація").assertIsDisplayed()
    }

    @Test
    fun dashboard_faultChipInvokesCallback() {
        var gridOutage: Boolean? = null
        compose.setContent {
            MicrogridTheme {
                DashboardContent(
                    DashboardUiState(snapshot = snapshot()),
                    onGridOutage = { gridOutage = it }
                )
            }
        }
        compose.onNodeWithText("Аварія мережі").performScrollTo().performClick()
        assertEquals(true, gridOutage)
    }

    @Test
    fun sourceForm_capacityFieldOnlyForBattery() {
        compose.setContent { MicrogridTheme { SourceForm(SourceFormState(type = SourceType.SOLAR)) } }
        compose.onNodeWithTag("field_capacity").assertDoesNotExist()
    }

    @Test
    fun sourceForm_batteryShowsCapacityAndErrors() {
        var typed = ""
        compose.setContent {
            MicrogridTheme {
                SourceForm(
                    SourceFormState(
                        type = SourceType.BATTERY,
                        errors = mapOf(SourceField.CAPACITY to "Вкажіть ємність накопичувача")
                    ),
                    onNameChange = { typed = it }
                )
            }
        }
        compose.onNodeWithTag("field_capacity").assertExists()
        compose.onNodeWithText("Вкажіть ємність накопичувача").assertIsDisplayed()
        compose.onNodeWithTag("field_name").performTextInput("BESS-2")
        assertEquals("BESS-2", typed)
    }

    @Test
    fun alarms_showsEmptyState() {
        compose.setContent { MicrogridTheme { AlarmsContent(AlarmsUiState(isLoading = false)) } }
        compose.onNodeWithText("Тривог немає").assertIsDisplayed()
    }
}