package com.msksys.slatify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SlatifyService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var powerConnectedJob: Job? = null
    private var receiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    SlatifyController.refreshBatterySnapshot(context, intent)
                    updateNotification()
                    SlatifyController.syncExternalSurfaces(context)
                }
                Intent.ACTION_POWER_CONNECTED -> {
                    if (SlatifyController.isActiveSync(context)) {
                        powerConnectedJob?.cancel()
                        powerConnectedJob = serviceScope.launch {
                            delay(POWER_CONNECTED_REAPPLY_DELAY_MS)
                            if (SlatifyController.isActiveSync(this@SlatifyService)) {
                                SlatifyController.reapplyOnPowerConnected(this@SlatifyService)
                                updateNotification()
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        SlatifyController.ensureInitialized(this)
        createNotificationChannel()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
            }
            registerReceiver(batteryReceiver, filter)
            receiverRegistered = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        SlatifyController.ensureInitialized(this)
        if (!SlatifyController.isActiveSync(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            while (isActive) {
                delay(POLL_INTERVAL_MS)
                if (!SlatifyController.isActiveSync(this@SlatifyService)) {
                    stopSelf()
                    break
                }
                SlatifyController.evaluateServiceCycle(this@SlatifyService)
                updateNotification()
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = SlatifyController.state.value
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusType = SlatifyController.resolveStatusType(state)
        val contentText = if (state.isCapMode) {
            when (statusType) {
                SlatifyController.SlatifyStatus.BYPASS_ACTIVE,
                SlatifyController.SlatifyStatus.FULL -> getString(
                    R.string.notification_text_cap_bypass,
                    state.capLimit,
                )
                SlatifyController.SlatifyStatus.CHARGING -> getString(
                    R.string.notification_text_cap_charging,
                    state.capLimit,
                    state.batteryPercent,
                )
                SlatifyController.SlatifyStatus.NOT_CHARGING -> getString(
                    R.string.notification_text_cap_mode,
                    state.capLimit,
                )
            }
        } else {
            when (statusType) {
                SlatifyController.SlatifyStatus.FULL -> getString(
                    R.string.notification_text_full,
                    state.batteryPercent,
                    state.minLimit,
                    state.maxLimit,
                )
                SlatifyController.SlatifyStatus.CHARGING,
                SlatifyController.SlatifyStatus.BYPASS_ACTIVE -> getString(
                    R.string.notification_text_charging,
                    state.maxLimit,
                    state.batteryPercent,
                )
                SlatifyController.SlatifyStatus.NOT_CHARGING -> getString(
                    R.string.notification_text_paused,
                    state.batteryPercent,
                    state.minLimit,
                    state.maxLimit,
                )
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_slatify_tile)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        powerConnectedJob?.cancel()
        monitorJob?.cancel()
        serviceScope.cancel()
        if (receiverRegistered) {
            try {
                unregisterReceiver(batteryReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "slatify_monitor_channel"
        private const val NOTIFICATION_ID = 1001
        private const val POLL_INTERVAL_MS = 15_000L
        private const val POWER_CONNECTED_REAPPLY_DELAY_MS = 1_000L
    }
}
