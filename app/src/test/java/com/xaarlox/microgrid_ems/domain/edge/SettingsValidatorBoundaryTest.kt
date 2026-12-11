package com.xaarlox.microgrid_ems.domain.edge

import com.xaarlox.microgrid_ems.domain.logic.SettingsField
import com.xaarlox.microgrid_ems.domain.logic.SettingsInput
import com.xaarlox.microgrid_ems.domain.logic.SettingsValidator
import com.xaarlox.microgrid_ems.domain.logic.ValidationResult
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Boundaries of every settings field plus the cross-field rules (SoC window, alarm threshold) */
@RunWith(Parameterized::class)
class SettingsValidatorBoundaryTest(
    private val case: String,
    private val change: (SettingsInput) -> SettingsInput,
    private val expected: Set<SettingsField>
) {
    companion object {
        private fun c(
            case: String,
            expected: Set<SettingsField>,
            change: (SettingsInput) -> SettingsInput
        ) =
            arrayOf(case, change, expected)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            c("defaults", emptySet()) { it },
            c("latitude -90", emptySet()) { it.copy(latitude = "-90") },
            c("latitude 90.0001", setOf(SettingsField.LATITUDE)) { it.copy(latitude = "90.0001") },
            c("longitude 180", emptySet()) { it.copy(longitude = "180") },
            c("longitude -180.5", setOf(SettingsField.LONGITUDE)) { it.copy(longitude = "-180.5") },
            c("base load 1 kW", emptySet()) { it.copy(baseLoadKw = "1") },
            c("base load 0.99 kW", setOf(SettingsField.BASE_LOAD)) { it.copy(baseLoadKw = "0,99") },
            c("grid limit 0 (island only)", emptySet()) { it.copy(gridLimitKw = "0") },
            c(
                "grid limit negative",
                setOf(SettingsField.GRID_LIMIT)
            ) { it.copy(gridLimitKw = "-1") },
            c("tick 1 min", emptySet()) { it.copy(minutesPerTick = "1") },
            c("tick 60 min", emptySet()) { it.copy(minutesPerTick = "60") },
            c(
                "tick 0 min",
                setOf(SettingsField.MINUTES_PER_TICK)
            ) { it.copy(minutesPerTick = "0") },
            c(
                "tick 61 min",
                setOf(SettingsField.MINUTES_PER_TICK)
            ) { it.copy(minutesPerTick = "61") },
            c(
                "tick fractional",
                setOf(SettingsField.MINUTES_PER_TICK)
            ) { it.copy(minutesPerTick = "2.5") },
            c("SoC window exactly 20 %", emptySet()) {
                it.copy(
                    socMinPercent = "30",
                    socMaxPercent = "50",
                    lowSocAlarmPercent = "40"
                )
            },
            c("SoC window 19.9 %", setOf(SettingsField.SOC_MAX)) {
                it.copy(
                    socMinPercent = "30.1",
                    socMaxPercent = "50",
                    lowSocAlarmPercent = "40"
                )
            },
            c("alarm equal to SoC min", setOf(SettingsField.LOW_SOC_ALARM)) {
                it.copy(
                    lowSocAlarmPercent = "10"
                )
            },
            c("alarm equal to SoC max", setOf(SettingsField.LOW_SOC_ALARM)) {
                it.copy(
                    lowSocAlarmPercent = "95"
                )
            },
            c("blank location", setOf(SettingsField.LOCATION_NAME)) { it.copy(locationName = " ") },
            c(
                "garbage everywhere", setOf(
                    SettingsField.LATITUDE,
                    SettingsField.LONGITUDE,
                    SettingsField.BASE_LOAD,
                    SettingsField.GRID_LIMIT,
                    SettingsField.SOC_MIN,
                    SettingsField.SOC_MAX,
                    SettingsField.LOW_SOC_ALARM,
                    SettingsField.MINUTES_PER_TICK
                )
            ) {
                it.copy(
                    latitude = "x",
                    longitude = "y",
                    baseLoadKw = "z",
                    gridLimitKw = "",
                    socMinPercent = "-",
                    socMaxPercent = "?",
                    lowSocAlarmPercent = "a",
                    minutesPerTick = "b"
                )
            }
        )
    }

    @Test
    fun validate() {
        val input = change(SettingsInput.from(MicrogridSettings()))
        val errors = when (val r = SettingsValidator.validate(input)) {
            is ValidationResult.Valid -> emptySet()
            is ValidationResult.Invalid -> r.errors.keys
        }
        assertEquals(case, expected, errors)
    }
}