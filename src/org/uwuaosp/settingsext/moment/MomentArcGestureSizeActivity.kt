/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.moment

import android.content.Context
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.android.internal.policy.MomentArcGestureConfig
import org.uwuaosp.compose.widget.preference.SettingsSection
import org.uwuaosp.compose.widget.scaffold.SettingsScaffold
import org.uwuaosp.compose.widget.ui.SettingsTopIntro
import org.uwuaosp.settingsext.R
import org.uwuaosp.settingsext.SettingsExtTheme
import kotlin.math.roundToInt

class MomentArcGestureSizeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        setContent {
            SettingsExtTheme {
                MomentArcGestureSizeScreen(lifecycle = lifecycle, onNavigateUp = ::finish)
            }
        }
    }
}

private data class TriggerSize(val width: Int, val height: Int, val custom: Boolean)

private fun readTriggerSize(context: Context) = TriggerSize(
    width = MomentSecureSettings.getArcGestureWidthDp(context),
    height = MomentSecureSettings.getArcGestureHeightDp(context),
    custom = MomentSecureSettings.hasCustomArcGestureSize(context),
)

@Composable
private fun MomentArcGestureSizeScreen(lifecycle: Lifecycle, onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var triggerSize by remember(context, configuration) {
        mutableStateOf(readTriggerSize(context))
    }
    val saveFailed = stringResource(R.string.moment_arc_gesture_size_save_failed)
    fun saved(success: Boolean) {
        triggerSize = readTriggerSize(context)
        if (!success) Toast.makeText(context, saveFailed, Toast.LENGTH_SHORT).show()
    }

    DisposableEffect(context, configuration, lifecycle) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                triggerSize = readTriggerSize(context)
            }
        }
        val resolver = context.contentResolver
        listOf(Settings.Secure.MOMENT_ARC_GESTURE_WIDTH, Settings.Secure.MOMENT_ARC_GESTURE_HEIGHT)
            .forEach { resolver.registerContentObserver(Settings.Secure.getUriFor(it), false, observer) }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) triggerSize = readTriggerSize(context)
        }
        lifecycle.addObserver(lifecycleObserver)
        onDispose {
            resolver.unregisterContentObserver(observer)
            lifecycle.removeObserver(lifecycleObserver)
        }
    }

    Box(Modifier.fillMaxSize()) {
        SettingsScaffold(
            title = stringResource(R.string.moment_arc_gesture_size_title),
            showBackButton = true,
            onNavigateUp = onNavigateUp,
        ) {
            SettingsTopIntro(
                text = stringResource(R.string.moment_arc_gesture_size_summary),
                modifier = Modifier.padding(bottom = 16.dp),
            )
            SettingsSection(title = stringResource(R.string.moment_arc_gesture_size_title)) {
                item {
                    TriggerSizeSlider(
                        title = stringResource(R.string.moment_arc_gesture_width),
                        value = triggerSize.width,
                        range = MomentArcGestureConfig.MIN_WIDTH_DP..MomentArcGestureConfig.MAX_WIDTH_DP,
                        onValueChange = { width ->
                            if (width != triggerSize.width) {
                                saved(MomentSecureSettings.setArcGestureWidthDp(context, width))
                            }
                        },
                    )
                }
                item {
                    TriggerSizeSlider(
                        title = stringResource(R.string.moment_arc_gesture_height),
                        value = triggerSize.height,
                        range = MomentArcGestureConfig.MIN_HEIGHT_DP..MomentArcGestureConfig.MAX_HEIGHT_DP,
                        onValueChange = { height ->
                            if (height != triggerSize.height) {
                                saved(MomentSecureSettings.setArcGestureHeightDp(context, height))
                            }
                        },
                    )
                }
            }
            Button(
                onClick = { saved(MomentSecureSettings.resetArcGestureSize(context)) },
                enabled = triggerSize.custom,
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                Text(stringResource(R.string.moment_arc_gesture_size_reset))
            }
        }
        TriggerAreaOverlay(triggerSize.width, triggerSize.height, Modifier.matchParentSize())
    }
}

@Composable
private fun TriggerSizeSlider(
    title: String,
    value: Int,
    range: IntRange,
    onValueChange: (Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

@Composable
private fun TriggerAreaOverlay(widthDp: Int, heightDp: Int, modifier: Modifier) {
    val description = stringResource(R.string.moment_arc_gesture_size_preview)
    val region = MaterialTheme.colorScheme.primary.copy(alpha = .35f)
    // Draw over the edge-to-edge window, outside the scaffold's content and inset padding.
    // No pointer handlers or gesture exclusions: the highlighted corners remain usable.
    Canvas(modifier.semantics { contentDescription = description }) {
        val width = widthDp.dp.toPx().coerceAtMost((size.width - 1f) / 2f).coerceAtLeast(0f)
        val height = heightDp.dp.toPx().coerceAtMost(size.height / 4f)
        drawRect(region, Offset(0f, size.height - height), Size(width, height))
        drawRect(region, Offset(size.width - width, size.height - height), Size(width, height))
    }
}
