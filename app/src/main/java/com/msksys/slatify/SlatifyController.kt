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

data class SlatifyState(
    val isActive: Boolean = false,
    val isSlatePaused: Boolean = false,
    val minLimit: Int = SlatifyController.DEFAULT_MIN_LIMIT,
    val maxLimit: Int = SlatifyController.DEFAULT_MAX_LIMIT,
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

    const val DEFAULT_MIN_LIMIT = 60
    const val DEFAULT_MAX_LIMIT = 80
    const val MIN_SLIDER_LOW = 20
    const val MIN_SLIDER_HIGH = 80
    const val MAX_SLIDER_LOW = 50
    const val MAX_SLIDER_HIGH = 100
    const val MIN_LIMIT_GAP = 20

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
            val savedMin = p.getInt(KEY_MIN_LIMIT, DEFAULT_MIN_LIMIT).coerceIn(MIN_SLIDER_LOW, MIN_SLIDER_HIGH)
            val savedMax = p.getInt(KEY_MAX_LIMIT, DEFAULT_MAX_LIMIT).coerceIn(MAX_SLIDER_LOW, MAX_SLIDER_HIGH)
            val (minLimit, maxLimit) = enforceGapFromMin(savedMin, savedMax)
            val active = p.getBoolean(KEY_IS_ACTIVE, false)
            val paused = p.getBoolean(KEY_SLATE_PAUSED, active)
            _state.update {
                it.copy(
                    isActive = active,
                    isSlatePaused = paused,
                    minLimit = minLimit,
                    maxLimit = maxLimit,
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
        ensureInitialized(context)
        _state.update { it.copy(isCheckingRoot = true) }
        val granted = RootHelper.checkRootAccess()
        _state.update { it.copy(hasRoot = granted, isCheckingRoot = false) }
        if (!granted && _state.value.isActive) {
            mutex.withLock {
                persistActiveState(context, isActive = false, isSlatePaused = false)
                context.stopService(Intent(context.applicationContext, SlatifyService::class.java))
                syncExternalSurfaces(context)
            }
        }
        return granted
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
            _state.update { it.copy(hasRoot = hasRoot, isCheckingRoot = false) }
            if (!hasRoot) {
                persistActiveState(appContext, isActive = false, isSlatePaused = false)
                syncExternalSurfaces(appContext)
                return@withLock ToggleResult.RootDenied
            }

            RootHelper.setSlateMode(true)
            persistActiveState(appContext, isActive = true, isSlatePaused = true)
            refreshBatterySnapshot(appContext)

            val serviceIntent = Intent(appContext, SlatifyService::class.java)
            ContextCompat.startForegroundService(appContext, serviceIntent)
            syncExternalSurfaces(appContext)
            return@withLock ToggleResult.Success(true)
        } else {
            RootHelper.setSlateMode(false)
            persistActiveState(appContext, isActive = false, isSlatePaused = false)
            refreshBatterySnapshot(appContext)

            appContext.stopService(Intent(appContext, SlatifyService::class.java))
            syncExternalSurfaces(appContext)
            return@withLock ToggleResult.Success(false)
        }
    }

    fun updateSlatePaused(context: Context, paused: Boolean) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        prefs(appContext).edit().putBoolean(KEY_SLATE_PAUSED, paused).apply()
        _state.update { it.copy(isSlatePaused = paused) }
        syncExternalSurfaces(appContext)
    }

    fun updateMinLimit(context: Context, newMin: Int) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val (minLimit, maxLimit) = enforceGapFromMin(newMin, _state.value.maxLimit)
        saveLimits(appContext, minLimit, maxLimit)
    }

    fun updateMaxLimit(context: Context, newMax: Int) {
        val appContext = context.applicationContext
        ensureInitialized(appContext)
        val (minLimit, maxLimit) = enforceGapFromMax(_state.value.minLimit, newMax)
        saveLimits(appContext, minLimit, maxLimit)
    }

    private fun saveLimits(context: Context, minLimit: Int, maxLimit: Int) {
        prefs(context).edit()
            .putInt(KEY_MIN_LIMIT, minLimit)
            .putInt(KEY_MAX_LIMIT, maxLimit)
            .apply()
        _state.update { it.copy(minLimit = minLimit, maxLimit = maxLimit) }
    }

    internal fun enforceGapFromMin(rawMin: Int, currentMax: Int): Pair<Int, Int> {
        val minLimit = rawMin.coerceIn(MIN_SLIDER_LOW, MIN_SLIDER_HIGH)
        val maxLimit = if (currentMax - minLimit < MIN_LIMIT_GAP) {
            (minLimit + MIN_LIMIT_GAP).coerceIn(MAX_SLIDER_LOW, MAX_SLIDER_HIGH)
        } else {
            currentMax.coerceIn(MAX_SLIDER_LOW, MAX_SLIDER_HIGH)
        }
        val finalMin = minOf(minLimit, maxLimit - MIN_LIMIT_GAP).coerceIn(MIN_SLIDER_LOW, MIN_SLIDER_HIGH)
        return finalMin to maxLimit
    }

    internal fun enforceGapFromMax(currentMin: Int, rawMax: Int): Pair<Int, Int> {
        val maxLimit = rawMax.coerceIn(MAX_SLIDER_LOW, MAX_SLIDER_HIGH)
        val minLimit = if (maxLimit - currentMin < MIN_LIMIT_GAP) {
            (maxLimit - MIN_LIMIT_GAP).coerceIn(MIN_SLIDER_LOW, MIN_SLIDER_HIGH)
        } else {
            currentMin.coerceIn(MIN_SLIDER_LOW, MIN_SLIDER_HIGH)
        }
        val finalMax = maxOf(maxLimit, minLimit + MIN_LIMIT_GAP).coerceIn(MAX_SLIDER_LOW, MAX_SLIDER_HIGH)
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
        CHARGING,
        NOT_CHARGING,
    }

    fun resolveStatusType(state: SlatifyState): SlatifyStatus {
        if (state.batteryPercent >= 100) return SlatifyStatus.FULL
        if (state.isActive) {
            if (state.isSlatePaused) return SlatifyStatus.NOT_CHARGING
            return if (state.isPlugged) SlatifyStatus.CHARGING else SlatifyStatus.NOT_CHARGING
        }
        return if (
            state.isPlugged &&
            state.batteryStatus != BatteryManager.BATTERY_STATUS_DISCHARGING &&
            state.batteryStatus != BatteryManager.BATTERY_STATUS_NOT_CHARGING
        ) {
            SlatifyStatus.CHARGING
        } else {
            SlatifyStatus.NOT_CHARGING
        }
    }

    fun resolveStatusText(context: Context, state: SlatifyState): String {
        return when (resolveStatusType(state)) {
            SlatifyStatus.FULL -> context.getString(R.string.status_full)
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
