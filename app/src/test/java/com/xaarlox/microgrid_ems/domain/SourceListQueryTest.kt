package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.SourceListQuery
import com.xaarlox.microgrid_ems.domain.logic.SourceSort
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceListQueryTest {

    private val sources = listOf(
        EnergySource(1, "СЕС дах", SourceType.SOLAR, 50.0, createdAt = 1),
        EnergySource(2, "ВЕУ-1", SourceType.WIND, 25.0, createdAt = 2),
        EnergySource(3, "BESS", SourceType.BATTERY, 40.0, 120.0, createdAt = 3),
        EnergySource(4, "СЕС паркінг", SourceType.SOLAR, 30.0, isActive = false, createdAt = 4)
    )

    @Test
    fun `search is case insensitive and matches type`() {
        assertEquals(listOf(1L, 4L), SourceListQuery(search = "сес").apply(sources).map { it.id })
        assertEquals(listOf(2L), SourceListQuery(search = "веу").apply(sources).map { it.id })
    }

    @Test
    fun `filters by type and activity`() {
        assertEquals(
            listOf(1L),
            SourceListQuery(type = SourceType.SOLAR, onlyActive = true).apply(sources)
                .map { it.id })
    }

    @Test
    fun `sorts by power and by newest`() {
        assertEquals(
            listOf(1L, 3L, 4L, 2L),
            SourceListQuery(sort = SourceSort.POWER_DESC).apply(sources).map { it.id })
        assertEquals(
            listOf(4L, 3L, 2L, 1L),
            SourceListQuery(sort = SourceSort.NEWEST).apply(sources).map { it.id })
        assertEquals(
            listOf(1L, 4L, 2L, 3L),
            SourceListQuery(sort = SourceSort.TYPE).apply(sources).map { it.id })
    }

    @Test
    fun `installed capacity counts only active sources`() {
        val c = InstalledCapacity.from(sources)
        assertEquals(50.0, c.solarKw, 0.0)
        assertEquals(25.0, c.windKw, 0.0)
        assertEquals(120.0, c.batteryCapacityKwh, 0.0)
    }
}