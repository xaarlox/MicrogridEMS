package com.xaarlox.microgrid_ems.domain.logic

import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.SourceType

enum class SourceSort(val title: String) {
    NAME("За назвою"),
    POWER_DESC("За потужністю"),
    TYPE("За типом"),
    NEWEST("Спочатку нові")
}

/** Search, filter and sort criteria for the energy asset registry */
data class SourceListQuery(
    val search: String = "",
    val type: SourceType? = null,
    val onlyActive: Boolean = false,
    val sort: SourceSort = SourceSort.NAME
) {
    fun apply(sources: List<EnergySource>): List<EnergySource> {
        val needle = search.trim().lowercase()
        val filtered = sources.filter { source ->
            (type == null || source.type == type) &&
                    (!onlyActive || source.isActive) &&
                    (needle.isEmpty() || source.name.lowercase().contains(needle) ||
                            source.type.shortTitle.lowercase().contains(needle))
        }
        return when (sort) {
            SourceSort.NAME -> filtered.sortedBy { it.name.lowercase() }
            SourceSort.POWER_DESC -> filtered.sortedByDescending { it.ratedPowerKw }
            SourceSort.TYPE -> filtered.sortedWith(compareBy<EnergySource> { it.type.ordinal }.thenBy { it.name.lowercase() })
            SourceSort.NEWEST -> filtered.sortedByDescending { it.createdAt }
        }
    }
}