package com.xaarlox.microgrid_ems.ui

import com.xaarlox.microgrid_ems.domain.logic.SourceSort
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.testutil.FakeSourceRepository
import com.xaarlox.microgrid_ems.testutil.MainDispatcherRule
import com.xaarlox.microgrid_ems.ui.sources.SourcesViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SourcesViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSourceRepository(
        listOf(
            EnergySource(1, "СЕС дах", SourceType.SOLAR, 50.0, createdAt = 1),
            EnergySource(2, "ВЕУ-1", SourceType.WIND, 25.0, createdAt = 2),
            EnergySource(3, "BESS", SourceType.BATTERY, 40.0, 120.0, createdAt = 3)
        )
    )
    private val viewModel by lazy { SourcesViewModel(repository) }

    @Test
    fun `initial state contains all sources sorted by name`() {
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf("BESS", "ВЕУ-1", "СЕС дах"), state.items.map { it.name })
        assertEquals(3, state.totalCount)
        assertEquals(50.0, state.capacity.solarKw, 0.0)
    }

    @Test
    fun `search type filter and sort update the list`() {
        viewModel.onSearchChange("сес")
        assertEquals(listOf(1L), viewModel.uiState.value.items.map { it.id })

        viewModel.onSearchChange("")
        viewModel.onTypeFilterChange(SourceType.WIND)
        assertEquals(listOf(2L), viewModel.uiState.value.items.map { it.id })

        viewModel.onTypeFilterChange(null)
        viewModel.onSortChange(SourceSort.POWER_DESC)
        assertEquals(listOf(1L, 3L, 2L), viewModel.uiState.value.items.map { it.id })
    }

    @Test
    fun `repository changes are reflected reactively`() = runTest {
        repository.save(
            EnergySource(
                name = "СЕС нова",
                type = SourceType.SOLAR,
                ratedPowerKw = 10.0
            )
        )
        assertEquals(4, viewModel.uiState.value.totalCount)
        assertEquals(60.0, viewModel.uiState.value.capacity.solarKw, 0.0)
    }

    @Test
    fun `toggle active updates source and shows message`() {
        val source = viewModel.uiState.value.items.first { it.id == 2L }
        viewModel.toggleActive(source)

        assertFalse(repository.sources.value.first { it.id == 2L }.isActive)
        assertTrue(viewModel.message.value!!.contains("виведено"))
        assertEquals(0.0, viewModel.uiState.value.capacity.windKw, 0.0)

        viewModel.consumeMessage()
        assertNull(viewModel.message.value)
    }

    @Test
    fun `delete failure is reported to user`() {
        repository.failNextOperation = true
        viewModel.delete(viewModel.uiState.value.items.first())

        assertEquals(3, viewModel.uiState.value.totalCount)
        assertNotNull(viewModel.message.value)
        assertTrue(viewModel.message.value!!.startsWith("Не вдалося видалити"))
    }
}