package com.msksys.slatify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object RootHelper {

    private const val SLATE_MODE_PATH = "/sys/class/power_supply/battery/batt_slate_mode"

    suspend fun checkRootAccess(): Boolean = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            exitCode == 0 && output.contains("uid=0")
        } catch (_: Exception) {
            false
        }
    }

    suspend fun setSlateMode(enable: Boolean): Boolean = withContext(Dispatchers.IO) {
        val value = if (enable) "1" else "0"
        val command = "echo $value > $SLATE_MODE_PATH"
        try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor() == 0
        } catch (_: Exception) {
            false
        }
    }
}
