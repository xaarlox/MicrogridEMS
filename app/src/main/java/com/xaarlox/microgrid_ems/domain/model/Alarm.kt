package com.xaarlox.microgrid_ems.domain.model

enum class AlarmSeverity(val title: String) {
    INFO("Інформація"),
    WARNING("Попередження"),
    CRITICAL("Аварія")
}

enum class AlarmType(val title: String) {
    LOW_SOC("Низький заряд BESS"),
    CRITICAL_SOC("BESS розряджено до мінімуму"),
    LOAD_SHEDDING("Відключення навантаження"),
    GRID_LOSS("Втрата зовнішньої мережі"),
    GRID_LIMIT("Досягнуто ліміту обміну з мережею"),
    VOLTAGE_DEVIATION("Відхилення напруги"),
    FREQUENCY_DEVIATION("Відхилення частоти"),
    CURTAILMENT("Обмеження генерації ВДЕ")
}

/** Alarm log event */
data class Alarm(
    val id: Long = 0,
    val timestamp: Long,
    val type: AlarmType,
    val severity: AlarmSeverity,
    val message: String,
    val value: Double,
    val acknowledged: Boolean = false
)