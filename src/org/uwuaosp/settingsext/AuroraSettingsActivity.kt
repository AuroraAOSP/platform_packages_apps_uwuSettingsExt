/*
 * Copyright (C) 2026 The AuroraAOSP Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.uwuaosp.settingsext

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.uwuaosp.compose.widget.preference.PreferenceRow
import org.uwuaosp.compose.widget.preference.SettingsSection
import org.uwuaosp.compose.widget.scaffold.SettingsScaffold
import org.uwuaosp.settingsext.aod.AodWallpaperSettingsActivity
import org.uwuaosp.settingsext.attestation.AuroraSpoofHubActivity
import org.uwuaosp.settingsext.depthwallpaper.DepthWallpaperActivity
import org.uwuaosp.settingsext.lockscreen.LockscreenEditorActivity
import org.uwuaosp.settingsext.powermenu.PowerMenuSettingsActivity
import org.uwuaosp.settingsext.statusbar.BatteryBarSettingsActivity
import org.uwuaosp.settingsext.statusbar.CutoutRingSettingsActivity
import org.uwuaosp.settingsext.statusbar.DynamicBarSettingsActivity
import org.uwuaosp.settingsext.statusbar.StatusBarLayoutSettingsActivity
import org.uwuaosp.settingsext.util.SettingsHomepageIcon
import org.uwuaosp.settingsext.pixelmotion.PixelMotionStudioActivity
import org.uwuaosp.settingsext.volumepanel.VolumePanelSettingsActivity
import org.uwuaosp.settingsext.weather.LockscreenWeatherSettingsActivity

class AuroraSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                AuroraSettingsHomeScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private const val PRISM_STUDIO_PACKAGE = "org.prismengine.studio"
private const val PRISM_STUDIO_ACTIVITY = "org.prismengine.studio.StudioActivity"
private const val SYSTEMUI_PACKAGE = "com.android.systemui"
private const val KEYGUARD_WIDGETS_CONFIG = "lockscreen_widgets_config"
private const val KEYGUARD_WIDGET_CONFIG_ACTIVITY =
    "com.android.systemui.lockscreen.KeyguardWidgetConfigActivity"
private const val LOCK_CLOCK_PICKER_ACTIVITY =
    "com.android.systemui.clocks.PrismClockPickerActivity"

@Composable
private fun AuroraSettingsHomeScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    var keyguardWidgetCount by remember { mutableStateOf(readKeyguardWidgetCount(context)) }
    val keyguardWidgetConfig = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            keyguardWidgetCount = readKeyguardWidgetCount(context)
        }
    }

    SettingsScaffold(
        title = stringResource(R.string.aurora_settings_title),
        showBackButton = true,
        onNavigateUp = onNavigateUp,
    ) {
        SettingsSection(title = stringResource(R.string.aurora_settings_category_prism)) {
            item {
                PreferenceRow(
                    title = stringResource(R.string.settings_ext_prism_studio_title),
                    summary = stringResource(R.string.settings_ext_prism_studio_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent().setComponent(
                                    ComponentName(PRISM_STUDIO_PACKAGE, PRISM_STUDIO_ACTIVITY),
                                ),
                            )
                        }
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsSection(title = stringResource(R.string.aurora_settings_category_lockscreen)) {
            item {
                PreferenceRow(
                    title = stringResource(R.string.aurora_lockscreen_editor_title),
                    summary = stringResource(R.string.aurora_lockscreen_editor_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        val galleryIntent = Intent("com.android.wallpaper.action.LOCK_SCREENS")
                            .setPackage("com.android.wallpaper")
                        if (galleryIntent.resolveActivity(context.packageManager) != null) {
                            context.startActivity(galleryIntent)
                        } else {
                            context.startActivity(
                                Intent(context, LockscreenEditorActivity::class.java),
                            )
                        }
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.settings_ext_lock_clock_style_title),
                    summary = stringResource(R.string.settings_ext_lock_clock_style_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent().setComponent(
                                    ComponentName(SYSTEMUI_PACKAGE, LOCK_CLOCK_PICKER_ACTIVITY),
                                ),
                            )
                        }
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.settings_ext_keyguard_widgets_title),
                    summary = if (keyguardWidgetCount == 0) {
                        stringResource(R.string.settings_ext_keyguard_widgets_summary)
                    } else {
                        stringResource(R.string.settings_ext_keyguard_widgets_count, keyguardWidgetCount)
                    },
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        keyguardWidgetConfig.launch(
                            Intent().setComponent(
                                ComponentName(SYSTEMUI_PACKAGE, KEYGUARD_WIDGET_CONFIG_ACTIVITY),
                            ),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.settings_ext_weather_entry_title),
                    summary = stringResource(R.string.settings_ext_weather_entry_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, LockscreenWeatherSettingsActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.depth_wallpaper_entry_title),
                    summary = stringResource(R.string.depth_wallpaper_entry_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, DepthWallpaperActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.aod_wallpaper_entry_title),
                    summary = stringResource(R.string.aod_wallpaper_entry_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, AodWallpaperSettingsActivity::class.java),
                        )
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsSection(title = stringResource(R.string.aurora_settings_category_controls)) {
            item {
                PreferenceRow(
                    title = stringResource(R.string.aurora_pixel_motion_title),
                    summary = stringResource(R.string.aurora_pixel_motion_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, PixelMotionStudioActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.aurora_volume_panel_title),
                    summary = stringResource(R.string.aurora_volume_panel_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, VolumePanelSettingsActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.aurora_power_menu_title),
                    summary = stringResource(R.string.aurora_power_menu_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, PowerMenuSettingsActivity::class.java),
                        )
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsSection(title = "状态栏与灵动交互") {
            item {
                PreferenceRow(
                    title = "状态栏边距与隐私占位",
                    summary = "自由调节状态栏左/右/上边距与隐私指示器预留空隙",
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, StatusBarLayoutSettingsActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = "顶部电量指示条",
                    summary = "状态栏顶部实时电量进度条、渐变配色与 Prism 主题联动",
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, BatteryBarSettingsActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = "镜头环 (Cutout Ring)",
                    summary = "环绕挖孔的下载、电量、充电脉冲与音乐进度光环，支持 Prism 联动",
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, CutoutRingSettingsActivity::class.java),
                        )
                    },
                )
            }
            item {
                PreferenceRow(
                    title = "动态栏 (Dynamic Bar)",
                    summary = "状态栏与锁屏灵动胶囊、实时歌词与 Prism 液态玻璃交互卡片",
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, DynamicBarSettingsActivity::class.java),
                        )
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        SettingsSection(title = stringResource(R.string.aurora_settings_category_privacy)) {
            item {
                PreferenceRow(
                    title = stringResource(R.string.aurora_spoof_hub_title),
                    summary = stringResource(R.string.aurora_spoof_hub_summary),
                    iconContent = {
                        SettingsHomepageIcon(iconRes = R.drawable.ic_spoofing)
                    },
                    onClick = {
                        context.startActivity(
                            Intent(context, AuroraSpoofHubActivity::class.java),
                        )
                    },
                )
            }
        }
    }
}

private fun readKeyguardWidgetCount(context: Context): Int {
    val raw = runCatching {
        Settings.System.getStringForUser(
            context.contentResolver,
            KEYGUARD_WIDGETS_CONFIG,
            UserHandle.myUserId(),
        )
    }.getOrNull().orEmpty()
    return runCatching { JSONArray(raw.ifBlank { "[]" }).length() }.getOrDefault(0)
}
