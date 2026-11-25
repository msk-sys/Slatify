package com.msksys.slatify

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class SlatifyTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        SlatifyController.ensureInitialized(applicationContext)
        SlatifyController.refreshBatterySnapshot(applicationContext)
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()
        val appContext = applicationContext
        tileScope.launch {
            when (SlatifyController.toggleFromExternal(appContext)) {
                is ToggleResult.RootDenied -> {
                    Toast.makeText(
                        appContext,
                        appContext.getString(R.string.root_required_toast),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                is ToggleResult.Success -> Unit
            }
            updateTileAppearance()
        }
    }

    private fun updateTileAppearance() {
        val tile = qsTile ?: return
        val state = SlatifyController.state.value
        tile.icon = Icon.createWithResource(this, R.drawable.ic_slatify_tile)
        tile.label = getString(R.string.app_name)
        tile.state = if (state.isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(
                if (state.isActive) R.string.power_toggle_on else R.string.power_toggle_off,
            )
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }
}
