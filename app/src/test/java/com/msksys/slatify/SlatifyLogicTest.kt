package com.msksys.slatify

import android.os.BatteryManager
import org.junit.Assert.assertEquals
import org.junit.Test

class SlatifyLogicTest {

    @Test
    fun `enforces minimum 20 percent gap within 20 to 99 range`() {
        val (min1, max1) = SlatifyController.enforceGapFromMin(rawMin = 65, currentMax = 80)
        assertEquals(65, min1)
        assertEquals(85, max1)

        val (min2, max2) = SlatifyController.enforceGapFromMax(currentMin = 60, rawMax = 70)
        assertEquals(50, min2)
        assertEquals(70, max2)

        val (min3, max3) = SlatifyController.enforceGapFromMin(rawMin = 85, currentMax = 90)
        assertEquals(79, min3)
        assertEquals(99, max3)

        val (min4, max4) = SlatifyController.enforceGapFromMax(currentMin = 40, rawMax = 35)
        assertEquals(20, min4)
        assertEquals(40, max4)

        val (min5, max5) = SlatifyController.enforceRangeWithGap(
            currentMin = 60,
            currentMax = 80,
            rawMin = 68,
            rawMax = 80,
        )
        assertEquals(68, min5)
        assertEquals(88, max5)
    }

    @Test
    fun `resolves Full, Bypass Active, Charging, and Not charging accurately for Slate and Cap Mode`() {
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

        val slateModeAtSamePercentDoesNotShowBypass = SlatifyState(
            isActive = true,
            isCapMode = false,
            isSlatePaused = true,
            capLimit = 80,
            isPlugged = true,
            batteryPercent = 80,
            batteryStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.NOT_CHARGING,
            SlatifyController.resolveStatusType(slateModeAtSamePercentDoesNotShowBypass),
        )

        val slateKernelResetCharging = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = true,
            batteryPercent = 72,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.CHARGING,
            SlatifyController.resolveStatusType(slateKernelResetCharging),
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

        val capModeClimbing = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 50,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 49,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.CHARGING,
            SlatifyController.resolveStatusType(capModeClimbing),
        )

        val capModeSettledBelowPaused = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 50,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 49,
            batteryStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.BYPASS_ACTIVE,
            SlatifyController.resolveStatusType(capModeSettledBelowPaused),
        )

        val capModeHoldingAtCeiling = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 80,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 80,
            batteryStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.BYPASS_ACTIVE,
            SlatifyController.resolveStatusType(capModeHoldingAtCeiling),
        )

        val capModeAtCeilingOsReportsCharging = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 80,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 80,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.BYPASS_ACTIVE,
            SlatifyController.resolveStatusType(capModeAtCeilingOsReportsCharging),
        )

        val capModeKernelReportsFullUnder100 = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 80,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 80,
            batteryStatus = BatteryManager.BATTERY_STATUS_FULL,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.BYPASS_ACTIVE,
            SlatifyController.resolveStatusType(capModeKernelReportsFullUnder100),
        )

        val capModeUnpluggedAtCap = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 80,
            isSlatePaused = false,
            isPlugged = false,
            batteryPercent = 80,
            batteryStatus = BatteryManager.BATTERY_STATUS_DISCHARGING,
        )
        assertEquals(
            SlatifyController.SlatifyStatus.NOT_CHARGING,
            SlatifyController.resolveStatusType(capModeUnpluggedAtCap),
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
    }
}
