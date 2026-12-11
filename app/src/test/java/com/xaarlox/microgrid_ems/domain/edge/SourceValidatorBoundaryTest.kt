package com.xaarlox.microgrid_ems.domain.edge

import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.logic.SourceValidator
import com.xaarlox.microgrid_ems.domain.logic.ValidationResult
import com.xaarlox.microgrid_ems.domain.model.SourceType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Boundary value analysis of the asset form. Every row is a separate test case:
 * name, type, power text, capacity text → expected set of invalid fields.
 * The values sit exactly on, just below and just above each limit
 */
@RunWith(Parameterized::class)
class SourceValidatorBoundaryTest(
    private val case: String,
    private val name: String,
    private val type: SourceType,
    private val power: String,
    private val capacity: String,
    private val expectedErrors: Set<SourceField>
) {
    companion object {
        private val longName = "Н".repeat(SourceValidator.NAME_MAX_LENGTH)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf(
                "min power just above zero",
                "СЕС",
                SourceType.SOLAR,
                "0.001",
                "",
                emptySet<SourceField>()
            ),
            arrayOf("zero power", "СЕС", SourceType.SOLAR, "0", "", setOf(SourceField.RATED_POWER)),
            arrayOf(
                "negative power",
                "СЕС",
                SourceType.SOLAR,
                "-5",
                "",
                setOf(SourceField.RATED_POWER)
            ),
            arrayOf(
                "max power exactly",
                "СЕС",
                SourceType.SOLAR,
                "10000",
                "",
                emptySet<SourceField>()
            ),
            arrayOf(
                "max power + 0.01",
                "СЕС",
                SourceType.SOLAR,
                "10000,01",
                "",
                setOf(SourceField.RATED_POWER)
            ),
            arrayOf("comma decimal", "ВЕУ", SourceType.WIND, "12,5", "", emptySet<SourceField>()),
            arrayOf(
                "spaces around number",
                "ВЕУ",
                SourceType.WIND,
                "  7.5  ",
                "",
                emptySet<SourceField>()
            ),
            arrayOf(
                "not a number",
                "ВЕУ",
                SourceType.WIND,
                "12kW",
                "",
                setOf(SourceField.RATED_POWER)
            ),
            arrayOf("NaN text", "ВЕУ", SourceType.WIND, "NaN", "", setOf(SourceField.RATED_POWER)),
            arrayOf(
                "Infinity text",
                "ВЕУ",
                SourceType.WIND,
                "Infinity",
                "",
                setOf(SourceField.RATED_POWER)
            ),
            arrayOf(
                "name of max length",
                longName,
                SourceType.SOLAR,
                "10",
                "",
                emptySet<SourceField>()
            ),
            arrayOf(
                "name too long",
                longName + "Х",
                SourceType.SOLAR,
                "10",
                "",
                setOf(SourceField.NAME)
            ),
            arrayOf("blank name", "   ", SourceType.SOLAR, "10", "", setOf(SourceField.NAME)),
            arrayOf(
                "capacity ignored for PV",
                "СЕС",
                SourceType.SOLAR,
                "10",
                "abc",
                emptySet<SourceField>()
            ),
            arrayOf(
                "battery 4C exactly",
                "BESS",
                SourceType.BATTERY,
                "400",
                "100",
                emptySet<SourceField>()
            ),
            arrayOf(
                "battery above 4C",
                "BESS",
                SourceType.BATTERY,
                "401",
                "100",
                setOf(SourceField.RATED_POWER)
            ),
            arrayOf(
                "battery without capacity",
                "BESS",
                SourceType.BATTERY,
                "50",
                "",
                setOf(SourceField.CAPACITY)
            ),
            arrayOf(
                "battery zero capacity",
                "BESS",
                SourceType.BATTERY,
                "50",
                "0",
                setOf(SourceField.CAPACITY)
            ),
            arrayOf(
                "battery max capacity",
                "BESS",
                SourceType.BATTERY,
                "50",
                "50000",
                emptySet<SourceField>()
            ),
            arrayOf(
                "battery capacity above max",
                "BESS",
                SourceType.BATTERY,
                "50",
                "50000.5",
                setOf(SourceField.CAPACITY)
            ),
            arrayOf(
                "all fields wrong",
                "",
                SourceType.BATTERY,
                "",
                "x",
                setOf(SourceField.NAME, SourceField.RATED_POWER, SourceField.CAPACITY)
            )
        )
    }

    @Test
    fun validate() {
        val result =
            SourceValidator.validate(0, name, type, power, capacity, isActive = true, createdAt = 0)
        val errors = when (result) {
            is ValidationResult.Valid -> emptySet()
            is ValidationResult.Invalid -> result.errors.keys
        }
        assertEquals(case, expectedErrors, errors)
    }
}