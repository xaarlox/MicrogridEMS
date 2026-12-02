package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.SettingsField
import com.xaarlox.microgrid_ems.domain.logic.SettingsInput
import com.xaarlox.microgrid_ems.domain.logic.SettingsValidator
import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.logic.SourceValidator
import com.xaarlox.microgrid_ems.domain.logic.ValidationResult
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidatorsTest {

    private fun validateSource(
        name: String = "СЕС-1",
        type: SourceType = SourceType.SOLAR,
        power: String = "50",
        capacity: String = ""
    ) = SourceValidator.validate(0, name, type, power, capacity, isActive = true, createdAt = 0)

    private fun errorsOf(result: ValidationResult<SourceField, *>): Map<SourceField, String> =
        (result as ValidationResult.Invalid).errors

    @Test
    fun `valid solar source is accepted and name trimmed`() {
        val result = validateSource(name = "  СЕС дах  ", power = "12,5")
        assertTrue(result is ValidationResult.Valid)
        val source = (result as ValidationResult.Valid).value
        assertEquals("СЕС дах", source.name)
        assertEquals(12.5, source.ratedPowerKw, 0.0)
        assertEquals(0.0, source.capacityKwh, 0.0)
    }

    @Test
    fun `blank name and invalid power are rejected`() {
        val errors = errorsOf(validateSource(name = " ", power = "abc"))
        assertEquals(setOf(SourceField.NAME, SourceField.RATED_POWER), errors.keys)
    }

    @Test
    fun `non positive and too large power rejected`() {
        assertTrue(SourceField.RATED_POWER in errorsOf(validateSource(power = "0")))
        assertTrue(SourceField.RATED_POWER in errorsOf(validateSource(power = "-5")))
        assertTrue(SourceField.RATED_POWER in errorsOf(validateSource(power = "20000")))
    }

    @Test
    fun `battery requires capacity`() {
        val errors =
            errorsOf(validateSource(type = SourceType.BATTERY, power = "40", capacity = ""))
        assertEquals(setOf(SourceField.CAPACITY), errors.keys)
    }

    @Test
    fun `battery with excessive c-rate rejected`() {
        val errors =
            errorsOf(validateSource(type = SourceType.BATTERY, power = "500", capacity = "100"))
        assertTrue(SourceField.RATED_POWER in errors)
    }

    @Test
    fun `valid battery keeps capacity`() {
        val result = validateSource(type = SourceType.BATTERY, power = "40", capacity = "120")
        assertEquals(120.0, (result as ValidationResult.Valid).value.capacityKwh, 0.0)
    }

    @Test
    fun `default settings are valid`() {
        val result = SettingsValidator.validate(SettingsInput.from(MicrogridSettings()))
        assertEquals(MicrogridSettings(), (result as ValidationResult.Valid).value)
    }

    @Test
    fun `settings validation reports field errors`() {
        val input = SettingsInput.from(MicrogridSettings()).copy(
            latitude = "95",
            socMinPercent = "40",
            socMaxPercent = "55",
            lowSocAlarmPercent = "45",
            minutesPerTick = "2.5"
        )
        val errors = (SettingsValidator.validate(input) as ValidationResult.Invalid).errors
        assertTrue(SettingsField.LATITUDE in errors)
        assertTrue(SettingsField.SOC_MAX in errors)
        assertTrue(SettingsField.MINUTES_PER_TICK in errors)
    }

    @Test
    fun `low soc alarm must be inside soc range`() {
        val input = SettingsInput.from(MicrogridSettings()).copy(lowSocAlarmPercent = "5")
        val errors = (SettingsValidator.validate(input) as ValidationResult.Invalid).errors
        assertEquals(setOf(SettingsField.LOW_SOC_ALARM), errors.keys)
    }
}