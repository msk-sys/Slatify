package com.msksys.slatify

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Test

class SlatifyLogicTest {

    @Test
    fun `enforces minimum 20 percent gap when adjusting min and max limits`() {
        val (min1, max1) = SlatifyController.enforceGapFromMin(rawMin = 65, currentMax = 80)
        assertEquals(65, min1)
        assertEquals(85, max1)

        val (min2, max2) = SlatifyController.enforceGapFromMax(currentMin = 60, rawMax = 70)
        assertEquals(50, min2)
        assertEquals(70, max2)

        val (min3, max3) = SlatifyController.enforceGapFromMin(rawMin = 80, currentMax = 85)
        assertEquals(80, min3)
        assertEquals(100, max3)

        val (min4, max4) = SlatifyController.enforceGapFromMax(currentMin = 40, rawMax = 50)
        assertEquals(30, min4)
        assertEquals(50, max4)
    }

    @Test
    fun `resolves Full at 100 percent, Not charging, and Charging states correctly`() {
        val fullOnState = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = false,
            batteryPercent = 100,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.FULL,
            SlatifyController.resolveStatusType(fullOnState),
        )

        val slatePausedKernelUnplugged = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = false,
            batteryPercent = 99,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.NOT_CHARGING,
            SlatifyController.resolveStatusType(slatePausedKernelUnplugged),
        )

        val cyclingCharging = SlatifyState(
            isActive = true,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 80,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.CHARGING,
            SlatifyController.resolveStatusType(cyclingCharging),
        )

        val offPluggedCharging = SlatifyState(
            isActive = false,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 74,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.CHARGING,
            SlatifyController.resolveStatusType(offPluggedCharging),
        )

        val offUnplugged = SlatifyState(
            isActive = false,
            isSlatePaused = false,
            isPlugged = false,
            batteryPercent = 74,
            batteryStatus = BatteryManager.BATTERY_STATUS_DISCHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.NOT_CHARGING,
            SlatifyController.resolveStatusType(offUnplugged),
        )

        val offFull = SlatifyState(
            isActive = false,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 100,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.FULL,
            SlatifyController.resolveStatusType(offFull),
        )
    }
}
