package com.xaarlox.microgrid_ems.domain.logic

import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.SourceType

/** Parses a decimal number, accepting a comma as the decimal separator */
fun parseDecimal(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** Form validation result: either per-field errors or a valid value */
sealed interface ValidationResult<out F, out T> {
    data class Valid<T>(val value: T) : ValidationResult<Nothing, T>
    data class Invalid<F>(val errors: Map<F, String>) : ValidationResult<F, Nothing>
}

enum class SourceField { NAME, RATED_POWER, CAPACITY }

/** Business rules for registering an energy asset */
object SourceValidator {
    const val NAME_MAX_LENGTH = 40
    const val MAX_POWER_KW = 10_000.0
    const val MAX_CAPACITY_KWH = 50_000.0

    fun validate(
        id: Long,
        name: String,
        type: SourceType,
        ratedPowerText: String,
        capacityText: String,
        isActive: Boolean,
        createdAt: Long
    ): ValidationResult<SourceField, EnergySource> {
        val errors = mutableMapOf<SourceField, String>()
        val trimmedName = name.trim()

        when {
            trimmedName.isEmpty() -> errors[SourceField.NAME] = "Вкажіть назву об'єкта"
            trimmedName.length > NAME_MAX_LENGTH -> errors[SourceField.NAME] =
                "Не більше $NAME_MAX_LENGTH символів"
        }

        val power = parseDecimal(ratedPowerText)
        when {
            ratedPowerText.isBlank() -> errors[SourceField.RATED_POWER] = "Вкажіть потужність"
            power == null -> errors[SourceField.RATED_POWER] = "Некоректне число"
            power <= 0.0 -> errors[SourceField.RATED_POWER] = "Потужність має бути більшою за 0"
            power > MAX_POWER_KW -> errors[SourceField.RATED_POWER] =
                "Не більше ${MAX_POWER_KW.toInt()} кВт"
        }

        var capacity = 0.0
        if (type == SourceType.BATTERY) {
            val parsed = parseDecimal(capacityText)
            when {
                capacityText.isBlank() -> errors[SourceField.CAPACITY] =
                    "Вкажіть ємність накопичувача"

                parsed == null -> errors[SourceField.CAPACITY] = "Некоректне число"
                parsed <= 0.0 -> errors[SourceField.CAPACITY] = "Ємність має бути більшою за 0"
                parsed > MAX_CAPACITY_KWH -> errors[SourceField.CAPACITY] =
                    "Не більше ${MAX_CAPACITY_KWH.toInt()} кВт·год"

                else -> capacity = parsed
            }
            // A C-rate above 4 is atypical for stationary Li-ion systems
            if (power != null && parsed != null && parsed > 0 && power / parsed > 4.0 && errors.isEmpty()) {
                errors[SourceField.RATED_POWER] =
                    "Потужність перевищує 4C для ємності ${parsed} кВт·год"
            }
        }

        return if (errors.isEmpty()) {
            ValidationResult.Valid(
                EnergySource(
                    id = id,
                    name = trimmedName,
                    type = type,
                    ratedPowerKw = power!!,
                    capacityKwh = capacity,
                    isActive = isActive,
                    createdAt = createdAt
                )
            )
        } else {
            ValidationResult.Invalid(errors)
        }
    }
}

enum class SettingsField {
    LOCATION_NAME, LATITUDE, LONGITUDE, BASE_LOAD, GRID_LIMIT, SOC_MIN, SOC_MAX, LOW_SOC_ALARM, MINUTES_PER_TICK
}

/** Raw text values of the settings form fields */
data class SettingsInput(
    val locationName: String,
    val latitude: String,
    val longitude: String,
    val baseLoadKw: String,
    val gridLimitKw: String,
    val socMinPercent: String,
    val socMaxPercent: String,
    val lowSocAlarmPercent: String,
    val minutesPerTick: String,
    val simulationEnabled: Boolean
) {
    companion object {
        fun from(s: MicrogridSettings) = SettingsInput(
            locationName = s.locationName,
            latitude = s.latitude.toString(),
            longitude = s.longitude.toString(),
            baseLoadKw = s.baseLoadKw.toString(),
            gridLimitKw = s.gridLimitKw.toString(),
            socMinPercent = s.socMinPercent.toString(),
            socMaxPercent = s.socMaxPercent.toString(),
            lowSocAlarmPercent = s.lowSocAlarmPercent.toString(),
            minutesPerTick = s.minutesPerTick.toString(),
            simulationEnabled = s.simulationEnabled
        )
    }
}

object SettingsValidator {

    fun validate(input: SettingsInput): ValidationResult<SettingsField, MicrogridSettings> {
        val errors = mutableMapOf<SettingsField, String>()

        fun number(field: SettingsField, text: String, min: Double, max: Double): Double? {
            val value = parseDecimal(text)
            when {
                value == null -> errors[field] = "Некоректне число"
                value < min || value > max -> errors[field] =
                    "Допустимо від ${fmt(min)} до ${fmt(max)}"

                else -> return value
            }
            return null
        }

        if (input.locationName.isBlank()) errors[SettingsField.LOCATION_NAME] =
            "Вкажіть назву локації"
        val lat = number(SettingsField.LATITUDE, input.latitude, -90.0, 90.0)
        val lon = number(SettingsField.LONGITUDE, input.longitude, -180.0, 180.0)
        val baseLoad = number(SettingsField.BASE_LOAD, input.baseLoadKw, 1.0, 10_000.0)
        val gridLimit = number(SettingsField.GRID_LIMIT, input.gridLimitKw, 0.0, 10_000.0)
        val socMin = number(SettingsField.SOC_MIN, input.socMinPercent, 0.0, 50.0)
        val socMax = number(SettingsField.SOC_MAX, input.socMaxPercent, 50.0, 100.0)
        val lowSoc = number(SettingsField.LOW_SOC_ALARM, input.lowSocAlarmPercent, 0.0, 100.0)
        val minutes = input.minutesPerTick.trim().toIntOrNull()
        if (minutes == null || minutes !in 1..60) {
            errors[SettingsField.MINUTES_PER_TICK] = "Ціле число від 1 до 60"
        }

        if (socMin != null && socMax != null && socMax - socMin < 20.0) {
            errors[SettingsField.SOC_MAX] = "Робочий діапазон SoC має бути не менше 20 %"
        }
        if (lowSoc != null && socMin != null && socMax != null && (lowSoc <= socMin || lowSoc >= socMax)) {
            errors[SettingsField.LOW_SOC_ALARM] = "Поріг має бути між SoC min і SoC max"
        }

        if (errors.isNotEmpty()) return ValidationResult.Invalid(errors)
        return ValidationResult.Valid(
            MicrogridSettings(
                locationName = input.locationName.trim(),
                latitude = lat!!,
                longitude = lon!!,
                baseLoadKw = baseLoad!!,
                gridLimitKw = gridLimit!!,
                socMinPercent = socMin!!,
                socMaxPercent = socMax!!,
                lowSocAlarmPercent = lowSoc!!,
                minutesPerTick = minutes!!,
                simulationEnabled = input.simulationEnabled
            )
        )
    }

    private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
}