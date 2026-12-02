package com.xaarlox.microgrid_ems.ui

import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.testutil.FakeSourceRepository
import com.xaarlox.microgrid_ems.testutil.MainDispatcherRule
import com.xaarlox.microgrid_ems.ui.sources.SourceEditViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SourceEditViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val existing =
        EnergySource(7, "BESS", SourceType.BATTERY, 40.0, 120.0, isActive = true, createdAt = 42)
    private val repository = FakeSourceRepository(listOf(existing))

    @Test
    fun `invalid new form shows errors and does not save`() {
        val vm = SourceEditViewModel(null, repository)
        vm.onRatedPowerChange("-1")
        vm.save()

        val state = vm.state.value
        assertEquals(setOf(SourceField.NAME, SourceField.RATED_POWER), state.errors.keys)
        assertFalse(state.isFinished)
        assertEquals(1, repository.sources.value.size)
    }

    @Test
    fun `editing a field clears its error`() {
        val vm = SourceEditViewModel(null, repository)
        vm.save()
        assertTrue(SourceField.NAME in vm.state.value.errors)
        vm.onNameChange("СЕС")
        assertFalse(SourceField.NAME in vm.state.value.errors)
    }

    @Test
    fun `valid new source is saved and form finishes`() {
        val vm = SourceEditViewModel(null, repository)
        vm.onNameChange("ВЕУ-2")
        vm.onTypeChange(SourceType.WIND)
        vm.onRatedPowerChange("15,5")
        vm.save()

        assertTrue(vm.state.value.isFinished)
        val saved = repository.sources.value.last()
        assertEquals("ВЕУ-2", saved.name)
        assertEquals(SourceType.WIND, saved.type)
        assertEquals(15.5, saved.ratedPowerKw, 0.0)
    }

    @Test
    fun `existing source is loaded and updated`() {
        val vm = SourceEditViewModel(7, repository)
        val loaded = vm.state.value
        assertFalse(loaded.isLoading)
        assertFalse(loaded.isNew)
        assertEquals("BESS", loaded.name)
        assertEquals("40", loaded.ratedPower)
        assertEquals("120", loaded.capacity)
        assertTrue(loaded.showCapacity)

        vm.onCapacityChange("150")
        vm.save()

        assertTrue(vm.state.value.isFinished)
        val updated = repository.sources.value.single()
        assertEquals(150.0, updated.capacityKwh, 0.0)
        assertEquals(42L, updated.createdAt)
    }

    @Test
    fun `battery without capacity is rejected`() {
        val vm = SourceEditViewModel(null, repository)
        vm.onNameChange("BESS-2")
        vm.onTypeChange(SourceType.BATTERY)
        vm.onRatedPowerChange("20")
        vm.save()
        assertEquals(setOf(SourceField.CAPACITY), vm.state.value.errors.keys)
    }

    @Test
    fun `repository failure keeps form open with error`() {
        repository.failNextOperation = true
        val vm = SourceEditViewModel(7, repository)
        vm.save()

        val state = vm.state.value
        assertFalse(state.isFinished)
        assertFalse(state.isSaving)
        assertNotNull(state.errorMessage)
    }

    @Test
    fun `missing source shows error`() {
        val vm = SourceEditViewModel(999, repository)
        assertEquals("Об'єкт не знайдено", vm.state.value.errorMessage)
    }

    @Test
    fun `delete removes source`() {
        val vm = SourceEditViewModel(7, repository)
        vm.delete()
        assertTrue(vm.state.value.isFinished)
        assertTrue(repository.sources.value.isEmpty())
    }
}