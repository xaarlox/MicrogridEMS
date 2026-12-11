package com.xaarlox.microgrid_ems.domain.edge

import com.xaarlox.microgrid_ems.domain.logic.BatteryState
import com.xaarlox.microgrid_ems.domain.logic.DispatchInput
import com.xaarlox.microgrid_ems.domain.logic.DispatchResult
import com.xaarlox.microgrid_ems.domain.logic.EmsDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * Property-based style test: 20 000 random (but reproducible, seeded) situations,
 * including extreme ones, and invariants that must hold for ANY input of the EMS algorithm
 */
class DispatcherInvariantsTest {

    private val eps = 1e-6

    private fun randomInput(r: Random): DispatchInput {
        // Every 10th case is an extreme one: zero/huge values, empty or full battery, no grid
        val extreme = r.nextInt(10) == 0
        fun pick(normal: Double, vararg special: Double) =
            if (extreme) special[r.nextInt(special.size)] else normal

        val socMin = r.nextDouble(0.0, 40.0)
        val socMax = r.nextDouble(socMin + 20.0, 100.0)
        return DispatchInput(
            pvKw = pick(r.nextDouble(0.0, 200.0), 0.0, 1e4),
            windKw = pick(r.nextDouble(0.0, 50.0), 0.0, 1e4),
            loadKw = pick(r.nextDouble(0.0, 200.0), 0.0, 1e4),
            battery = BatteryState(
                capacityKwh = pick(r.nextDouble(0.0, 500.0), 0.0, 0.001, 1e5),
                maxPowerKw = pick(r.nextDouble(0.0, 200.0), 0.0, 1e5),
                socPercent = pick(r.nextDouble(socMin, socMax), socMin, socMax, 0.0, 100.0)
            ),
            socMinPercent = socMin,
            socMaxPercent = socMax,
            gridAvailable = r.nextInt(5) != 0,
            gridLimitKw = pick(r.nextDouble(0.0, 150.0), 0.0, 1e4),
            dtHours = pick(r.nextDouble(1.0 / 60, 1.0), 1e-6, 24.0)
        )
    }

    private fun check(input: DispatchInput, out: DispatchResult) {
        val generation = input.pvKw + input.windKw
        val supply =
            generation + out.gridKw.coerceAtLeast(0.0) + (-out.batteryKw).coerceAtLeast(0.0) + out.unservedKw
        val demand =
            input.loadKw + out.batteryKw.coerceAtLeast(0.0) + (-out.gridKw).coerceAtLeast(0.0) + out.curtailedKw
        val ctx = "input=$input out=$out"

        // 1. Power balance (energy conservation at the bus)
        assertEquals(ctx, supply, demand, eps * maxOf(1.0, supply))
        // 2. No negative "slack" quantities
        assertTrue(ctx, out.curtailedKw >= -eps && out.unservedKw >= -eps)
        // 3. Never curtail and shed load at the same time; never charge and discharge (single sign)
        assertTrue(ctx, out.curtailedKw < eps || out.unservedKw < eps)
        // 4. Battery power within the inverter rating, zero without a battery
        assertTrue(ctx, abs(out.batteryKw) <= input.battery.maxPowerKw + eps)
        if (input.battery.capacityKwh <= 0 || input.battery.maxPowerKw <= 0) assertEquals(
            ctx,
            0.0,
            out.batteryKw,
            eps
        )
        // 5. Grid exchange within the limit and zero in island mode
        assertTrue(ctx, abs(out.gridKw) <= input.gridLimitKw + eps)
        if (!input.gridAvailable) assertEquals(ctx, 0.0, out.gridKw, eps)
        // 6. SoC stays physical and does not cross the configured window because of this step
        assertTrue(ctx, out.socPercent in -eps..100.0 + eps)
        if (out.batteryKw > eps) assertTrue(
            ctx,
            out.socPercent <= maxOf(input.socMaxPercent, input.battery.socPercent) + 1e-6
        )
        if (out.batteryKw < -eps) assertTrue(
            ctx,
            out.socPercent >= minOf(input.socMinPercent, input.battery.socPercent) - 1e-6
        )
        // 7. Priorities: load is shed only if the battery and the grid are exhausted
        if (out.unservedKw > eps) {
            val batteryMaxed =
                input.battery.capacityKwh <= 0 || abs(out.batteryKw) >= input.battery.maxPowerKw - 1e-6 ||
                        out.socPercent <= input.socMinPercent + 1e-6 || input.battery.socPercent <= input.socMinPercent
            assertTrue(ctx, batteryMaxed)
            assertTrue(ctx, !input.gridAvailable || out.gridKw >= input.gridLimitKw - 1e-6)
        }
        // 8. Export only after the battery stopped absorbing (self-consumption priority)
        if (out.gridKw < -eps && input.battery.capacityKwh > 0 && input.battery.maxPowerKw > 0) {
            val canCharge =
                out.batteryKw < input.battery.maxPowerKw - 1e-6 && out.socPercent < input.socMaxPercent - 1e-6
            assertTrue(ctx, !canCharge)
        }
    }

    @Test
    fun invariantsHoldFor20000RandomSituations() {
        val r = Random(2026)
        repeat(20_000) {
            val input = randomInput(r)
            check(input, EmsDispatcher.dispatch(input))
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonPositiveTimeStepIsRejected() {
        EmsDispatcher.dispatch(
            DispatchInput(
                1.0,
                0.0,
                1.0,
                BatteryState(10.0, 5.0, 50.0),
                10.0,
                90.0,
                true,
                10.0,
                dtHours = 0.0
            )
        )
    }

    @Test
    fun negativeSensorReadingsAreTreatedAsZero() {
        val out = EmsDispatcher.dispatch(
            DispatchInput(
                -5.0,
                -1.0,
                -3.0,
                BatteryState(100.0, 50.0, 50.0),
                10.0,
                90.0,
                true,
                10.0,
                0.25
            )
        )
        assertEquals(0.0, out.batteryKw, 0.0)
        assertEquals(0.0, out.gridKw, 0.0)
    }

    @Test
    fun repeatedStepsNeverLeaveTheSocWindow() {
        // 10 days of 5-minute steps with a constant surplus, then a constant deficit
        var soc = 50.0
        val battery = { s: Double -> BatteryState(100.0, 40.0, s) }
        repeat(2_880) {
            soc = EmsDispatcher.dispatch(
                DispatchInput(
                    80.0,
                    0.0,
                    10.0,
                    battery(soc),
                    10.0,
                    95.0,
                    false,
                    0.0,
                    5.0 / 60
                )
            ).socPercent
            assertTrue(soc <= 95.0 + 1e-9)
        }
        assertEquals(95.0, soc, 1e-6)
        repeat(2_880) {
            soc = EmsDispatcher.dispatch(
                DispatchInput(
                    0.0,
                    0.0,
                    30.0,
                    battery(soc),
                    10.0,
                    95.0,
                    false,
                    0.0,
                    5.0 / 60
                )
            ).socPercent
            assertTrue(soc >= 10.0 - 1e-9)
        }
        assertEquals(10.0, soc, 1e-6)
    }
}