package com.msksys.slatify

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class SlatifyViewModel(application: Application) : AndroidViewModel(application) {

    val state: StateFlow<SlatifyState> = SlatifyController.state

    private var receiverRegistered = false
    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            SlatifyController.refreshBatterySnapshot(context, intent)
        }
    }

    init {
        SlatifyController.ensureInitialized(application)
        SlatifyController.refreshBatterySnapshot(application)
        application.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        receiverRegistered = true
        checkRootAccess()
    }

    fun checkRootAccess() {
        viewModelScope.launch {
            SlatifyController.checkRoot(getApplication())
        }
    }

    fun refreshCapSupportIfNeeded() {
        viewModelScope.launch {
            SlatifyController.refreshCapSupportIfNeeded(getApplication())
        }
    }

    fun toggleSlatify() {
        viewModelScope.launch {
            SlatifyController.toggleFromUi(getApplication())
        }
    }

    fun updateSlateRange(minLimit: Int, maxLimit: Int) {
        SlatifyController.updateSlateRange(getApplication(), minLimit, maxLimit)
    }

    fun commitSlateRange() {
        viewModelScope.launch {
            SlatifyController.commitSlateRange(getApplication())
        }
    }

    fun setCapModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            SlatifyController.setCapModeEnabled(getApplication(), enabled)
        }
    }

    fun updateCapLimit(capLimit: Int) {
        SlatifyController.updateCapLimit(getApplication(), capLimit)
    }

    fun commitCapLimit() {
        viewModelScope.launch {
            SlatifyController.commitCapLimit(getApplication())
        }
    }

    override fun onCleared() {
        if (receiverRegistered) {
            try {
                getApplication<Application>().unregisterReceiver(batteryReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
            receiverRegistered = false
        }
        super.onCleared()
    }
}
