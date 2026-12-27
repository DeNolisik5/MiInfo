package com.narezany.miinfo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryLiveTest {
    private fun snapshotBattery() = BatteryInfo(
        percent = 40,
        status = "Разряжается",
        health = "Хорошее",
        plugged = "От сети не питается",
        temperatureC = 30f,
        voltageMv = 3800,
        technology = "Li-ion",
        currentMa = 500f,
        chargeCounterMah = 1800f,
        estimatedCapacityMah = 4500f,
        energyRemainingMwh = 7000f,
        charging = false,
    )

    @Test
    fun liveReadingsOverrideSnapshotValues() {
        val merged = snapshotBattery().withLive(
            LiveStats(
                batteryPercent = 41,
                batteryCharging = true,
                batteryTemperatureC = 31.5f,
                ramUsedBytes = 0L,
                ramTotalBytes = 0L,
                coreCurrentKHz = emptyList(),
                loadAverage = null,
                batteryStatus = "Заряжается",
                batteryPlugged = "USB",
                batteryHealth = "Хорошее",
                batteryVoltageMv = 4010,
                batteryCurrentMa = 1200f,
                batteryChargeCounterMah = 1850f,
                batteryEstimatedCapacityMah = 4512f,
                batteryEnergyRemainingMwh = 7200f,
            ),
        )

        assertEquals(41, merged.percent)
        assertTrue(merged.charging)
        assertEquals("Заряжается", merged.status)
        assertEquals("USB", merged.plugged)
        assertEquals(31.5f, merged.temperatureC!!, 0.001f)
        assertEquals(4010, merged.voltageMv!!)
        assertEquals(1200f, merged.currentMa!!, 0.001f)
        assertEquals(1850f, merged.chargeCounterMah!!, 0.001f)
        assertEquals(4512f, merged.estimatedCapacityMah!!, 0.001f)
        assertEquals(7200f, merged.energyRemainingMwh!!, 0.001f)
        assertEquals("Li-ion", merged.technology)
    }

    @Test
    fun missingLiveFieldsFallBackToSnapshot() {
        val merged = snapshotBattery().withLive(
            LiveStats(
                batteryPercent = 39,
                batteryCharging = false,
                batteryTemperatureC = null,
                ramUsedBytes = 0L,
                ramTotalBytes = 0L,
                coreCurrentKHz = emptyList(),
                loadAverage = null,
            ),
        )

        assertEquals(39, merged.percent)
        assertFalse(merged.charging)
        assertEquals(30f, merged.temperatureC!!, 0.001f)
        assertEquals(3800, merged.voltageMv!!)
        assertEquals(500f, merged.currentMa!!, 0.001f)
        assertEquals("Разряжается", merged.status)
        assertEquals(snapshotBattery(), snapshotBattery().withLive(null))
        assertNull(snapshotBattery().copy(temperatureC = null).withLive(null).temperatureC)
    }

    @Test
    fun liveBatteryUpdatesSummaryPercentAndState() {
        val merged = snapshotBattery().withLive(
            LiveStats(
                batteryPercent = 87,
                batteryCharging = true,
                batteryTemperatureC = 32f,
                ramUsedBytes = 0L,
                ramTotalBytes = 0L,
                coreCurrentKHz = emptyList(),
                loadAverage = null,
                batteryStatus = "Заряжается",
            ),
        )

        assertEquals("87% · заряжается", batterySummary(merged))
        assertEquals("40% · разряжается", batterySummary(snapshotBattery().withLive(null)))
    }
}
