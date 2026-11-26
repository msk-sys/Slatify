package com.msksys.slatify

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SlatifyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        SlatifyController.ensureInitialized(context)
        val isActive = SlatifyController.isActiveSync(context)
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId, isActive)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE_WIDGET) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val result = SlatifyController.toggleFromExternal(context.applicationContext)
                    if (result is ToggleResult.RootDenied) {
                        CoroutineScope(Dispatchers.Main).launch {
                            Toast.makeText(
                                context.applicationContext,
                                context.getString(R.string.root_required_toast),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    updateAllWidgets(context.applicationContext)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_WIDGET = "com.msksys.slatify.ACTION_TOGGLE_WIDGET"

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val componentName = ComponentName(appContext, SlatifyWidgetProvider::class.java)
            val widgetIds = manager.getAppWidgetIds(componentName)
            if (widgetIds.isEmpty()) return

            val isActive = SlatifyController.isActiveSync(appContext)
            widgetIds.forEach { id ->
                updateSingleWidget(appContext, manager, id, isActive)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            isActive: Boolean,
        ) {
            val toggleIntent = Intent(context, SlatifyWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_WIDGET
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val contentColor = context.getColor(
                if (isActive) R.color.widget_content_on else R.color.widget_content_off,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_slatify).apply {
                setInt(
                    R.id.widget_root,
                    "setBackgroundResource",
                    if (isActive) R.drawable.widget_bg_on else R.drawable.widget_bg_off,
                )
                setTextColor(R.id.widget_title, contentColor)
                setTextColor(R.id.widget_label, contentColor)
                setInt(R.id.widget_icon, "setColorFilter", contentColor)
                setTextViewText(
                    R.id.widget_label,
                    context.getString(if (isActive) R.string.power_toggle_on else R.string.power_toggle_off),
                )
                setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            }

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
