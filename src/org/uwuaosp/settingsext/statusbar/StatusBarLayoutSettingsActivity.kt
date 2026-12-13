/*
 * Copyright (C) 2026 The AuroraAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.statusbar

import android.content.Context
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import org.prismengine.core.BaselineMd3eArchetype
import org.prismengine.core.NodeLabel
import org.prismengine.core.PrismCollection
import org.prismengine.core.PrismHost
import org.prismengine.core.PrismNode
import org.prismengine.core.PrismSection
import org.prismengine.core.PrismShell
import org.prismengine.runtime.PackSnapshot
import org.prismengine.runtime.PrismThemePublication
import org.prismengine.runtime.archetype
import org.uwuaosp.settingsext.SettingsExtTheme

private const val KEY_PAD_START = "statusbar_extra_padding_start"
private const val KEY_PAD_END = "statusbar_extra_padding_end"
private const val KEY_PAD_TOP = "statusbar_extra_padding_top"
private const val KEY_PRIVACY_DOT_PAD = "statusbar_privacy_dot_padding_dp"

class StatusBarLayoutSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                StatusBarLayoutSettingsScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private fun getSysInt(context: Context, key: String, def: Int): Int =
    Settings.System.getIntForUser(context.contentResolver, key, def, UserHandle.myUserId())

private fun putSysInt(context: Context, key: String, value: Int) {
    Settings.System.putIntForUser(context.contentResolver, key, value, UserHandle.myUserId())
}

@Composable
private fun StatusBarLayoutSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var padStart by remember { mutableFloatStateOf(getSysInt(context, KEY_PAD_START, 0).coerceIn(-12, 32).toFloat()) }
    var padEnd by remember { mutableFloatStateOf(getSysInt(context, KEY_PAD_END, 0).coerceIn(-12, 32).toFloat()) }
    var padTop by remember { mutableFloatStateOf(getSysInt(context, KEY_PAD_TOP, 0).coerceIn(-8, 24).toFloat()) }

    val initialPrivacy = remember { getSysInt(context, KEY_PRIVACY_DOT_PAD, -1) }
    var customPrivacyEnabled by remember { mutableStateOf(initialPrivacy >= 0) }
    var privacyPadDp by remember {
        mutableFloatStateOf((if (initialPrivacy >= 0) initialPrivacy else 0).coerceIn(0, 32).toFloat())
    }

    val collections = listOf(
        PrismCollection(
            "sb-padding",
            "状态栏边距调节",
            listOf(
                PrismNode.Slider(
                    label = NodeLabel("pad-start", "左侧边距偏移", "微调状态栏左侧图标与时钟起点距离（负值更靠边）"),
                    value = padStart,
                    range = -12f..32f,
                    onChange = { v ->
                        val dp = v.roundToInt()
                        padStart = dp.toFloat()
                        putSysInt(context, KEY_PAD_START, dp)
                    },
                    unit = " dp",
                    steps = 43,
                ),
                PrismNode.Slider(
                    label = NodeLabel("pad-end", "右侧边距偏移", "微调状态栏右侧电池与系统图标终点距离"),
                    value = padEnd,
                    range = -12f..32f,
                    onChange = { v ->
                        val dp = v.roundToInt()
                        padEnd = dp.toFloat()
                        putSysInt(context, KEY_PAD_END, dp)
                    },
                    unit = " dp",
                    steps = 43,
                ),
                PrismNode.Slider(
                    label = NodeLabel("pad-top", "顶部边距偏移", "微调状态栏内容纵向位置以适配屏幕圆角与挖孔"),
                    value = padTop,
                    range = -8f..24f,
                    onChange = { v ->
                        val dp = v.roundToInt()
                        padTop = dp.toFloat()
                        putSysInt(context, KEY_PAD_TOP, dp)
                    },
                    unit = " dp",
                    steps = 31,
                ),
            ),
        ),
        PrismCollection(
            "sb-privacy-dot",
            "隐私指示器占位",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel(
                        "privacy-custom",
                        "自定义隐私指示器占位",
                        "开启后可自由缩小或清零状态栏右侧为相机/麦克风绿点预留的空隙",
                    ),
                    checked = customPrivacyEnabled,
                    onChange = { enabled ->
                        customPrivacyEnabled = enabled
                        if (enabled) {
                            putSysInt(context, KEY_PRIVACY_DOT_PAD, privacyPadDp.roundToInt())
                        } else {
                            putSysInt(context, KEY_PRIVACY_DOT_PAD, -1)
                        }
                    },
                ),
                PrismNode.Slider(
                    label = NodeLabel(
                        "privacy-pad",
                        "隐私指示器占位宽度",
                        "设为 0 dp 可完全消除右侧留白（绿点触发时仍正常显示）",
                    ),
                    value = privacyPadDp,
                    range = 0f..32f,
                    onChange = { v ->
                        val dp = v.roundToInt()
                        privacyPadDp = dp.toFloat()
                        if (customPrivacyEnabled) {
                            putSysInt(context, KEY_PRIVACY_DOT_PAD, dp)
                        }
                    },
                    unit = " dp",
                    steps = 31,
                    enabled = customPrivacyEnabled,
                ),
            ),
        ),
        PrismCollection(
            "sb-reset",
            "重置",
            listOf(
                PrismNode.Action(
                    label = NodeLabel("reset-all", "恢复默认边距与占位", "重置左右上边距与隐私指示器占位为系统默认", icon = "↺"),
                    invoke = {
                        padStart = 0f
                        padEnd = 0f
                        padTop = 0f
                        customPrivacyEnabled = false
                        privacyPadDp = 0f
                        putSysInt(context, KEY_PAD_START, 0)
                        putSysInt(context, KEY_PAD_END, 0)
                        putSysInt(context, KEY_PAD_TOP, 0)
                        putSysInt(context, KEY_PRIVACY_DOT_PAD, -1)
                    },
                ),
            ),
        ),
    )

    PrismHost(
        shell = PrismShell(
            title = "状态栏边距与隐私占位",
            sections = listOf(PrismSection("sb-layout", "状态栏边距与隐私占位", "", collections)),
            selectedSection = "sb-layout",
            onSelectSection = {},
            commands = listOf(PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp)),
        ),
        archetype = archetype,
    )
}
