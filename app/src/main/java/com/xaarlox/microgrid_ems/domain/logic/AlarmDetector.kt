package com.xaarlox.microgrid_ems.domain.logic

import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import java.util.Locale
import kotlin.math.abs

/**
 * Thresholds for power quality and microgrid state monitoring.
 * Voltage and frequency limits follow DSTU EN 50160:
 * voltage — ±10 % of Unom; frequency — ±1 % (50 ± 0.5 Hz) under normal operation.
 */
data class AlarmThresholds(
    val lowSocPercent: Double = 20.0,
    val socMinPercent: Double = 10.0,
    val nominalVoltage: Double = 230.0,
    val voltageWarningRatio: Double = 0.05,
    val voltageCriticalRatio: Double = 0.10,
    val nominalFrequency: Double = 50.0,
    val frequencyWarningHz: Double = 0.5,
    val frequencyCriticalHz: Double = 2.0,
    val gridLimitKw: Double = 60.0
)

/** Alarm condition detected in the current state (not yet written to the log) */
data class DetectedAlarm(
    val type: AlarmType,
    val severity: AlarmSeverity,
    val message: String,
    val value: Double
) {
    val key: Pair<AlarmType, AlarmSeverity> get() = type to severity

    fun toAlarm(timestamp: Long) = Alarm(
        timestamp = timestamp,
        type = type,
        severity = severity,
        message = message,
        value = value
    )
}

/** Detector of faults and abnormal conditions */
class AlarmDetector(private val thresholds: AlarmThresholds) {

    /** All alarm conditions that hold for [snapshot] */
    fun evaluate(snapshot: MicrogridSnapshot, hasBattery: Boolean): List<DetectedAlarm> {
        val result = mutableListOf<DetectedAlarm>()

        if (hasBattery) {
            val soc = snapshot.socPercent
            if (soc <= thresholds.socMinPercent + 0.5) {
                result += DetectedAlarm(
                    AlarmType.CRITICAL_SOC, AlarmSeverity.CRITICAL,
                    "Заряд BESS ${fmt(soc)} % — досягнуто нижньої межі ${fmt(thresholds.socMinPercent)} %",
                    soc
                )
            } else if (soc < thresholds.lowSocPercent) {
                result += DetectedAlarm(
                    AlarmType.LOW_SOC, AlarmSeverity.WARNING,
                    "Заряд BESS ${fmt(soc)} % нижче порогу ${fmt(thresholds.lowSocPercent)} %",
                    soc
                )
            }
        }

        if (snapshot.unservedKw > 0.01) {
            result += DetectedAlarm(
                AlarmType.LOAD_SHEDDING, AlarmSeverity.CRITICAL,
                "Не забезпечено ${fmt(snapshot.unservedKw)} кВт навантаження",
                snapshot.unservedKw
            )
        }

        if (!snapshot.gridAvailable) {
            result += DetectedAlarm(
                AlarmType.GRID_LOSS, AlarmSeverity.WARNING,
                "Мікрогрід перейшов в острівний режим",
                0.0
            )
        } else if (abs(snapshot.gridKw) >= thresholds.gridLimitKw - 0.01 && thresholds.gridLimitKw > 0) {
            result += DetectedAlarm(
                AlarmType.GRID_LIMIT, AlarmSeverity.WARNING,
                "Обмін з мережею ${fmt(abs(snapshot.gridKw))} кВт досяг ліміту ${fmt(thresholds.gridLimitKw)} кВт",
                snapshot.gridKw
            )
        }

        val voltageDeviation =
            abs(snapshot.voltageV - thresholds.nominalVoltage) / thresholds.nominalVoltage
        when {
            voltageDeviation > thresholds.voltageCriticalRatio -> result += DetectedAlarm(
                AlarmType.VOLTAGE_DEVIATION, AlarmSeverity.CRITICAL,
                "Напруга ${fmt(snapshot.voltageV)} В — відхилення ${fmt(voltageDeviation * 100)} % (> 10 %)",
                snapshot.voltageV
            )

            voltageDeviation > thresholds.voltageWarningRatio -> result += DetectedAlarm(
                AlarmType.VOLTAGE_DEVIATION, AlarmSeverity.WARNING,
                "Напруга ${fmt(snapshot.voltageV)} В — відхилення ${fmt(voltageDeviation * 100)} %",
                snapshot.voltageV
            )
        }

        val frequencyDeviation = abs(snapshot.frequencyHz - thresholds.nominalFrequency)
        when {
            frequencyDeviation > thresholds.frequencyCriticalHz -> result += DetectedAlarm(
                AlarmType.FREQUENCY_DEVIATION, AlarmSeverity.CRITICAL,
                "Частота ${fmt2(snapshot.frequencyHz)} Гц поза межами ±${fmt(thresholds.frequencyCriticalHz)} Гц",
                snapshot.frequencyHz
            )

            frequencyDeviation > thresholds.frequencyWarningHz -> result += DetectedAlarm(
                AlarmType.FREQUENCY_DEVIATION, AlarmSeverity.WARNING,
                "Частота ${fmt2(snapshot.frequencyHz)} Гц поза межами ±${fmt(thresholds.frequencyWarningHz)} Гц",
                snapshot.frequencyHz
            )
        }

        if (snapshot.curtailedKw > 0.5) {
            result += DetectedAlarm(
                AlarmType.CURTAILMENT, AlarmSeverity.INFO,
                "Обмежено ${fmt(snapshot.curtailedKw)} кВт генерації ВДЕ",
                snapshot.curtailedKw
            )
        }
        return result
    }

    companion object {
        /**
         * Keeps only alarms that appeared on this step (rising edge),
         * so a long-lasting event is not duplicated in the log on every step
         */
        fun newAlarms(
            current: List<DetectedAlarm>,
            previouslyActive: Set<Pair<AlarmType, AlarmSeverity>>
        ): List<DetectedAlarm> = current.filter { it.key !in previouslyActive }

        private fun fmt(value: Double) = String.format(Locale.US, "%.1f", value)
        private fun fmt2(value: Double) = String.format(Locale.US, "%.2f", value)
    }
}