/*
 * Copyright (C) 2026 The AuroraAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.pixelmotion

import android.content.Context
import android.content.Intent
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
import org.json.JSONObject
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

private const val SECURE_MOTION_JSON = "aurora_prism_motion_json"
private const val ACTION_PRISM_THEME_CHANGED = "org.prismengine.action.THEME_CHANGED"

class PixelMotionStudioActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                PixelMotionStudioScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private data class MotionUiState(
    val presetIdx: Int = 0,
    // Motion & Interruption
    val openingEnabled: Boolean = true,
    val homeLandingEnabled: Boolean = true,
    val interruptOnPageSwipe: Boolean = true,
    val landingStiffness: Float = 200f,
    val landingDamping: Float = 0.80f,
    val workspaceShiftEnabled: Boolean = true,
    val workspaceDipDp: Float = 24f,
    val workspaceStaggerMs: Float = 15f,
    val pageRecoilEnabled: Boolean = true,
    val pageRecoilTension: Float = 1.0f,
    // Recents Dock
    val dockEnabled: Boolean = true,
    val dockEdgeIdx: Int = 0,
    val dockMaxIcons: Float = 5f,
    val dockIconSizeDp: Float = 52f,
    val dockCornerDp: Float = 28f,
    val dockBottomMarginDp: Float = 16f,
    val dockEdgeInsetDp: Float = 14f,
    val dockCardGapDp: Float = 14f,
    val dockFitTask: Boolean = true,
    val dockCardScale: Float = 1.0f,
    val dockFloatLaunch: Boolean = true,
    val dockUseGlass: Boolean = true,
    // Appearance & Assist Corners
    val continuousCorners: Boolean = true,
    val cornerSmoothness: Float = 0.60f,
    val cornerRadiusDp: Float = 24f,
    val applyToRecents: Boolean = true,
    val applyToVolume: Boolean = true,
    val applyToQs: Boolean = true,
    val applyToNotifications: Boolean = true,
    val assistEnabled: Boolean = true,
    val assistOnHome: Boolean = true,
    val assistOnLockscreen: Boolean = true,
    val assistStrokeDp: Float = 3.0f,
    val assistLengthDp: Float = 22f,
    val assistAlpha: Float = 0.72f,
    // Navigation, Portrait Volume, Splash & AOD
    val navClassicPill: Boolean = true,
    val navPillWidthDp: Float = 72f,
    val navPillHeightDp: Float = 2.0f,
    val navPillBottomDp: Float = 6f,
    val portraitVolEnabled: Boolean = false,
    val portraitVolOffsetDp: Float = 0f,
    val portraitVolLengthDp: Float = 0f,
    val splashEnabled: Boolean = true,
    val splashScale: Float = 1.0f,
    val splashLifetimeMs: Float = 1200f,
    val aodEnabled: Boolean = false,
    val aodScrimAlpha: Float = 0.89f,
    val aodPickup: Boolean = true,
)

private val PRESET_KEYS = listOf("pixel_a10", "pixel_a11", "snappy", "bouncy", "stock")
private val EDGE_KEYS = listOf("auto", "bottom", "right", "left", "top")

private fun loadState(context: Context): MotionUiState {
    val raw = runCatching {
        Settings.Secure.getStringForUser(
            context.contentResolver,
            SECURE_MOTION_JSON,
            UserHandle.myUserId(),
        )
    }.getOrNull()
    if (raw.isNullOrBlank()) return MotionUiState()
    return runCatching {
        val root = JSONObject(raw)
        val op = root.optJSONObject("opening")
        val hl = root.optJSONObject("homeLanding")
        val ws = root.optJSONObject("workspaceShift")
        val pr = root.optJSONObject("pageRecoil")
        val dk = root.optJSONObject("recentsDock")
        val ap = root.optJSONObject("appearance")
        val ac = root.optJSONObject("assistCorners")
        val nv = root.optJSONObject("navigation")
        val pv = root.optJSONObject("portraitVolume")
        val sp = root.optJSONObject("splashLayers")
        val aod = root.optJSONObject("ambientAod")
        MotionUiState(
            presetIdx = PRESET_KEYS.indexOf(root.optString("preset", "pixel_a10")).coerceAtLeast(0),
            openingEnabled = op?.optBoolean("enabled", true) ?: true,
            homeLandingEnabled = hl?.optBoolean("enabled", true) ?: true,
            interruptOnPageSwipe = hl?.optBoolean("interruptOnPageSwipe", true) ?: true,
            landingStiffness = (hl?.optDouble("stiffness", 200.0) ?: 200.0).toFloat().coerceIn(80f, 600f),
            landingDamping = (hl?.optDouble("dampingRatio", 0.80) ?: 0.80).toFloat().coerceIn(0.35f, 1.20f),
            workspaceShiftEnabled = ws?.optBoolean("enabled", true) ?: true,
            workspaceDipDp = (ws?.optDouble("dipDistanceDp", 24.0) ?: 24.0).toFloat().coerceIn(0f, 64f),
            workspaceStaggerMs = (ws?.optInt("staggerMs", 15) ?: 15).toFloat().coerceIn(0f, 60f),
            pageRecoilEnabled = pr?.optBoolean("enabled", true) ?: true,
            pageRecoilTension = (pr?.optDouble("overshootTension", 1.0) ?: 1.0).toFloat().coerceIn(0f, 2.5f),
            dockEnabled = dk?.optBoolean("enabled", true) ?: true,
            dockEdgeIdx = EDGE_KEYS.indexOf(dk?.optString("edgeMode", "auto") ?: "auto").coerceAtLeast(0),
            dockMaxIcons = (dk?.optInt("maxIcons", 5) ?: 5).toFloat().coerceIn(3f, 8f),
            dockIconSizeDp = (dk?.optInt("iconSizeDp", 52) ?: 52).toFloat().coerceIn(36f, 68f),
            dockCornerDp = (dk?.optInt("cornerRadiusDp", 28) ?: 28).toFloat().coerceIn(0f, 44f),
            dockBottomMarginDp = (dk?.optDouble("bottomMarginDp", 16.0) ?: 16.0).toFloat().coerceIn(4f, 48f),
            dockEdgeInsetDp = (dk?.optDouble("edgeInsetDp", 14.0) ?: 14.0).toFloat().coerceIn(4f, 36f),
            dockCardGapDp = (dk?.optDouble("cardGapDp", 14.0) ?: 14.0).toFloat().coerceIn(6f, 32f),
            dockFitTask = dk?.optBoolean("fitTaskAboveShelf", true) ?: true,
            dockCardScale = (dk?.optDouble("cardScale", 1.0) ?: 1.0).toFloat().coerceIn(0.75f, 1.10f),
            dockFloatLaunch = dk?.optBoolean("floatLaunchEnabled", true) ?: true,
            dockUseGlass = dk?.optBoolean("useGlass", true) ?: true,
            continuousCorners = ap?.optBoolean("continuousCorners", true) ?: true,
            cornerSmoothness = (ap?.optDouble("smoothness", 0.60) ?: 0.60).toFloat().coerceIn(0f, 1f),
            cornerRadiusDp = (ap?.optDouble("cornerRadiusDp", 24.0) ?: 24.0).toFloat().coerceIn(8f, 40f),
            applyToRecents = ap?.optBoolean("applyToRecents", true) ?: true,
            applyToVolume = ap?.optBoolean("applyToVolume", true) ?: true,
            applyToQs = ap?.optBoolean("applyToQs", true) ?: true,
            applyToNotifications = ap?.optBoolean("applyToNotifications", true) ?: true,
            assistEnabled = ac?.optBoolean("enabled", true) ?: true,
            assistOnHome = ac?.optBoolean("showOnHome", true) ?: true,
            assistOnLockscreen = ac?.optBoolean("showOnLockscreen", true) ?: true,
            assistStrokeDp = (ac?.optDouble("strokeWidthDp", 3.0) ?: 3.0).toFloat().coerceIn(1.5f, 5.5f),
            assistLengthDp = (ac?.optDouble("lengthDp", 22.0) ?: 22.0).toFloat().coerceIn(12f, 40f),
            assistAlpha = (ac?.optDouble("alpha", 0.72) ?: 0.72).toFloat().coerceIn(0.2f, 1.0f),
            navClassicPill = nv?.optBoolean("classicPill", true) ?: true,
            navPillWidthDp = (nv?.optDouble("pillWidthDp", 72.0) ?: 72.0).toFloat().coerceIn(48f, 140f),
            navPillHeightDp = (nv?.optDouble("pillHeightDp", 2.0) ?: 2.0).toFloat().coerceIn(1.5f, 5.0f),
            navPillBottomDp = (nv?.optDouble("pillBottomMarginDp", 6.0) ?: 6.0).toFloat().coerceIn(2f, 16f),
            portraitVolEnabled = pv?.optBoolean("enabled", false) ?: false,
            portraitVolOffsetDp = (pv?.optDouble("offsetDp", 0.0) ?: 0.0).toFloat().coerceIn(-140f, 140f),
            portraitVolLengthDp = (pv?.optDouble("lengthDp", 0.0) ?: 0.0).toFloat().coerceIn(0f, 320f),
            splashEnabled = sp?.optBoolean("enabled", true) ?: true,
            splashScale = (sp?.optDouble("foregroundScale", 1.0) ?: 1.0).toFloat().coerceIn(0.6f, 1.4f),
            splashLifetimeMs = (sp?.optInt("lifetimeMs", 1200) ?: 1200).toFloat().coerceIn(400f, 3000f),
            aodEnabled = aod?.optBoolean("enabled", false) ?: false,
            aodScrimAlpha = (aod?.optDouble("scrimAlpha", 0.89) ?: 0.89).toFloat().coerceIn(0.4f, 0.95f),
            aodPickup = aod?.optBoolean("pickupToAod", true) ?: true,
        )
    }.getOrDefault(MotionUiState())
}

private fun saveState(context: Context, s: MotionUiState) {
    val root = JSONObject().apply {
        put("preset", PRESET_KEYS.getOrElse(s.presetIdx) { "pixel_a10" })
        put("opening", JSONObject().apply {
            put("enabled", s.openingEnabled)
        })
        put("homeLanding", JSONObject().apply {
            put("enabled", s.homeLandingEnabled)
            put("interruptOnPageSwipe", s.interruptOnPageSwipe)
            put("stiffness", s.landingStiffness.toDouble())
            put("dampingRatio", s.landingDamping.toDouble())
        })
        put("workspaceShift", JSONObject().apply {
            put("enabled", s.workspaceShiftEnabled)
            put("dipDistanceDp", s.workspaceDipDp.toDouble())
            put("staggerMs", s.workspaceStaggerMs.roundToInt())
        })
        put("pageRecoil", JSONObject().apply {
            put("enabled", s.pageRecoilEnabled)
            put("overshootTension", s.pageRecoilTension.toDouble())
        })
        put("recentsDock", JSONObject().apply {
            put("enabled", s.dockEnabled)
            put("edgeMode", EDGE_KEYS.getOrElse(s.dockEdgeIdx) { "auto" })
            put("maxIcons", s.dockMaxIcons.roundToInt())
            put("iconSizeDp", s.dockIconSizeDp.roundToInt())
            put("cornerRadiusDp", s.dockCornerDp.roundToInt())
            put("bottomMarginDp", s.dockBottomMarginDp.toDouble())
            put("edgeInsetDp", s.dockEdgeInsetDp.toDouble())
            put("cardGapDp", s.dockCardGapDp.toDouble())
            put("fitTaskAboveShelf", s.dockFitTask)
            put("cardScale", s.dockCardScale.toDouble())
            put("floatLaunchEnabled", s.dockFloatLaunch)
            put("useGlass", s.dockUseGlass)
        })
        put("appearance", JSONObject().apply {
            put("enabled", true)
            put("continuousCorners", s.continuousCorners)
            put("smoothness", s.cornerSmoothness.toDouble())
            put("cornerRadiusDp", s.cornerRadiusDp.toDouble())
            put("applyToRecents", s.applyToRecents)
            put("applyToVolume", s.applyToVolume)
            put("applyToQs", s.applyToQs)
            put("applyToNotifications", s.applyToNotifications)
        })
        put("assistCorners", JSONObject().apply {
            put("enabled", s.assistEnabled)
            put("showOnHome", s.assistOnHome)
            put("showOnLockscreen", s.assistOnLockscreen)
            put("strokeWidthDp", s.assistStrokeDp.toDouble())
            put("lengthDp", s.assistLengthDp.toDouble())
            put("alpha", s.assistAlpha.toDouble())
        })
        put("navigation", JSONObject().apply {
            put("enabled", true)
            put("classicPill", s.navClassicPill)
            put("pillWidthDp", s.navPillWidthDp.toDouble())
            put("pillHeightDp", s.navPillHeightDp.toDouble())
            put("pillBottomMarginDp", s.navPillBottomDp.toDouble())
            put("minInset1Px", true)
        })
        put("portraitVolume", JSONObject().apply {
            put("enabled", s.portraitVolEnabled)
            put("offsetDp", s.portraitVolOffsetDp.toDouble())
            put("lengthDp", s.portraitVolLengthDp.toDouble())
        })
        put("splashLayers", JSONObject().apply {
            put("enabled", s.splashEnabled)
            put("foregroundScale", s.splashScale.toDouble())
            put("lifetimeMs", s.splashLifetimeMs.roundToInt())
        })
        put("ambientAod", JSONObject().apply {
            put("enabled", s.aodEnabled)
            put("scrimAlpha", s.aodScrimAlpha.toDouble())
            put("pickupToAod", s.aodPickup)
        })
    }
    Settings.Secure.putStringForUser(
        context.contentResolver,
        SECURE_MOTION_JSON,
        root.toString(),
        UserHandle.myUserId(),
    )
    runCatching {
        context.sendBroadcast(Intent(ACTION_PRISM_THEME_CHANGED))
    }
}

private fun resetState(context: Context) {
    Settings.Secure.putStringForUser(
        context.contentResolver,
        SECURE_MOTION_JSON,
        "",
        UserHandle.myUserId(),
    )
    runCatching {
        context.sendBroadcast(Intent(ACTION_PRISM_THEME_CHANGED))
    }
}

@Composable
private fun PixelMotionStudioScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var state by remember { mutableStateOf(loadState(context)) }
    var selectedSection by remember { mutableStateOf("motion") }

    fun update(transform: (MotionUiState) -> MotionUiState) {
        val next = transform(state)
        state = next
        saveState(context, next)
    }

    val motionCollections = listOf(
        PrismCollection(
            "pm-preset",
            "Prism 动效物理预设",
            listOf(
                PrismNode.Choice(
                    label = NodeLabel("preset", "基础曲线预设", "与 Prism system.motion.v1 主题通道实时联动"),
                    options = listOf("Pixel A10 经典", "Pixel A11 凌厉", "轻快跟手", "高弹性过冲", "原生默认"),
                    selected = state.presetIdx,
                    onSelect = { idx -> update { it.copy(presetIdx = idx) } },
                ),
            ),
        ),
        PrismCollection(
            "pm-icon-motion",
            "应用启停与打断",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("opening", "Pixel 分区启动曲线", "启用 Android 10/11 图标轨迹与窗口缩放曲线"),
                    checked = state.openingEnabled,
                    onChange = { v -> update { it.copy(openingEnabled = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("landing", "图标弹性落位", "返回桌面时启用独立前景/背景弹簧阻尼"),
                    checked = state.homeLandingEnabled,
                    onChange = { v -> update { it.copy(homeLandingEnabled = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("interrupt", "横向翻页立即打断", "返回桌面瞬间横滑翻页时立即取消下沉动画"),
                    checked = state.interruptOnPageSwipe,
                    onChange = { v -> update { it.copy(interruptOnPageSwipe = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("stiffness", "落位弹簧刚度", "数值越大回弹越快"),
                    value = state.landingStiffness,
                    range = 80f..600f,
                    onChange = { v -> update { it.copy(landingStiffness = (v / 10f).roundToInt() * 10f) } },
                    unit = "",
                    steps = 51,
                ),
                PrismNode.Slider(
                    label = NodeLabel("damping", "落位弹簧阻尼", "低于 1.0 产生柔和过冲回弹"),
                    value = state.landingDamping,
                    range = 0.35f..1.20f,
                    onChange = { v -> update { it.copy(landingDamping = (v * 20f).roundToInt() / 20f) } },
                    unit = "",
                    steps = 16,
                ),
            ),
        ),
        PrismCollection(
            "pm-workspace",
            "工作区错峰与翻页回弹",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("ws-shift", "工作区错峰起伏", "打开/返回应用时桌面图标与底栏错峰上下律动"),
                    checked = state.workspaceShiftEnabled,
                    onChange = { v -> update { it.copy(workspaceShiftEnabled = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("ws-dip", "起伏位移幅度", "控制工作区上升/下沉的视觉深度"),
                    value = state.workspaceDipDp,
                    range = 0f..64f,
                    onChange = { v -> update { it.copy(workspaceDipDp = v.roundToInt().toFloat()) } },
                    unit = " dp",
                    steps = 31,
                ),
                PrismNode.Slider(
                    label = NodeLabel("ws-stagger", "底栏错峰延迟", "Hotseat 相对桌面的延迟毫秒数"),
                    value = state.workspaceStaggerMs,
                    range = 0f..60f,
                    onChange = { v -> update { it.copy(workspaceStaggerMs = (v / 5f).roundToInt() * 5f) } },
                    unit = " ms",
                    steps = 11,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("page-recoil", "翻页弹性回撤", "桌面滑屏到位后的柔和弹性回拉"),
                    checked = state.pageRecoilEnabled,
                    onChange = { v -> update { it.copy(pageRecoilEnabled = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("recoil-tension", "回撤过冲张力", "0 表示无过冲"),
                    value = state.pageRecoilTension,
                    range = 0f..2.5f,
                    onChange = { v -> update { it.copy(pageRecoilTension = (v * 10f).roundToInt() / 10f) } },
                    unit = "",
                    steps = 24,
                ),
            ),
        ),
    )

    val dockCollections = listOf(
        PrismCollection(
            "pm-dock-core",
            "多任务 Dock 开关与定位",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("dock-on", "启用多任务底部 Dock", "在最近任务界面显示快捷常用应用栏"),
                    checked = state.dockEnabled,
                    onChange = { v -> update { it.copy(dockEnabled = v) } },
                ),
                PrismNode.Choice(
                    label = NodeLabel("dock-edge", "停靠边缘策略", "自动模式会随横竖屏与手势方向四向适配"),
                    options = listOf("自动四向旋转", "固定底部", "固定右侧", "固定左侧", "固定顶部"),
                    selected = state.dockEdgeIdx,
                    onSelect = { idx -> update { it.copy(dockEdgeIdx = idx) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("dock-fit", "任务卡片自动避让 Dock", "通过 ShelfGeometry 自动上移任务卡片防止遮挡"),
                    checked = state.dockFitTask,
                    onChange = { v -> update { it.copy(dockFitTask = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("dock-float", "悬浮窗快捷启动", "长按或点击 Dock 图标支持快速切换/悬浮启动"),
                    checked = state.dockFloatLaunch,
                    onChange = { v -> update { it.copy(dockFloatLaunch = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("dock-glass", "Prism 液态玻璃背景", "使用 Prism 实时高斯模糊与高光描边"),
                    checked = state.dockUseGlass,
                    onChange = { v -> update { it.copy(dockUseGlass = v) } },
                ),
            ),
        ),
        PrismCollection(
            "pm-dock-geom",
            "几何尺寸与安全边距",
            listOf(
                PrismNode.Slider(
                    label = NodeLabel("dock-icons", "显示图标数量", "多任务 Dock 最大容纳的应用个数"),
                    value = state.dockMaxIcons,
                    range = 3f..8f,
                    onChange = { v -> update { it.copy(dockMaxIcons = v.roundToInt().toFloat()) } },
                    unit = " 个",
                    steps = 4,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-size", "图标尺寸", "调整 Dock 内每个应用图标的大小"),
                    value = state.dockIconSizeDp,
                    range = 36f..68f,
                    onChange = { v -> update { it.copy(dockIconSizeDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 15,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-corner", "胶囊圆角半径", "与 G2 连续曲率联动"),
                    value = state.dockCornerDp,
                    range = 0f..44f,
                    onChange = { v -> update { it.copy(dockCornerDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 21,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-bottom", "底部安全偏移", "竖屏下相对手势导航条的额外抬高距离"),
                    value = state.dockBottomMarginDp,
                    range = 4f..48f,
                    onChange = { v -> update { it.copy(dockBottomMarginDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 21,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-edge-inset", "横屏贴边间距", "横屏停靠左右/顶部边缘时的安全间距"),
                    value = state.dockEdgeInsetDp,
                    range = 4f..36f,
                    onChange = { v -> update { it.copy(dockEdgeInsetDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 15,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-gap", "与任务卡片间距", "避让计算时在卡片和 Dock 之间保留的留白"),
                    value = state.dockCardGapDp,
                    range = 6f..32f,
                    onChange = { v -> update { it.copy(dockCardGapDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 12,
                ),
                PrismNode.Slider(
                    label = NodeLabel("dock-card-scale", "多任务卡片缩放", "微调最近任务缩略图卡片比例"),
                    value = state.dockCardScale,
                    range = 0.75f..1.10f,
                    onChange = { v -> update { it.copy(dockCardScale = (v * 20f).roundToInt() / 20f) } },
                    unit = " x",
                    steps = 6,
                ),
            ),
        ),
    )

    val appearanceCollections = listOf(
        PrismCollection(
            "pm-capsule",
            "G2 连续曲率胶囊圆角",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("capsule-on", "启用连续曲率圆角", "将传统圆弧替换为平滑 G2 曲率胶囊轮廓"),
                    checked = state.continuousCorners,
                    onChange = { v -> update { it.copy(continuousCorners = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("capsule-smooth", "曲率平滑度", "0 为标准圆角，0.60 为推荐 Apple/Pixel 连续曲率"),
                    value = state.cornerSmoothness,
                    range = 0f..1f,
                    onChange = { v -> update { it.copy(cornerSmoothness = (v * 20f).roundToInt() / 20f) } },
                    unit = "",
                    steps = 19,
                ),
                PrismNode.Slider(
                    label = NodeLabel("capsule-radius", "全局圆角半径", "作用于启用连续曲率的系统卡片与面板"),
                    value = state.cornerRadiusDp,
                    range = 8f..40f,
                    onChange = { v -> update { it.copy(cornerRadiusDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 15,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cap-recents", "应用于多任务 Dock 与卡片", "最近任务界面使用 G2 连续曲率轮廓"),
                    checked = state.applyToRecents,
                    onChange = { v -> update { it.copy(applyToRecents = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cap-vol", "应用于音量面板", "SystemUI 音量弹窗使用 G2 连续曲率轮廓"),
                    checked = state.applyToVolume,
                    onChange = { v -> update { it.copy(applyToVolume = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cap-qs", "应用于快捷设置磁贴", "控制中心与 QS 磁贴使用 G2 曲率"),
                    checked = state.applyToQs,
                    onChange = { v -> update { it.copy(applyToQs = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("cap-notif", "应用于通知卡片", "通知中心卡片使用 G2 曲率"),
                    checked = state.applyToNotifications,
                    onChange = { v -> update { it.copy(applyToNotifications = v) } },
                ),
            ),
        ),
        PrismCollection(
            "pm-assist",
            "Android 10 助手角标提示",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("assist-on", "启用底部双角弧线提示", "在屏幕左下/右下角绘制经典弹性助手角标"),
                    checked = state.assistEnabled,
                    onChange = { v -> update { it.copy(assistEnabled = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("assist-home", "主屏幕显示", "返回主屏幕时弹出助手角标"),
                    checked = state.assistOnHome,
                    onChange = { v -> update { it.copy(assistOnHome = v) } },
                ),
                PrismNode.Toggle(
                    label = NodeLabel("assist-lock", "锁屏界面显示", "点亮锁屏界面时弹出助手角标"),
                    checked = state.assistOnLockscreen,
                    onChange = { v -> update { it.copy(assistOnLockscreen = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("assist-stroke", "线条粗细", "调整弧线描边宽度"),
                    value = state.assistStrokeDp,
                    range = 1.5f..5.5f,
                    onChange = { v -> update { it.copy(assistStrokeDp = (v * 2f).roundToInt() / 2f) } },
                    unit = " dp",
                    steps = 7,
                ),
                PrismNode.Slider(
                    label = NodeLabel("assist-len", "弧臂长度", "调整角标向两侧延伸的长度"),
                    value = state.assistLengthDp,
                    range = 12f..40f,
                    onChange = { v -> update { it.copy(assistLengthDp = (v / 2f).roundToInt() * 2f) } },
                    unit = " dp",
                    steps = 13,
                ),
                PrismNode.Slider(
                    label = NodeLabel("assist-alpha", "不透明度", "角标在亮/暗壁纸上的显示强度"),
                    value = state.assistAlpha,
                    range = 0.2f..1.0f,
                    onChange = { v -> update { it.copy(assistAlpha = (v * 20f).roundToInt() / 20f) } },
                    unit = "",
                    steps = 15,
                ),
            ),
        ),
    )

    val systemCollections = listOf(
        PrismCollection(
            "pm-nav",
            "经典手势导航指示条",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("nav-classic", "启用经典纤细导航条", "默认 72×2 dp 经典 Android 10 比例"),
                    checked = state.navClassicPill,
                    onChange = { v -> update { it.copy(navClassicPill = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("nav-w", "指示条宽度", "调整底部手势条横向长度"),
                    value = state.navPillWidthDp,
                    range = 48f..140f,
                    onChange = { v -> update { it.copy(navPillWidthDp = (v / 4f).roundToInt() * 4f) } },
                    unit = " dp",
                    steps = 22,
                ),
                PrismNode.Slider(
                    label = NodeLabel("nav-h", "指示条粗细", "调整手势条高度"),
                    value = state.navPillHeightDp,
                    range = 1.5f..5.0f,
                    onChange = { v -> update { it.copy(navPillHeightDp = (v * 2f).roundToInt() / 2f) } },
                    unit = " dp",
                    steps = 6,
                ),
                PrismNode.Slider(
                    label = NodeLabel("nav-bottom", "底部贴边距离", "距离屏幕底边的间距"),
                    value = state.navPillBottomDp,
                    range = 2f..16f,
                    onChange = { v -> update { it.copy(navPillBottomDp = v.roundToInt().toFloat()) } },
                    unit = " dp",
                    steps = 13,
                ),
            ),
        ),
        PrismCollection(
            "pm-pvol",
            "竖屏音量条位置与长度",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("pvol-on", "自定义竖屏音量条布局", "独立调节竖屏下音量滑块的垂直偏移与高度"),
                    checked = state.portraitVolEnabled,
                    onChange = { v -> update { it.copy(portraitVolEnabled = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("pvol-off", "垂直偏移量", "负值向上移，正值向下移"),
                    value = state.portraitVolOffsetDp,
                    range = -140f..140f,
                    onChange = { v -> update { it.copy(portraitVolOffsetDp = (v / 4f).roundToInt() * 4f) } },
                    unit = " dp",
                    steps = 69,
                ),
                PrismNode.Slider(
                    label = NodeLabel("pvol-len", "滑块最大长度", "0 dp 表示保持系统默认长度"),
                    value = state.portraitVolLengthDp,
                    range = 0f..320f,
                    onChange = { v -> update { it.copy(portraitVolLengthDp = (v / 8f).roundToInt() * 8f) } },
                    unit = " dp",
                    steps = 39,
                ),
            ),
        ),
        PrismCollection(
            "pm-splash-aod",
            "分层启动页与息屏壁纸",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("splash-on", "分层图标启动页", "提取应用自适应图标主色与前景作为无缝启动页"),
                    checked = state.splashEnabled,
                    onChange = { v -> update { it.copy(splashEnabled = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("splash-scale", "启动图标前景缩放", "调整启动页居中图标比例"),
                    value = state.splashScale,
                    range = 0.6f..1.4f,
                    onChange = { v -> update { it.copy(splashScale = (v * 20f).roundToInt() / 20f) } },
                    unit = " x",
                    steps = 15,
                ),
                PrismNode.Slider(
                    label = NodeLabel("splash-life", "启动图层缓存时长", "控制启动过渡图层最长驻留时间"),
                    value = state.splashLifetimeMs,
                    range = 400f..3000f,
                    onChange = { v -> update { it.copy(splashLifetimeMs = (v / 100f).roundToInt() * 100f) } },
                    unit = " ms",
                    steps = 25,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("aod-on", "启用息屏壁纸增强", "在 AOD 息屏状态下保留低亮度柔化壁纸"),
                    checked = state.aodEnabled,
                    onChange = { v -> update { it.copy(aodEnabled = v) } },
                ),
                PrismNode.Slider(
                    label = NodeLabel("aod-scrim", "息屏暗化遮罩", "数值越高壁纸越暗、越省电"),
                    value = state.aodScrimAlpha,
                    range = 0.4f..0.95f,
                    onChange = { v -> update { it.copy(aodScrimAlpha = (v * 20f).roundToInt() / 20f) } },
                    unit = "",
                    steps = 10,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("aod-pickup", "抬起设备平滑亮起息屏", "检测到拿起手机时触发柔和息屏显示"),
                    checked = state.aodPickup,
                    onChange = { v -> update { it.copy(aodPickup = v) } },
                ),
            ),
        ),
        PrismCollection(
            "pm-reset",
            "重置",
            listOf(
                PrismNode.Action(
                    label = NodeLabel("reset", "恢复 PixelMotion 默认配置", "清除全部自定义覆写并重新跟随当前 Prism 主题包", "↺"),
                    invoke = {
                        state = MotionUiState()
                        resetState(context)
                    },
                ),
            ),
        ),
    )

    PrismHost(
        shell = PrismShell(
            title = "PixelMotion 动效引擎",
            sections = listOf(
                PrismSection("motion", "动效物理", "", motionCollections),
                PrismSection("dock", "多任务 Dock", "", dockCollections),
                PrismSection("appearance", "圆角与角标", "", appearanceCollections),
                PrismSection("system", "导航与系统", "", systemCollections),
            ),
            selectedSection = selectedSection,
            onSelectSection = { selectedSection = it },
            commands = listOf(PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp)),
        ),
        archetype = archetype,
    )
}
