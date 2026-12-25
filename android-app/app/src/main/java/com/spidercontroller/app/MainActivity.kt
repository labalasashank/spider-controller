package com.spidercontroller.app

import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spidercontroller.app.state.ControllerViewModel
import com.spidercontroller.app.ui.screens.ConnectionScreen
import com.spidercontroller.app.ui.screens.ControllerScreen
import com.spidercontroller.app.ui.screens.SettingsDialog
import com.spidercontroller.app.ui.theme.SpiderControllerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep display awake during gameplay
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableImmersiveFullscreen()

        setContent {
            SpiderControllerTheme {
                val vm: ControllerViewModel = viewModel()
                val connection by vm.connection.collectAsState()
                val settings by vm.settings.collectAsState()
                val hapticPulse by vm.hapticPulse.collectAsState()
                val view = LocalView.current
                var showSettings by remember { mutableStateOf(false) }

                // Backup system haptic feedback for phones that prioritize View haptics
                LaunchedEffect(hapticPulse) {
                    if (hapticPulse > 0L && settings.vibrationEnabled) {
                        view.performHapticFeedback(
                            HapticFeedbackConstants.KEYBOARD_TAP,
                            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
                        )
                    }
                }

                // Show connection / disconnection notifications cleanly
                LaunchedEffect(connection.notificationId) {
                    val msg = connection.lastNotification
                    if (!msg.isNullOrBlank()) {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                        vm.clearNotification()
                    }
                }

                if (connection.showControllerScreen) {
                    ControllerScreen(
                        connection = connection,
                        settings = settings,
                        onLeftStick = vm::setLeftStick,
                        onRightStick = vm::setRightStick,
                        onButton = vm::setButton,
                        onTrigger = vm::setTrigger,
                        onDpad = vm::setDpad,
                        onReconnect = vm::reconnect,
                        onDisconnect = vm::disconnect,
                        onBackToConnection = vm::returnToConnectionScreen,
                        onOpenSettings = { showSettings = true }
                    )
                } else {
                    ConnectionScreen(
                        connection = connection,
                        onHostChange = vm::updateHost,
                        onPortChange = vm::updatePort,
                        onPinChange = vm::updatePin,
                        onConnectClick = vm::connectWithPin,
                        onOpenLayoutPreview = vm::openControllerPreview
                    )
                }

                if (showSettings) {
                    SettingsDialog(
                        settings = settings,
                        onUpdate = vm::updateSettings,
                        onTestVibration = vm::testVibration,
                        onDismiss = { showSettings = false }
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            enableImmersiveFullscreen()
        }
    }

    private fun enableImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
