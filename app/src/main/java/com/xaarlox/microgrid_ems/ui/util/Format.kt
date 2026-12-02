package com.xaarlox.microgrid_ems.ui.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/*
 * Value formatting for display in the UI (Ukrainian locale)
 */

private val UA: Locale = Locale.forLanguageTag("uk-UA")

fun formatKw(value: Double): String = String.format(UA, "%.1f кВт", value)

fun formatKwh(value: Double): String =
    if (abs(value) >= 1000) String.format(UA, "%.2f МВт·год", value / 1000)
    else String.format(UA, "%.1f кВт·год", value)

fun formatPercent(value: Double): String = String.format(UA, "%.0f %%", value)

fun formatNumber(value: Double, decimals: Int = 1): String =
    String.format(UA, "%.${decimals}f", value)

fun formatKg(value: Double): String =
    if (value >= 1000) String.format(UA, "%.2f т", value / 1000) else String.format(
        UA,
        "%.0f кг",
        value
    )

fun formatDateTime(timestamp: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", UA).format(Date(timestamp))

fun formatTime(timestamp: Long): String = SimpleDateFormat("HH:mm", UA).format(Date(timestamp))

fun formatDayTime(timestamp: Long): String =
    SimpleDateFormat("EE, dd.MM HH:mm", UA).format(Date(timestamp))

/** "2026-12-02" -> "ср, 02.12" (Wed, 02.12) */
fun formatIsoDate(isoDate: String): String = try {
    val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(isoDate)
    if (parsed != null) SimpleDateFormat("EE, dd.MM", UA).format(parsed) else isoDate
} catch (e: Exception) {
    isoDate
}