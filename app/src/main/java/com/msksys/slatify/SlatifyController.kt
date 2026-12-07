package com.msksys.slatify

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

data class SlatifyState(
    val isActive: Boolean = false,
    val isSlatePaused: Boolean = false,
    val minLimit: Int = SlatifyController.DEFAULT_MIN_LIMIT,
    val maxLimit: Int = SlatifyController.DEFAULT_MAX_LIMIT,
    val isCapMode: Boolean = false,
    val capLimit: Int = SlatifyController.DEFAULT_CAP_LIMIT,
    val isCapModeSupported: Boolean? = null,
    val hasRoot: Boolean? = null,
    val isCheckingRoot: Boolean = false,
    val batteryPercent: Int = 0,
    val batteryTempCelsius: Float = 0f,
    val isPlugged: Boolean = false,
    val batteryStatus: Int = BatteryManager.BATTERY_STATUS_UNKNOWN,
)

sealed interface ToggleResult {
    data class Success(val isActive: Boolean) : ToggleResult
    data object RootDenied : ToggleResult
}

object SlatifyController {

    private const val PREFS_NAME = "slatify_prefs"
    private const val KEY_IS_ACTIVE = "is_active"
    private const val KEY_SLATE_PAUSED = "slate_paused"
    private const val KEY_MIN_LIMIT = "min_limit"
    private const val KEY_MAX_LIMIT = "max_limit"
    private const val KEY_CAP_MODE = "cap_mode_enabled"
    private const val KEY_CAP_LIMIT = "cap_limit"

    const val DEFAULT_MIN_LIMIT = 60
    const val DEFAULT_MAX_LIMIT = 80
    const val DEFAULT_CAP_LIMIT = 80
    const val SLIDER_LOW = 20
    const val SLIDER_HIGH = 99
    const val MIN_LIMIT_GAP = 20
    const val CAP_SETTLE_HYSTERESIS = 3

    private val mutex = Mutex()
    private val _state = MutableStateFlow(SlatifyState())
    val state: StateFlow<SlatifyState> = _state.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val savedMin = p.getInt(KEY_MIN_LIMIT, DEFAULT_MIN_LIMIT).coerceIn(SLIDER_LOW, SLIDER_HIGH)
            val savedMax = p.getInt(KEY_MAX_LIMIT, DEFAULT_MAX_LIMIT).coerceIn(SLIDER_LOW, SLIDER_HIGH)
            val (minLimit, maxLimit) = enforceGapFromMin(savedMin, savedMax)
            val savedCapMode = p.getBoolean(KEY_CAP_MODE, false)
            val savedCapLimit = p.getInt(KEY_CAP_LIMIT, DEFAULT_CAP_LIMIT).coerceIn(SLIDER_LOW, SLIDER_HIGH)
            val active = p.getBoolean(KEY_IS_ACTIVE, false)
            val paused = p.getBoolean(KEY_SLATE_PAUSED, active && !savedCapMode)
            _state.update {
                it.copy(
                    isActive = active,
                    isSlatePaused = paused,
                    minLimit = minLimit,
                    maxLimit = maxLimit,
                    isCapMode = savedCapMode,
                    capLimit = savedCapLimit,
                )
            }
            refreshBatterySnapshot(context)
            initialized = true
        }
    }

    fun isActiveSync(context: Context): Boolean {
        ensureInitialized(context)
        return _state.value.isActive
    }

    suspend fun checkRoot(context: Context): Boolean {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        _state.update { it.copy(isCheckingRoot = true) }
        val granted = RootHelper.checkRootAccess()
        val capSupported = if (granted) RootHelper.checkCapModeSupported() else null
        _state.update {
            it.copy(
                hasRoot = granted,
                isCheckingRoot = false,
                isCapModeSupported = capSupported,
            )
        }
        if (granted && capSupported == false && _state.value.isCapMode) {
            prefs(appContext).edit().putBoolean(KEY_CAP_MODE, false).apply()
            _state.update { it.copy(isCapMode = false) }
        }
        if (!granted && _state.value.isActive) {
            mutex.withLock {
                persistActiveState(appContext, isActive = false, isSlatePaused = false)
                appContext.stopService(Intent(appContext, SlatifyService::class.java))
                syncExternalSurfaces(appContext)
            }
        }
        return granted
    }

    suspend fun refreshCapSupportIfNeeded(context: Context) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val current = _state.value
        if (current.hasRoot == true && current.isCapModeSupported == null) {
            val supported = RootHelper.checkCapModeSupported()
            _state.update { it.copy(isCapModeSupported = supported) }
            if (!supported && _state.value.isCapMode) {
                prefs(appContext).edit().putBoolean(KEY_CAP_MODE, false).apply()
                _state.update { it.copy(isCapMode = false) }
            }
        }
    }

    suspend fun toggleFromUi(context: Context): ToggleResult {
        ensureInitialized(context)
        val targetActive = !_state.value.isActive
        return setActive(context, targetActive)
    }

    suspend fun toggleFromExternal(context: Context): ToggleResult {
        ensureInitialized(context)
        val targetActive = !_state.value.isActive
        return setActive(context, targetActive)
    }

    suspend fun setActive(context: Context, enable: Boolean): ToggleResult = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)

        if (enable) {
            val hasRoot = RootHelper.checkRootAccess()
            if (!hasRoot) {
                _state.update {
                    it.copy(
                        hasRoot = false,
                        isCheckingRoot = false,
                        isCapModeSupported = null,
                    )
                }
                persistActiveState(appContext, isActive = false, isSlatePaused = false)
                syncExternalSurfaces(appContext)
                return@withLock ToggleResult.RootDenied
            }

            val capSupported = _state.value.isCapModeSupported ?: RootHelper.checkCapModeSupported()
            val useCapMode = _state.value.isCapMode && capSupported
            if (_state.value.isCapMode && !capSupported) {
                prefs(appContext).edit().putBoolean(KEY_CAP_MODE, false).apply()
            }
            _state.update {
                it.copy(
                    hasRoot = true,
                    isCheckingRoot = false,
                    isCapModeSupported = capSupported,
                    isCapMode = useCapMode,
                )
            }

            if (useCapMode) {
                RootHelper.setSlateMode(false)
                RootHelper.setFullCapacity(_state.value.capLimit)
                persistActiveState(appContext, isActive = true, isSlatePaused = false)
            } else {
                RootHelper.resetFullCapacityIfPresent()
                RootHelper.setSlateMode(true)
                persistActiveState(appContext, isActive = true, isSlatePaused = true)
            }

            refreshBatterySnapshot(appContext)
            val serviceIntent = Intent(appContext, SlatifyService::class.java)
            ContextCompat.startForegroundService(appContext, serviceIntent)
            syncExternalSurfaces(appContext)
            return@withLock ToggleResult.Success(true)
        } else {
            RootHelper.setSlateMode(false)
            RootHelper.resetFullCapacityIfPresent()
            persistActiveState(appContext, isActive = false, isSlatePaused = false)
            refreshBatterySnapshot(appContext)

            appContext.stopService(Intent(appContext, SlatifyService::class.java))
            syncExternalSurfaces(appContext)
            return@withLock ToggleResult.Success(false)
        }
    }

    suspend fun setCapModeEnabled(context: Context, enabled: Boolean) = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        if (enabled && _state.value.isCapModeSupported != true) {
            return@withLock
        }

        prefs(appContext).edit().putBoolean(KEY_CAP_MODE, enabled).apply()
        _state.update { it.copy(isCapMode = enabled) }

        if (_state.value.isActive) {
            if (enabled) {
                RootHelper.setSlateMode(false)
                RootHelper.setFullCapacity(_state.value.capLimit)
                persistActiveState(appContext, isActive = true, isSlatePaused = false)
            } else {
                RootHelper.resetFullCapacityIfPresent()
                val capacity = readBatteryCapacity(appContext)
                if (capacity <= _state.value.minLimit) {
                    RootHelper.setSlateMode(false)
                    persistActiveState(appContext, isActive = true, isSlatePaused = false)
                } else {
                    RootHelper.setSlateMode(true)
                    persistActiveState(appContext, isActive = true, isSlatePaused = true)
                }
            }
            refreshBatterySnapshot(appContext)
            ContextCompat.startForegroundService(appContext, Intent(appContext, SlatifyService::class.java))
            syncExternalSurfaces(appContext)
        }
    }

    fun updateSlateRange(context: Context, rawMin: Int, rawMax: Int) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val current = _state.value
        val (minLimit, maxLimit) = enforceRangeWithGap(
            currentMin = current.minLimit,
            currentMax = current.maxLimit,
            rawMin = rawMin,
            rawMax = rawMax,
        )
        saveLimits(appContext, minLimit, maxLimit)
    }

    suspend fun commitSlateRange(context: Context) = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val current = _state.value
        if (!current.isActive || current.isCapMode) return@withLock

        val capacity = readBatteryCapacity(appContext)
        if (capacity <= current.minLimit) {
            if (current.isSlatePaused) {
                if (RootHelper.setSlateMode(false)) {
                    persistActiveState(appContext, isActive = true, isSlatePaused = false)
                }
            }
        } else if (capacity >= current.maxLimit) {
            if (!current.isSlatePaused) {
                if (RootHelper.setSlateMode(true)) {
                    persistActiveState(appContext, isActive = true, isSlatePaused = true)
                }
            }
        }
        refreshBatterySnapshot(appContext)
        ContextCompat.startForegroundService(appContext, Intent(appContext, SlatifyService::class.java))
        syncExternalSurfaces(appContext)
    }

    fun updateCapLimit(context: Context, rawLimit: Int) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val clamped = rawLimit.coerceIn(SLIDER_LOW, SLIDER_HIGH)
        prefs(appContext).edit().putInt(KEY_CAP_LIMIT, clamped).apply()
        _state.update { it.copy(capLimit = clamped) }
    }

    suspend fun commitCapLimit(context: Context) = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val current = _state.value
        if (!current.isActive || !current.isCapMode) return@withLock

        RootHelper.setSlateMode(false)
        RootHelper.setFullCapacity(current.capLimit)
        refreshBatterySnapshot(appContext)
        ContextCompat.startForegroundService(appContext, Intent(appContext, SlatifyService::class.java))
        syncExternalSurfaces(appContext)
    }

    suspend fun reapplyOnPowerConnected(context: Context) = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val current = _state.value
        if (!current.isActive) return@withLock

        if (current.isCapMode) {
            RootHelper.setSlateMode(false)
            RootHelper.setFullCapacity(current.capLimit)
        } else {
            val capacity = readBatteryCapacity(appContext)
            if (current.isSlatePaused && capacity > current.minLimit) {
                RootHelper.setSlateMode(true)
            }
        }
        refreshBatterySnapshot(appContext)
        syncExternalSurfaces(appContext)
    }

    suspend fun evaluateServiceCycle(context: Context) = mutex.withLock {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        refreshBatterySnapshot(appContext)

        val current = _state.value
        if (!current.isActive || current.isCapMode) return@withLock

        val capacity = readBatteryCapacity(appContext)
        if (capacity <= current.minLimit) {
            if (current.isSlatePaused) {
                if (RootHelper.setSlateMode(false)) {
                    persistActiveState(appContext, isActive = true, isSlatePaused = false)
                    refreshBatterySnapshot(appContext)
                    syncExternalSurfaces(appContext)
                }
            }
        } else if (capacity >= current.maxLimit) {
            if (!current.isSlatePaused) {
                if (RootHelper.setSlateMode(true)) {
                    persistActiveState(appContext, isActive = true, isSlatePaused = true)
                    refreshBatterySnapshot(appContext)
                    syncExternalSurfaces(appContext)
                }
            } else if (RootHelper.readSlateMode() != 1) {
                RootHelper.setSlateMode(true)
                refreshBatterySnapshot(appContext)
                syncExternalSurfaces(appContext)
            }
        } else if (current.isSlatePaused && RootHelper.readSlateMode() != 1) {
            RootHelper.setSlateMode(true)
            refreshBatterySnapshot(appContext)
            syncExternalSurfaces(appContext)
        }
    }

    fun updateSlatePaused(context: Context, paused: Boolean) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        prefs(appContext).edit().putBoolean(KEY_SLATE_PAUSED, paused).apply()
        _state.update { it.copy(isSlatePaused = paused) }
        syncExternalSurfaces(appContext)
    }

    private fun saveLimits(context: Context, minLimit: Int, maxLimit: Int) {
        prefs(context).edit()
            .putInt(KEY_MIN_LIMIT, minLimit)
            .putInt(KEY_MAX_LIMIT, maxLimit)
            .apply()
        _state.update { it.copy(minLimit = minLimit, maxLimit = maxLimit) }
    }

    internal fun enforceRangeWithGap(
        currentMin: Int,
        currentMax: Int,
        rawMin: Int,
        rawMax: Int,
    ): Pair<Int, Int> {
        val clampedMin = rawMin.coerceIn(SLIDER_LOW, SLIDER_HIGH)
        val clampedMax = rawMax.coerceIn(SLIDER_LOW, SLIDER_HIGH)
        if (clampedMax - clampedMin >= MIN_LIMIT_GAP) {
            return clampedMin to clampedMax
        }
        val minDelta = abs(clampedMin - currentMin)
        val maxDelta = abs(clampedMax - currentMax)
        return if (minDelta > maxDelta) {
            enforceGapFromMin(clampedMin, clampedMax)
        } else {
            enforceGapFromMax(clampedMin, clampedMax)
        }
    }

    internal fun enforceGapFromMin(rawMin: Int, currentMax: Int): Pair<Int, Int> {
        val minLimit = rawMin.coerceIn(SLIDER_LOW, SLIDER_HIGH - MIN_LIMIT_GAP)
        val maxLimit = if (currentMax - minLimit < MIN_LIMIT_GAP) {
            (minLimit + MIN_LIMIT_GAP).coerceIn(SLIDER_LOW + MIN_LIMIT_GAP, SLIDER_HIGH)
        } else {
            currentMax.coerceIn(SLIDER_LOW + MIN_LIMIT_GAP, SLIDER_HIGH)
        }
        val finalMin = minOf(minLimit, maxLimit - MIN_LIMIT_GAP).coerceIn(SLIDER_LOW, SLIDER_HIGH - MIN_LIMIT_GAP)
        return finalMin to maxLimit
    }

    internal fun enforceGapFromMax(currentMin: Int, rawMax: Int): Pair<Int, Int> {
        val maxLimit = rawMax.coerceIn(SLIDER_LOW + MIN_LIMIT_GAP, SLIDER_HIGH)
        val minLimit = if (maxLimit - currentMin < MIN_LIMIT_GAP) {
            (maxLimit - MIN_LIMIT_GAP).coerceIn(SLIDER_LOW, SLIDER_HIGH - MIN_LIMIT_GAP)
        } else {
            currentMin.coerceIn(SLIDER_LOW, SLIDER_HIGH - MIN_LIMIT_GAP)
        }
        val finalMax = maxOf(maxLimit, minLimit + MIN_LIMIT_GAP).coerceIn(SLIDER_LOW + MIN_LIMIT_GAP, SLIDER_HIGH)
        return minLimit to finalMax
    }

    private fun persistActiveState(context: Context, isActive: Boolean, isSlatePaused: Boolean) {
        prefs(context).edit()
            .putBoolean(KEY_IS_ACTIVE, isActive)
            .putBoolean(KEY_SLATE_PAUSED, isSlatePaused)
            .apply()
        _state.update { it.copy(isActive = isActive, isSlatePaused = isSlatePaused) }
    }

    fun readBatteryCapacity(context: Context, batteryIntent: Intent? = null): Int {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val propertyCap = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (propertyCap in 1..100) {
            return propertyCap
        }
        val intent = batteryIntent ?: context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        return if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            propertyCap.coerceIn(0, 100)
        }
    }

    fun refreshBatterySnapshot(context: Context, batteryIntent: Intent? = null) {
        val appContext = context.applicationContext
        val intent = batteryIntent ?: appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val capacity = readBatteryCapacity(appContext, intent)
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN

        _state.update {
            it.copy(
                batteryPercent = capacity,
                batteryTempCelsius = tempTenths / 10f,
                isPlugged = plugged != 0,
                batteryStatus = status,
            )
        }
    }

    enum class SlatifyStatus {
        FULL,
        BYPASS_ACTIVE,
        CHARGING,
        NOT_CHARGING,
    }

    fun resolveStatusType(state: SlatifyState): SlatifyStatus {
        if (state.batteryPercent >= 100) return SlatifyStatus.FULL
        if (state.isActive && state.isCapMode && state.isPlugged) {
            if (state.batteryPercent >= state.capLimit) {
                return SlatifyStatus.BYPASS_ACTIVE
            }
            val settleFloor = (state.capLimit - CAP_SETTLE_HYSTERESIS).coerceAtLeast(SLIDER_LOW)
            val isKernelPausedNearCap = state.batteryPercent >= settleFloor &&
                state.batteryStatus != BatteryManager.BATTERY_STATUS_CHARGING &&
                state.batteryStatus != BatteryManager.BATTERY_STATUS_UNKNOWN
            if (isKernelPausedNearCap) {
                return SlatifyStatus.BYPASS_ACTIVE
            }
        }
        if (state.batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING) {
            return SlatifyStatus.CHARGING
        }
        return if (
            state.isPlugged &&
            state.batteryStatus != BatteryManager.BATTERY_STATUS_DISCHARGING &&
            state.batteryStatus != BatteryManager.BATTERY_STATUS_NOT_CHARGING &&
            state.batteryStatus != BatteryManager.BATTERY_STATUS_FULL
        ) {
            SlatifyStatus.CHARGING
        } else {
            SlatifyStatus.NOT_CHARGING
        }
    }

    fun resolveStatusText(context: Context, state: SlatifyState): String {
        return when (resolveStatusType(state)) {
            SlatifyStatus.FULL -> context.getString(R.string.status_full)
            SlatifyStatus.BYPASS_ACTIVE -> context.getString(R.string.status_bypass_active)
            SlatifyStatus.CHARGING -> context.getString(R.string.status_charging)
            SlatifyStatus.NOT_CHARGING -> context.getString(R.string.status_not_charging)
        }
    }

    fun syncExternalSurfaces(context: Context) {
        val appContext = context.applicationContext
        SlatifyWidgetProvider.updateAllWidgets(appContext)
        try {
            TileService.requestListeningState(
                appContext,
                ComponentName(appContext, SlatifyTileService::class.java),
            )
        } catch (_: Exception) {
            // Safe fallback if tile is not yet added or OS disallows request
        }
    }
}
