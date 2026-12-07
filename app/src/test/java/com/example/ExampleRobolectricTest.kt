package com.example

import android.content.Context
import android.os.BatteryManager
import androidx.test.core.app.ApplicationProvider
import com.msksys.slatify.SlatifyController
import com.msksys.slatify.SlatifyState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Slatify`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Slatify", appName)
    }

    @Test
    fun `enforces minimum 20 percent gap when moving sliders`() {
        val (min1, max1) = SlatifyController.enforceGapFromMin(rawMin = 65, currentMax = 80)
        assertEquals(65, min1)
        assertEquals(85, max1)

        val (min2, max2) = SlatifyController.enforceGapFromMax(currentMin = 60, rawMax = 70)
        assertEquals(50, min2)
        assertEquals(70, max2)

        val (min3, max3) = SlatifyController.enforceGapFromMin(rawMin = 85, currentMax = 90)
        assertEquals(79, min3)
        assertEquals(99, max3)
    }

    @Test
    fun `resolves not charging, charging, and full status accurately`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val unpluggedState = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = false,
            batteryPercent = 74,
        )
        assertEquals("Not charging", SlatifyController.resolveStatusText(context, unpluggedState))

        val pausedState = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = true,
            batteryPercent = 74,
            batteryStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING,
        )
        assertEquals("Not charging", SlatifyController.resolveStatusText(context, pausedState))

        val kernelResetChargingState = SlatifyState(
            isActive = true,
            isSlatePaused = true,
            isPlugged = true,
            batteryPercent = 74,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals("Charging", SlatifyController.resolveStatusText(context, kernelResetChargingState))

        val cyclingChargingState = SlatifyState(
            isActive = true,
            isSlatePaused = false,
            isPlugged = true,
            batteryPercent = 60,
        )
        assertEquals("Charging", SlatifyController.resolveStatusText(context, cyclingChargingState))

        val capBypassState = SlatifyState(
            isActive = true,
            isCapMode = true,
            capLimit = 50,
            isPlugged = true,
            batteryPercent = 50,
            batteryStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING,
        )
        assertEquals("Bypass Active", SlatifyController.resolveStatusText(context, capBypassState))

        val offChargingState = SlatifyState(
            isActive = false,
            isSlatePaused = false,
            isPlugged = true,
            batteryStatus = BatteryManager.BATTERY_STATUS_CHARGING,
        )
        assertEquals("Charging", SlatifyController.resolveStatusText(context, offChargingState))
    }
}
