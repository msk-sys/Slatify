package com.msksys.slatify

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object RootHelper {

    private const val SLATE_MODE_PATH = "/sys/class/power_supply/battery/batt_slate_mode"
    private const val FULL_CAPACITY_PATH = "/sys/class/power_supply/battery/batt_full_capacity"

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

    suspend fun checkCapModeSupported(): Boolean = withContext(Dispatchers.IO) {
        runRootCommand("test -e $FULL_CAPACITY_PATH && test -w $FULL_CAPACITY_PATH")
    }

    suspend fun readSlateMode(): Int? = withContext(Dispatchers.IO) {
        readRootOutput("cat $SLATE_MODE_PATH")?.trim()?.toIntOrNull()
    }

    suspend fun setSlateMode(enable: Boolean): Boolean = withContext(Dispatchers.IO) {
        val value = if (enable) "1" else "0"
        runRootCommand("echo $value > $SLATE_MODE_PATH")
    }

    suspend fun setFullCapacity(percent: Int): Boolean = withContext(Dispatchers.IO) {
        val clamped = percent.coerceIn(20, 100)
        runRootCommand("echo $clamped > $FULL_CAPACITY_PATH")
    }

    suspend fun resetFullCapacityIfPresent(): Boolean = withContext(Dispatchers.IO) {
        runRootCommand("if [ -w $FULL_CAPACITY_PATH ]; then echo 100 > $FULL_CAPACITY_PATH; fi")
    }

    private fun readRootOutput(command: String): String? {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (process.waitFor() == 0) output else null
        } catch (_: Exception) {
            null
        }
    }

    private fun runRootCommand(command: String): Boolean {
        return try {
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
