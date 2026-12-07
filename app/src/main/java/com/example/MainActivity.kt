package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.SlatifyTheme
import com.msksys.slatify.SlatifyViewModel
import com.msksys.slatify.ui.SlatifyScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            SlatifyTheme {
                val viewModel: SlatifyViewModel = viewModel()
                val state by viewModel.state.collectAsStateWithLifecycle()

                SlatifyScreen(
                    state = state,
                    onTogglePower = viewModel::toggleSlatify,
                    onRetryRoot = viewModel::checkRootAccess,
                    onOpenSettings = viewModel::refreshCapSupportIfNeeded,
                    onSlateRangeChange = viewModel::updateSlateRange,
                    onSlateRangeCommit = viewModel::commitSlateRange,
                    onCapModeToggle = viewModel::setCapModeEnabled,
                    onCapLimitChange = viewModel::updateCapLimit,
                    onCapLimitCommit = viewModel::commitCapLimit,
                )
            }
        }
    }
}
