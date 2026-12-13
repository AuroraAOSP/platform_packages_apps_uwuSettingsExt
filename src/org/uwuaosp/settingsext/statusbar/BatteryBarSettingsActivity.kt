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
import androidx.compose.runtime.mutableIntStateOf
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

private const val KEY_BB_ENABLED = "statusbar_battery_bar"
private const val KEY_BB_THICKNESS = "statusbar_battery_bar_thickness"
private const val KEY_BB_STYLE = "statusbar_battery_bar_style"
private const val KEY_BB_BLEND = "statusbar_battery_bar_blend_color"
private const val KEY_BB_BLEND_REV = "statusbar_battery_bar_blend_color_reverse"
private const val KEY_BB_COLOR = "statusbar_battery_bar_color"
private const val KEY_BB_LOW_WARN = "statusbar_battery_bar_battery_low_color_warning"
private const val KEY_BB_ANIMATE = "statusbar_battery_bar_animate"
private const val KEY_BB_ENABLE_CHARGING = "statusbar_battery_bar_enable_charging_color"
private const val KEY_BB_CHARGING_COLOR = "statusbar_battery_bar_charging_color"
private const val KEY_BB_USE_GRADIENT = "statusbar_battery_bar_use_gradient_color"
private const val KEY_BB_LOW_COLOR = "statusbar_battery_bar_low_color"
private const val KEY_BB_HIGH_COLOR = "statusbar_battery_bar_high_color"
private const val KEY_BB_PRISM_SYNC = "statusbar_battery_bar_prism_sync"

private val COLOR_PRESETS = listOf(
    "翡翠绿" to 0xff76c124.toInt(),
    "极光蓝" to 0xff2196f3.toInt(),
    "电光青" to 0xff00bcd4.toInt(),
    "暖阳金" to 0xffffc90f.toInt(),
    "烈焰橙" to 0xffff4400.toInt(),
    "警示红" to 0xfff90028.toInt(),
    "星云紫" to 0xff9c27b0.toInt(),
    "纯净白" to 0xffffffff.toInt(),
)

class BatteryBarSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                BatteryBarSettingsScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private fun getBbInt(context: Context, key: String, def: Int): Int =
    Settings.System.getIntForUser(context.contentResolver, key, def, UserHandle.myUserId())

private fun putBbInt(context: Context, key: String, value: Int) {
    Settings.System.putIntForUser(context.contentResolver, key, value, UserHandle.myUserId())
}

private fun presetIndex(color: Int, fallback: Int): Int =
    COLOR_PRESETS.indexOfFirst { it.second == color }.takeIf { it >= 0 } ?: fallback

@Composable
private fun BatteryBarSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var enabled by remember { mutableStateOf(getBbInt(context, KEY_BB_ENABLED, 0) != 0) }
    var prismSync by remember { mutableStateOf(getBbInt(context, KEY_BB_PRISM_SYNC, 1) != 0) }
    var thickness by remember { mutableFloatStateOf(getBbInt(context, KEY_BB_THICKNESS, 2).coerceIn(1, 6).toFloat()) }
    var styleIdx by remember { mutableIntStateOf(getBbInt(context, KEY_BB_STYLE, 0).coerceIn(0, 2)) }
    var blendColor by remember { mutableStateOf(getBbInt(context, KEY_BB_BLEND, 1) != 0) }
    var blendReverse by remember { mutableStateOf(getBbInt(context, KEY_BB_BLEND_REV, 0) != 0) }
    var useGradient by remember { mutableStateOf(getBbInt(context, KEY_BB_USE_GRADIENT, 0) != 0) }
    var animate by remember { mutableStateOf(getBbInt(context, KEY_BB_ANIMATE, 1) != 0) }
    var enableChargingColor by remember { mutableStateOf(getBbInt(context, KEY_BB_ENABLE_CHARGING, 1) != 0) }

    var barColorIdx by remember { mutableIntStateOf(presetIndex(getBbInt(context, KEY_BB_COLOR, 0xff76c124.toInt()), 0)) }
    var chargingColorIdx by remember { mutableIntStateOf(presetIndex(getBbInt(context, KEY_BB_CHARGING_COLOR, 0xffffc90f.toInt()), 3)) }
    var lowWarnIdx by remember { mutableIntStateOf(presetIndex(getBbInt(context, KEY_BB_LOW_WARN, 0xfff90028.toInt()), 5)) }
    var gradLowIdx by remember { mutableIntStateOf(presetIndex(getBbInt(context, KEY_BB_LOW_COLOR, 0xffff4400.toInt()), 4)) }
    var gradHighIdx by remember { mutableIntStateOf(presetIndex(getBbInt(context, KEY_BB_HIGH_COLOR, 0xff76c124.toInt()), 0)) }

    val colorNames = COLOR_PRESETS.map { it.first }

    val collections = listOf(
        PrismCollection(
            "bb-main",
            "顶部电量指示条",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("bb-on", "启用顶部电量指示条", "在状态栏最顶部渲染实时电量进度条"),
                    checked = enabled,
                    onChange = { v ->
                        enabled = v
                        putBbInt(context, KEY_BB_ENABLED, if (v) 1 else 0)
                    },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("bb-prism", "联动 Prism 引擎主题", "允许当前 Prism 主题包与 Prism Studio 覆盖电量条样式与配色"),
                    checked = prismSync,
                    onChange = { v ->
                        prismSync = v
                        putBbInt(context, KEY_BB_PRISM_SYNC, if (v) 1 else 0)
                    },
                ),
                PrismNode.Slider(
                    label = NodeLabel("bb-thickness", "指示条粗细", "顶部电量条高度"),
                    value = thickness,
                    range = 1f..6f,
                    onChange = { v ->
                        val dp = v.roundToInt()
                        thickness = dp.toFloat()
                        putBbInt(context, KEY_BB_THICKNESS, dp)
                    },
                    unit = " dp",
                    steps = 4,
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-style", "对齐样式"),
                    options = listOf("常规左对齐", "居中对称展开", "反向右对齐"),
                    selected = styleIdx,
                    onSelect = { idx ->
                        styleIdx = idx
                        putBbInt(context, KEY_BB_STYLE, idx)
                    },
                    enabled = enabled,
                ),
            ),
        ),
        PrismCollection(
            "bb-color",
            "配色与充电动画",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("bb-blend", "按电量平滑混色", "随电量百分比在低电量色与常规色间动态过渡"),
                    checked = blendColor,
                    onChange = { v ->
                        blendColor = v
                        putBbInt(context, KEY_BB_BLEND, if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("bb-blend-rev", "反转混色色谱", "按彩虹色相环方向平滑变化"),
                    checked = blendReverse,
                    onChange = { v ->
                        blendReverse = v
                        putBbInt(context, KEY_BB_BLEND_REV, if (v) 1 else 0)
                    },
                    enabled = enabled && blendColor,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("bb-grad", "水平线性渐变", "为电量条启用双色渐变渲染"),
                    checked = useGradient,
                    onChange = { v ->
                        useGradient = v
                        putBbInt(context, KEY_BB_USE_GRADIENT, if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-color-main", "常规电量颜色"),
                    options = colorNames,
                    selected = barColorIdx,
                    onSelect = { idx ->
                        barColorIdx = idx
                        putBbInt(context, KEY_BB_COLOR, COLOR_PRESETS[idx].second)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-color-low", "低电量警告颜色"),
                    options = colorNames,
                    selected = lowWarnIdx,
                    onSelect = { idx ->
                        lowWarnIdx = idx
                        putBbInt(context, KEY_BB_LOW_WARN, COLOR_PRESETS[idx].second)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-grad-low", "渐变起始色"),
                    options = colorNames,
                    selected = gradLowIdx,
                    onSelect = { idx ->
                        gradLowIdx = idx
                        putBbInt(context, KEY_BB_LOW_COLOR, COLOR_PRESETS[idx].second)
                    },
                    enabled = enabled && useGradient,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-grad-high", "渐变终止色"),
                    options = colorNames,
                    selected = gradHighIdx,
                    onSelect = { idx ->
                        gradHighIdx = idx
                        putBbInt(context, KEY_BB_HIGH_COLOR, COLOR_PRESETS[idx].second)
                    },
                    enabled = enabled && useGradient,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("bb-anim", "充电流光动画", "充电时沿电量条播放流动光点"),
                    checked = animate,
                    onChange = { v ->
                        animate = v
                        putBbInt(context, KEY_BB_ANIMATE, if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("bb-chg-en", "使用独立充电颜色"),
                    checked = enableChargingColor,
                    onChange = { v ->
                        enableChargingColor = v
                        putBbInt(context, KEY_BB_ENABLE_CHARGING, if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("bb-chg-color", "充电状态颜色"),
                    options = colorNames,
                    selected = chargingColorIdx,
                    onSelect = { idx ->
                        chargingColorIdx = idx
                        putBbInt(context, KEY_BB_CHARGING_COLOR, COLOR_PRESETS[idx].second)
                    },
                    enabled = enabled && enableChargingColor,
                ),
            ),
        ),
    )

    PrismHost(
        shell = PrismShell(
            title = "顶部电量指示条",
            sections = listOf(PrismSection("battery-bar", "顶部电量指示条", "", collections)),
            selectedSection = "battery-bar",
            onSelectSection = {},
            commands = listOf(PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp)),
        ),
        archetype = archetype,
    )
}
