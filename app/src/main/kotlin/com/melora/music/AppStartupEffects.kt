/**
 * Melora Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.melora.music

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import com.melora.music.R
import com.melora.music.constants.EnableHighRefreshRateKey
import com.melora.music.constants.Force90HzFixedKey
import com.melora.music.playback.PlayerConnection
import com.melora.music.utils.rememberPreference

/** One-shot app effects: update check, refresh-rate request, and the owner-room toast. */
@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalFoundationApi::class,
)
@Composable
fun AppStartupEffects(activity: android.app.Activity, playerConnection: PlayerConnection?) {
    val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
    val force90HzFixed by rememberPreference(Force90HzFixedKey, defaultValue = false)

    LaunchedEffect(enableHighRefreshRate, force90HzFixed) {
        val window = activity.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val layoutParams = window.attributes
            val modes = window.windowManager.defaultDisplay.supportedModes
            val currentMode = window.windowManager.defaultDisplay.mode
            val sameResModes = modes.filter {
                it.physicalWidth == currentMode.physicalWidth &&
                    it.physicalHeight == currentMode.physicalHeight
            }
            if (force90HzFixed) {
                val mode90 = sameResModes.firstOrNull { it.refreshRate in 88f..92f }
                    ?: modes.firstOrNull { it.refreshRate in 88f..92f }
                layoutParams.preferredDisplayModeId = mode90?.modeId ?: 0
                layoutParams.preferredRefreshRate = mode90?.refreshRate ?: 90f
            } else if (enableHighRefreshRate) {
                // Zero means no preference. Choose the fastest mode at the current
                // resolution so refresh rate changes do not reflow the UI.
                val fastest = sameResModes.maxByOrNull { it.refreshRate }
                layoutParams.preferredDisplayModeId = fastest?.modeId ?: 0
                layoutParams.preferredRefreshRate = 0f
            } else {
                val mode60 = modes.firstOrNull { kotlin.math.abs(it.refreshRate - 60f) < 1f }
                    ?: modes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }

                if (mode60 != null) {
                    layoutParams.preferredDisplayModeId = mode60.modeId
                }
                layoutParams.preferredRefreshRate = 60f
            }
            window.attributes = layoutParams
        } else {
            val params = window.attributes
            params.preferredRefreshRate = when {
                force90HzFixed -> 90f
                enableHighRefreshRate -> {
                    // Zero means no preference, so request the fastest supported rate.
                    @Suppress("DEPRECATION")
                    window.windowManager.defaultDisplay.supportedRefreshRates
                        .maxOrNull()
                        ?: 0f
                }
                else -> 60f
            }
            window.attributes = params
        }
    }

    LaunchedEffect(playerConnection) {
        val connection = playerConnection ?: return@LaunchedEffect
        connection.playbackBlockedByRoom.collect { blocked ->
            if (!blocked) return@collect
            Toast.makeText(
                activity,
                activity.getString(R.string.listen_together_host_controls),
                Toast.LENGTH_SHORT,
            ).show()
            connection.playbackBlockedByRoom.value = false
        }
    }
}
