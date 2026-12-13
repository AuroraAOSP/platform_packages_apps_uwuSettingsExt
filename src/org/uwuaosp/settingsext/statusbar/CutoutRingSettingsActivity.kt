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

private val RING_COLORS = listOf(
    "极光蓝" to 0xFF2196F3.toInt(),
    "星云紫" to 0xFF9C27B0.toInt(),
    "翡翠绿" to 0xFF4CAF50.toInt(),
    "电光青" to 0xFF00BCD4.toInt(),
    "琥珀金" to 0xFFFFC107.toInt(),
    "珊瑚红" to 0xFFF44336.toInt(),
    "纯净白" to 0xFFFFFFFF.toInt(),
)

class CutoutRingSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                CutoutRingSettingsScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private fun getCrInt(context: Context, key: String, def: Int): Int =
    Settings.Secure.getIntForUser(context.contentResolver, key, def, UserHandle.myUserId())

private fun putCrInt(context: Context, key: String, value: Int) {
    Settings.Secure.putIntForUser(context.contentResolver, key, value, UserHandle.myUserId())
}

@Composable
private fun CutoutRingSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var enabled by remember { mutableStateOf(getCrInt(context, "cutout_progress_enabled", 0) != 0) }
    var prismSync by remember { mutableStateOf(getCrInt(context, "cutout_progress_prism_sync", 1) != 0) }
    var colorMode by remember { mutableIntStateOf(getCrInt(context, "cutout_progress_ring_color_mode", 0).coerceIn(0, 2)) }
    var ringColorIdx by remember {
        val raw = getCrInt(context, "cutout_progress_ring_color", 0xFF2196F3.toInt())
        mutableIntStateOf(RING_COLORS.indexOfFirst { it.second == raw }.takeIf { it >= 0 } ?: 0)
    }
    var opacity by remember { mutableFloatStateOf(getCrInt(context, "cutout_progress_opacity", 90).coerceIn(0, 100).toFloat()) }
    var strokeDp by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_stroke_width_dp10", 20) / 10f).coerceIn(0.5f, 8f)) }
    var ringGap by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_ring_gap_x1000", 1000) / 1000f).coerceIn(0.8f, 2.0f)) }
    var clockwise by remember { mutableStateOf(getCrInt(context, "cutout_progress_clockwise", 1) != 0) }

    var batteryRing by remember { mutableStateOf(getCrInt(context, "cutout_progress_battery_indicator_enabled", 0) != 0) }
    var chargingRing by remember { mutableStateOf(getCrInt(context, "cutout_progress_charging_ring_enabled", 1) != 0) }
    var chargingPulse by remember { mutableStateOf(getCrInt(context, "cutout_progress_charging_pulse_enabled", 1) != 0) }

    var musicRing by remember { mutableStateOf(getCrInt(context, "cutout_progress_music_enabled", 0) != 0) }
    var musicColorMode by remember { mutableIntStateOf(getCrInt(context, "cutout_progress_music_color_mode", 0).coerceIn(0, 2)) }
    var musicOpacity by remember { mutableFloatStateOf(getCrInt(context, "cutout_progress_music_opacity", 85).coerceIn(0, 100).toFloat()) }
    var musicAod by remember { mutableStateOf(getCrInt(context, "cutout_progress_music_aod", 0) != 0) }

    var bgRing by remember { mutableStateOf(getCrInt(context, "cutout_progress_bg_ring_enabled", 1) != 0) }
    var bgOpacity by remember { mutableFloatStateOf(getCrInt(context, "cutout_progress_bg_ring_opacity", 30).coerceIn(0, 100).toFloat()) }
    var glowEnabled by remember { mutableStateOf(getCrInt(context, "cutout_progress_glow_enabled", 0) != 0) }
    var glowRadius by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_glow_radius_dp10", 40) / 10f).coerceIn(1f, 15f)) }
    var countBadge by remember { mutableStateOf(getCrInt(context, "cutout_progress_show_count_badge", 0) != 0) }
    var percentOverlay by remember { mutableStateOf(getCrInt(context, "cutout_progress_percent_enabled", 0) != 0) }

    var offsetX by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_ring_offset_x_dp10", 0) / 10f).coerceIn(-30f, 30f)) }
    var offsetY by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_ring_offset_y_dp10", 0) / 10f).coerceIn(-30f, 30f)) }
    var scaleX by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_ring_scale_x_x1000", 1000) / 1000f).coerceIn(0.5f, 1.5f)) }
    var scaleY by remember { mutableFloatStateOf((getCrInt(context, "cutout_progress_ring_scale_y_x1000", 1000) / 1000f).coerceIn(0.5f, 1.5f)) }

    val collections = listOf(
        PrismCollection(
            "cr-main",
            "镜头环总控",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("cr-on", "启用镜头环 (Cutout Ring)", "环绕前置摄像头挖孔显示下载、充电、电量与音乐进度环"),
                    checked = enabled,
                    onChange = { v ->
                        enabled = v
                        putCrInt(context, "cutout_progress_enabled", if (v) 1 else 0)
                    },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-prism", "联动 Prism 引擎主题", "允许当前 Prism 主题与 Prism Studio 实时覆盖光环外观"),
                    checked = prismSync,
                    onChange = { v ->
                        prismSync = v
                        putCrInt(context, "cutout_progress_prism_sync", if (v) 1 else 0)
                    },
                ),
                PrismNode.Choice(
                    label = NodeLabel("cr-color-mode", "主环配色模式"),
                    options = listOf("跟随系统强调色", "彩虹渐变", "自定义预设色"),
                    selected = colorMode,
                    onSelect = { idx ->
                        colorMode = idx
                        putCrInt(context, "cutout_progress_ring_color_mode", idx)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("cr-color-custom", "自定义主环颜色"),
                    options = RING_COLORS.map { it.first },
                    selected = ringColorIdx,
                    onSelect = { idx ->
                        ringColorIdx = idx
                        putCrInt(context, "cutout_progress_ring_color", RING_COLORS[idx].second)
                    },
                    enabled = enabled && colorMode == 2,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-opacity", "主环不透明度"),
                    value = opacity,
                    range = 10f..100f,
                    onChange = { v ->
                        opacity = v.roundToInt().toFloat()
                        putCrInt(context, "cutout_progress_opacity", v.roundToInt())
                    },
                    unit = "%",
                    steps = 17,
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-stroke", "环线宽度"),
                    value = strokeDp,
                    range = 0.5f..8.0f,
                    onChange = { v ->
                        val snapped = (v * 2f).roundToInt() / 2f
                        strokeDp = snapped
                        putCrInt(context, "cutout_progress_stroke_width_dp10", (snapped * 10f).roundToInt())
                    },
                    unit = " dp",
                    steps = 14,
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-gap", "光环距挖孔间隙倍率"),
                    value = ringGap,
                    range = 0.8f..2.0f,
                    onChange = { v ->
                        val snapped = (v * 20f).roundToInt() / 20f
                        ringGap = snapped
                        putCrInt(context, "cutout_progress_ring_gap_x1000", (snapped * 1000f).roundToInt())
                    },
                    unit = "x",
                    steps = 23,
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-cw", "顺时针增长进度"),
                    checked = clockwise,
                    onChange = { v ->
                        clockwise = v
                        putCrInt(context, "cutout_progress_clockwise", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
            ),
        ),
        PrismCollection(
            "cr-modes",
            "电量、充电与音乐环",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("cr-bat", "常驻电量环", "无下载任务时持续环绕挖孔显示剩余电量"),
                    checked = batteryRing,
                    onChange = { v ->
                        batteryRing = v
                        putCrInt(context, "cutout_progress_battery_indicator_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-chg", "充电进度环", "插入充电器时自动点亮充电光环"),
                    checked = chargingRing,
                    onChange = { v ->
                        chargingRing = v
                        putCrInt(context, "cutout_progress_charging_ring_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-chg-pulse", "充电呼吸脉冲", "充电期间叠加柔和呼吸光效"),
                    checked = chargingPulse,
                    onChange = { v ->
                        chargingPulse = v
                        putCrInt(context, "cutout_progress_charging_pulse_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled && chargingRing,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-music", "音乐播放进度环", "媒体播放时环绕挖孔展示歌曲实时进度"),
                    checked = musicRing,
                    onChange = { v ->
                        musicRing = v
                        putCrInt(context, "cutout_progress_music_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("cr-music-cm", "音乐环配色来源"),
                    options = listOf("自动提取专辑封面主色", "跟随系统强调色", "自定义颜色"),
                    selected = musicColorMode,
                    onSelect = { idx ->
                        musicColorMode = idx
                        putCrInt(context, "cutout_progress_music_color_mode", idx)
                    },
                    enabled = enabled && musicRing,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-music-op", "音乐环不透明度"),
                    value = musicOpacity,
                    range = 10f..100f,
                    onChange = { v ->
                        musicOpacity = v.roundToInt().toFloat()
                        putCrInt(context, "cutout_progress_music_opacity", v.roundToInt())
                    },
                    unit = "%",
                    steps = 17,
                    enabled = enabled && musicRing,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-music-aod", "息屏显示 (AOD) 保留音乐环"),
                    checked = musicAod,
                    onChange = { v ->
                        musicAod = v
                        putCrInt(context, "cutout_progress_music_aod", if (v) 1 else 0)
                    },
                    enabled = enabled && musicRing,
                ),
            ),
        ),
        PrismCollection(
            "cr-fx",
            "光效、徽章与几何校准",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("cr-bg", "显示背景轨道环"),
                    checked = bgRing,
                    onChange = { v ->
                        bgRing = v
                        putCrInt(context, "cutout_progress_bg_ring_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-bg-op", "背景轨道不透明度"),
                    value = bgOpacity,
                    range = 0f..100f,
                    onChange = { v ->
                        bgOpacity = v.roundToInt().toFloat()
                        putCrInt(context, "cutout_progress_bg_ring_opacity", v.roundToInt())
                    },
                    unit = "%",
                    steps = 19,
                    enabled = enabled && bgRing,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-glow", "外发光光晕", "为光环边缘添加柔和辉光"),
                    checked = glowEnabled,
                    onChange = { v ->
                        glowEnabled = v
                        putCrInt(context, "cutout_progress_glow_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-glow-r", "光晕扩散半径"),
                    value = glowRadius,
                    range = 1f..15f,
                    onChange = { v ->
                        val snapped = (v * 2f).roundToInt() / 2f
                        glowRadius = snapped
                        putCrInt(context, "cutout_progress_glow_radius_dp10", (snapped * 10f).roundToInt())
                    },
                    unit = " dp",
                    steps = 27,
                    enabled = enabled && glowEnabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-badge", "多任务计数徽章"),
                    checked = countBadge,
                    onChange = { v ->
                        countBadge = v
                        putCrInt(context, "cutout_progress_show_count_badge", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cr-pct", "显示百分比文字"),
                    checked = percentOverlay,
                    onChange = { v ->
                        percentOverlay = v
                        putCrInt(context, "cutout_progress_percent_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-ox", "水平位置微调 (X)"),
                    value = offsetX,
                    range = -30f..30f,
                    onChange = { v ->
                        val snapped = (v * 2f).roundToInt() / 2f
                        offsetX = snapped
                        putCrInt(context, "cutout_progress_ring_offset_x_dp10", (snapped * 10f).roundToInt())
                    },
                    unit = " dp",
                    steps = 59,
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-oy", "垂直位置微调 (Y)"),
                    value = offsetY,
                    range = -30f..30f,
                    onChange = { v ->
                        val snapped = (v * 2f).roundToInt() / 2f
                        offsetY = snapped
                        putCrInt(context, "cutout_progress_ring_offset_y_dp10", (snapped * 10f).roundToInt())
                    },
                    unit = " dp",
                    steps = 59,
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-sx", "水平缩放 (Scale X)"),
                    value = scaleX,
                    range = 0.5f..1.5f,
                    onChange = { v ->
                        val snapped = (v * 20f).roundToInt() / 20f
                        scaleX = snapped
                        putCrInt(context, "cutout_progress_ring_scale_x_x1000", (snapped * 1000f).roundToInt())
                    },
                    unit = "x",
                    steps = 19,
                    enabled = enabled,
                ),
                PrismNode.Slider(
                    label = NodeLabel("cr-sy", "垂直缩放 (Scale Y)"),
                    value = scaleY,
                    range = 0.5f..1.5f,
                    onChange = { v ->
                        val snapped = (v * 20f).roundToInt() / 20f
                        scaleY = snapped
                        putCrInt(context, "cutout_progress_ring_scale_y_x1000", (snapped * 1000f).roundToInt())
                    },
                    unit = "x",
                    steps = 19,
                    enabled = enabled,
                ),
                PrismNode.Action(
                    label = NodeLabel("cr-reset-geo", "重置位置与缩放校准", icon = "↺"),
                    invoke = {
                        offsetX = 0f; offsetY = 0f; scaleX = 1f; scaleY = 1f
                        putCrInt(context, "cutout_progress_ring_offset_x_dp10", 0)
                        putCrInt(context, "cutout_progress_ring_offset_y_dp10", 0)
                        putCrInt(context, "cutout_progress_ring_scale_x_x1000", 1000)
                        putCrInt(context, "cutout_progress_ring_scale_y_x1000", 1000)
                    },
                    enabled = enabled,
                ),
            ),
        ),
    )

    PrismHost(
        shell = PrismShell(
            title = "镜头环",
            sections = listOf(PrismSection("cutout-ring", "镜头环", "", collections)),
            selectedSection = "cutout-ring",
            onSelectSection = {},
            commands = listOf(PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp)),
        ),
        archetype = archetype,
    )
}
