package com.xaarlox.microgrid_ems.data

import com.xaarlox.microgrid_ems.data.repository.SourceRepositoryImpl
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.testutil.FakeSourceDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceRepositoryImplTest {

    private val dao = FakeSourceDao()
    private var now = 1_000L
    private val repository = SourceRepositoryImpl(dao) { now }

    @Test
    fun `seeds default sources only when registry is empty`() = runTest {
        repository.seedDefaultsIfEmpty()
        val seeded = repository.observeSources().first()
        assertEquals(SourceRepositoryImpl.DEFAULT_SOURCES.size, seeded.size)
        assertTrue(seeded.any { it.type == SourceType.BATTERY && it.capacityKwh > 0 })

        repository.seedDefaultsIfEmpty()
        assertEquals(seeded.size, repository.observeSources().first().size)
    }

    @Test
    fun `new source gets id and creation time`() = runTest {
        now = 5_000L
        val id = repository.save(
            EnergySource(
                name = "ВЕУ-2",
                type = SourceType.WIND,
                ratedPowerKw = 10.0
            )
        )
        val stored = repository.getSource(id)!!
        assertEquals("ВЕУ-2", stored.name)
        assertEquals(SourceType.WIND, stored.type)
        assertEquals(5_000L, stored.createdAt)
    }

    @Test
    fun `existing source is updated in place`() = runTest {
        val id = repository.save(
            EnergySource(
                name = "СЕС",
                type = SourceType.SOLAR,
                ratedPowerKw = 10.0
            )
        )
        val original = repository.getSource(id)!!
        repository.save(original.copy(name = "СЕС-оновлена", ratedPowerKw = 15.0))

        val all = repository.observeSources().first()
        assertEquals(1, all.size)
        assertEquals("СЕС-оновлена", all.single().name)
        assertEquals(15.0, all.single().ratedPowerKw, 0.0)
        assertEquals(original.createdAt, all.single().createdAt)
    }

    @Test(expected = IllegalStateException::class)
    fun `updating missing source fails`() = runTest {
        repository.save(
            EnergySource(
                id = 99,
                name = "X",
                type = SourceType.SOLAR,
                ratedPowerKw = 1.0
            )
        )
    }

    @Test
    fun `set active and delete`() = runTest {
        val id = repository.save(
            EnergySource(
                name = "BESS",
                type = SourceType.BATTERY,
                ratedPowerKw = 20.0,
                capacityKwh = 50.0
            )
        )
        repository.setActive(id, false)
        assertFalse(repository.getSource(id)!!.isActive)

        repository.delete(id)
        assertNull(repository.getSource(id))
        assertTrue(repository.observeSources().first().isEmpty())
    }
}