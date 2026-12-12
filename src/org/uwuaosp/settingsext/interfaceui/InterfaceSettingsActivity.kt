/*
 * Copyright (C) 2026 The uwuAOSP Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 */

package org.uwuaosp.settingsext.interfaceui

import android.content.Intent
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.io.File
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.prismengine.core.BaselineMd3eArchetype
import org.prismengine.core.NodeLabel
import org.prismengine.core.PRISM_FOLLOW_SYSTEM_COLORS
import org.prismengine.core.PrismCollection
import org.prismengine.core.PrismHost
import org.prismengine.core.PrismNode
import org.prismengine.core.PrismSection
import org.prismengine.core.PrismShell
import org.prismengine.runtime.PackSnapshot
import org.prismengine.runtime.PrismThemePublication
import org.prismengine.runtime.archetype
import org.uwuaosp.settingsext.R
import org.uwuaosp.settingsext.SettingsExtTheme
import org.uwuaosp.settingsext.powermenu.PowerMenuSettingsActivity
import org.uwuaosp.settingsext.qsstyle.QSStyleSecureSettings
import org.uwuaosp.settingsext.volumepanel.VolumePanelSettingsActivity

class InterfaceSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SettingsExtTheme { InterfaceSettingsScreen(onNavigateUp = ::finish) } }
    }
}

private fun readFollowSystemColors(context: android.content.Context): Boolean =
    Settings.Secure.getIntForUser(
        context.contentResolver,
        PRISM_FOLLOW_SYSTEM_COLORS,
        1,
        UserHandle.myUserId(),
    ) != 0

private fun writeFollowSystemColors(context: android.content.Context, value: Boolean) {
    Settings.Secure.putIntForUser(
        context.contentResolver,
        PRISM_FOLLOW_SYSTEM_COLORS,
        if (value) 1 else 0,
        UserHandle.myUserId(),
    )
}

@Composable
private fun InterfaceSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val controller = remember(context) { CustomFontController(context) }
    val iconController = remember(context) { PuiSystemIconController(context) }
    val scope = rememberCoroutineScope()
    val resolver = context.contentResolver
    var qsStyleCircular by remember(context) {
        mutableStateOf(QSStyleSecureSettings.isCircular(context))
    }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                qsStyleCircular = QSStyleSecureSettings.isCircular(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.UWU_QS_STYLE), false, observer,
        )
        observer.onChange(false)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    var followSystemColors by remember(context) { mutableStateOf(readFollowSystemColors(context)) }
    var activeFont by remember { mutableStateOf(controller.activeFontName()) }
    var activeIconStyle by remember { mutableStateOf(iconController.activeStyle()) }
    var iconOperationRunning by remember { mutableStateOf(false) }
    val fontSettingsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            activeFont = controller.activeFontName()
        }

    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }
    val title = stringResource(R.string.interface_settings_title)
    val colors = PrismNode.Toggle(
        label = NodeLabel(
            "appearance-colors",
            stringResource(R.string.settings_ext_appearance_follow_title),
            stringResource(R.string.settings_ext_appearance_follow_summary),
        ),
        checked = followSystemColors,
        onChange = { enabled ->
            followSystemColors = enabled
            writeFollowSystemColors(context, enabled)
        },
    )
    val qs = PrismNode.Toggle(
        label = NodeLabel(
            "qs-shape",
            stringResource(R.string.qs_style_title),
            stringResource(R.string.qs_style_summary),
        ),
        checked = qsStyleCircular,
        onChange = { enabled ->
            if (QSStyleSecureSettings.setCircular(context, enabled)) {
                qsStyleCircular = QSStyleSecureSettings.isCircular(context)
            } else {
                Toast.makeText(context, R.string.qs_style_update_failed, Toast.LENGTH_SHORT).show()
            }
        },
    )
    val fontSummary = activeFont?.let { stringResource(R.string.custom_font_summary_active, it) }
        ?: stringResource(R.string.custom_font_summary_default)
    val font = PrismNode.Action(
        label = NodeLabel("system-font", stringResource(R.string.custom_font_title), fontSummary),
        invoke = { fontSettingsLauncher.launch(Intent(context, CustomFontActivity::class.java)) },
    )
    val styles = listOf(SystemIconStyle.DEFAULT, SystemIconStyle.PUI)
    val icons = PrismNode.Choice(
        label = NodeLabel(
            "system-icons",
            stringResource(R.string.system_small_icons_title),
            stringResource(R.string.system_small_icons_summary),
        ),
        options = styles.map { systemIconStyleLabel(it) },
        selected = styles.indexOf(activeIconStyle).coerceAtLeast(0),
        enabled = !iconOperationRunning,
        onSelect = { index ->
            val style = styles.getOrNull(index)
            if (style != null && activeIconStyle != style && !iconOperationRunning) {
                iconOperationRunning = true
                scope.launch {
                    try {
                        if (iconController.setStyle(style)) {
                            activeIconStyle = style
                        } else {
                            Toast.makeText(context, R.string.system_small_icons_update_failed,
                                Toast.LENGTH_SHORT).show()
                        }
                    } finally {
                        iconOperationRunning = false
                    }
                }
            }
        },
    )
    val readSecPct = { key: String ->
        runCatching {
            android.provider.Settings.Secure.getIntForUser(
                context.contentResolver,
                key,
                25,
                android.os.UserHandle.myUserId(),
            )
        }.getOrDefault(25).coerceIn(0, 100).toFloat()
    }
    val writeSecPct = { key: String, pct: Int ->
        runCatching {
            android.provider.Settings.Secure.putIntForUser(
                context.contentResolver,
                key,
                pct.coerceIn(0, 100),
                android.os.UserHandle.myUserId(),
            )
        }
    }

    var qsScrimAlpha by remember { mutableStateOf(readSecPct("qs_panel_scrim_alpha")) }
    var qsBlurIntensity by remember { mutableStateOf(readSecPct("qs_panel_blur_intensity")) }
    var drawerScrimAlpha by remember { mutableStateOf(readSecPct("launcher_drawer_scrim_alpha")) }
    var drawerBlurIntensity by remember { mutableStateOf(readSecPct("launcher_drawer_blur_intensity")) }
    var recentsScrimAlpha by remember { mutableStateOf(readSecPct("launcher_recents_scrim_alpha")) }
    var recentsBlurIntensity by remember { mutableStateOf(readSecPct("launcher_recents_blur_intensity")) }

    val surfaceBlurNodes = listOf(
        PrismNode.Slider(
            label = NodeLabel("qs-scrim-alpha", "快捷设置背景不透明度", "默认 25%（原版四分之一）"),
            value = qsScrimAlpha,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                qsScrimAlpha = v
                writeSecPct("qs_panel_scrim_alpha", Math.round(v))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("qs-blur-intensity", "快捷设置背景模糊强度", "默认 25%（原版四分之一）"),
            value = qsBlurIntensity,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                qsBlurIntensity = v
                writeSecPct("qs_panel_blur_intensity", Math.round(v))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("drawer-scrim-alpha", "应用抽屉背景不透明度", "默认 25%（原版四分之一）"),
            value = drawerScrimAlpha,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                drawerScrimAlpha = v
                writeSecPct("launcher_drawer_scrim_alpha", Math.round(v))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("drawer-blur-intensity", "应用抽屉背景模糊强度", "默认 25%（原版四分之一）"),
            value = drawerBlurIntensity,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                drawerBlurIntensity = v
                writeSecPct("launcher_drawer_blur_intensity", Math.round(v))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("recents-scrim-alpha", "多任务背景不透明度", "默认 25%（原版四分之一）"),
            value = recentsScrimAlpha,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                recentsScrimAlpha = v
                writeSecPct("launcher_recents_scrim_alpha", Math.round(v))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("recents-blur-intensity", "多任务背景模糊强度", "默认 25%（原版四分之一）"),
            value = recentsBlurIntensity,
            range = 0f..100f,
            unit = "%",
            onChange = { v ->
                recentsBlurIntensity = v
                writeSecPct("launcher_recents_blur_intensity", Math.round(v))
            },
        ),
        PrismNode.Action(
            label = NodeLabel("reset-surface-blur", "恢复默认透明度与模糊", "全部重置为 25%"),
            invoke = {
                qsScrimAlpha = 25f
                qsBlurIntensity = 25f
                drawerScrimAlpha = 25f
                drawerBlurIntensity = 25f
                recentsScrimAlpha = 25f
                recentsBlurIntensity = 25f
                writeSecPct("qs_panel_scrim_alpha", 25)
                writeSecPct("qs_panel_blur_intensity", 25)
                writeSecPct("launcher_drawer_scrim_alpha", 25)
                writeSecPct("launcher_drawer_blur_intensity", 25)
                writeSecPct("launcher_recents_scrim_alpha", 25)
                writeSecPct("launcher_recents_blur_intensity", 25)
            },
        ),
    )

    val glassFile = remember { File("/data/system/prism/active/glass.json") }
    fun readGlassJson(): JSONObject = runCatching {
        val secure = Settings.Secure.getStringForUser(
            context.contentResolver, "prism_glass_json", UserHandle.myUserId())
        if (!secure.isNullOrBlank()) JSONObject(secure)
        else if (glassFile.isFile) JSONObject(glassFile.readText())
        else JSONObject()
    }.getOrDefault(JSONObject())
    var glassJson by remember { mutableStateOf(readGlassJson()) }
    fun updateGlass(mutator: (JSONObject) -> Unit) {
        val next = JSONObject(glassJson.toString())
        mutator(next)
        glassJson = next
        val payload = next.toString()
        val ok = runCatching {
            Settings.Secure.putStringForUser(
                context.contentResolver,
                "prism_glass_json",
                payload,
                UserHandle.myUserId(),
            )
        }.getOrDefault(false)
        if (!ok) {
            Toast.makeText(context, "写入液态玻璃设置失败，请检查权限", Toast.LENGTH_SHORT).show()
        }
        // SystemUI & Launcher3 re-read Settings.Secure.prism_glass_json and refresh immediately.
        context.sendBroadcast(Intent("org.prismengine.action.THEME_CHANGED"))
    }
    val glassEnabled = glassJson.optBoolean("enabled", true)
    val glassStyle = glassJson.optString("style", "hyperlight").ifBlank { "hyperlight" }
    val isHyperLight = glassStyle.equals("hyperlight", ignoreCase = true)
    val glassBlur = glassJson.optDouble("blurRadiusDp", 14.0).toFloat()
    val glassRefractionHeight = glassJson.optDouble("refractionHeightDp", 22.0).toFloat()
    val glassCornerRadius = glassJson.optDouble("cornerRadiusDp", 28.0).toFloat()
    val glassBlend = glassJson.optDouble("blendStrength", 0.35).toFloat() * 100f
    val glassRefraction = glassJson.optDouble("refraction", 0.85).toFloat() * 100f
    val glassChromatic = glassJson.optDouble("chromatic", 0.08).toFloat() * 100f
    val glassDepth = glassJson.optDouble("depthEffect", 0.45).toFloat() * 100f
    val glassSat = glassJson.optDouble("saturation", 1.35).toFloat() * 100f
    val glassAngle = glassJson.optDouble("lightAngleDeg", 235.0).toFloat()
    val glassEdgeHighlight = glassJson.optDouble("edgeHighlight", 0.50).toFloat() * 100f
    val glassSoftGlow = glassJson.optDouble("softGlow", 0.25).toFloat() * 100f
    val glassBrightness = glassJson.optDouble("brightness", 1.05).toFloat() * 100f
    val glassReflection = glassJson.optDouble("reflection", 0.35).toFloat() * 100f
    val glassDirLight = glassJson.optDouble("directionalLight", 0.55).toFloat() * 100f
    val glassBurn = glassJson.optDouble("burn", 0.10).toFloat() * 100f
    val glassBorderDp = glassJson.optDouble("borderThicknessDp", 0.85).toFloat()
    val glassDynBorder = glassJson.optBoolean("dynamicBorder", true)
    val glassQs = glassJson.optBoolean("qs", true)
    val glassLock = glassJson.optBoolean("lock", true)
    val glassVolume = glassJson.optBoolean("volumePanel", true)
    val glassPower = glassJson.optBoolean("powerMenu", true)
    val glassLauncherSearch = glassJson.optBoolean("launcherSearch", true)
    val glassRecentsDock = glassJson.optBoolean("recentsDock", true)

    val liquidGlassNodes = buildList<PrismNode> {
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-enabled", "启用液态玻璃", "ROM 原生单 Pass 渲染，接入 Prism 全局生效"),
                checked = glassEnabled,
                onChange = { v -> updateGlass { it.put("enabled", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-qs", "QS 面板与通知液态玻璃", "控制快捷设置磁贴、亮度滑块与通知卡片"),
                checked = glassQs,
                onChange = { v -> updateGlass { it.put("qs", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-lock", "锁屏与桌面时钟液态玻璃", "控制锁屏、解锁飞行与桌面时钟玻璃"),
                checked = glassLock,
                onChange = { v -> updateGlass { it.put("lock", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-volume", "音量面板液态玻璃", "控制音量面板卡片与滑块"),
                checked = glassVolume,
                onChange = { v -> updateGlass { it.put("volumePanel", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-power", "电源菜单液态玻璃", "控制电源菜单容器与按键"),
                checked = glassPower,
                onChange = { v -> updateGlass { it.put("powerMenu", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-launcher-search", "桌面搜索栏液态玻璃", "控制主页与应用抽屉搜索栏"),
                checked = glassLauncherSearch,
                onChange = { v -> updateGlass { it.put("launcherSearch", v) } },
            ),
        )
        add(
            PrismNode.Toggle(
                label = NodeLabel("glass-recents-dock", "多任务 Dock 液态玻璃", "控制最近任务悬浮胶囊 Dock"),
                checked = glassRecentsDock,
                onChange = { v -> updateGlass { it.put("recentsDock", v) } },
            ),
        )
        add(
            PrismNode.Choice(
                label = NodeLabel(
                    "glass-style",
                    "液态玻璃风格",
                    if (isHyperLight) "HyperLight（柔光、亮度、反射、方向光、烧灼与动态描边）" else "Kyant0（原生光学折射、色散与高光边框）",
                ),
                options = listOf("Kyant0 光学液态玻璃", "HyperLight 柔光/液态玻璃"),
                selected = if (isHyperLight) 1 else 0,
                onSelect = { idx -> updateGlass { it.put("style", if (idx == 1) "hyperlight" else "kyant") } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-blur", "模糊半径", "背景模糊强度（dp）"),
                value = glassBlur,
                range = 0f..36f,
                unit = "dp",
                onChange = { v -> updateGlass { it.put("blurRadiusDp", v.toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-refraction-height", "折射边缘厚度", "边缘透镜折射带高度（dp）"),
                value = glassRefractionHeight,
                range = 4f..64f,
                unit = "dp",
                onChange = { v -> updateGlass { it.put("refractionHeightDp", v.toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-corner", "玻璃圆角", "容器默认圆角（dp），元素自身形状优先"),
                value = glassCornerRadius,
                range = 0f..48f,
                unit = "dp",
                onChange = { v -> updateGlass { it.put("cornerRadiusDp", v.toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-refraction", "折射强度", "边缘光学折射形变"),
                value = glassRefraction,
                range = 0f..100f,
                unit = "%",
                onChange = { v -> updateGlass { it.put("refraction", (v / 100f).toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-chromatic", "色散强度", "七色光谱边缘色散"),
                value = glassChromatic,
                range = 0f..50f,
                unit = "%",
                onChange = { v -> updateGlass { it.put("chromatic", (v / 100f).toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-depth", "景深曲率", "透镜内部径向曲率"),
                value = glassDepth,
                range = 0f..100f,
                unit = "%",
                onChange = { v -> updateGlass { it.put("depthEffect", (v / 100f).toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-sat", "饱和度", "玻璃透射色彩鲜艳度"),
                value = glassSat,
                range = 50f..200f,
                unit = "%",
                onChange = { v -> updateGlass { it.put("saturation", (v / 100f).toDouble()) } },
            ),
        )
        add(
            PrismNode.Slider(
                label = NodeLabel("glass-angle", "方向光角度", "镜面高光与反射入射角"),
                value = glassAngle,
                range = 0f..360f,
                unit = "°",
                onChange = { v -> updateGlass { it.put("lightAngleDeg", v.toDouble()) } },
            ),
        )
        if (isHyperLight) {
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-soft-glow", "柔光强度", "HyperLight 柔和内部漫反射光晕"),
                    value = glassSoftGlow,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("softGlow", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-brightness", "亮度", "HyperLight 玻璃透射亮度倍率"),
                    value = glassBrightness,
                    range = 60f..160f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("brightness", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-reflection", "反射强度", "HyperLight 环境斜向反光层"),
                    value = glassReflection,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("reflection", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-dir-light", "方向光强度", "HyperLight 边缘菲涅尔方向光"),
                    value = glassDirLight,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("directionalLight", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-burn", "烧灼增强", "HyperLight 高光层次与烧灼对比"),
                    value = glassBurn,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("burn", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-blend", "高光混色强度", "HyperLight 日/夜多层背景混色栈强度（0 = 纯折射）"),
                    value = glassBlend,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("blendStrength", (v / 100f).toDouble()) } },
                ),
            )
            add(
                PrismNode.Slider(
                    label = NodeLabel("hl-border-dp", "描边厚度", "HyperLight 边缘高光描边粗细（小/中/大）"),
                    value = glassBorderDp,
                    range = 0.25f..2.5f,
                    unit = "dp",
                    onChange = { v -> updateGlass { it.put("borderThicknessDp", v.toDouble()) } },
                ),
            )
            add(
                PrismNode.Toggle(
                    label = NodeLabel("hl-dyn-border", "实时动态描边", "开启后描边随方向光角呈菲涅尔渐变"),
                    checked = glassDynBorder,
                    onChange = { v -> updateGlass { it.put("dynamicBorder", v) } },
                ),
            )
        } else {
            add(
                PrismNode.Slider(
                    label = NodeLabel("kyant-highlight", "边缘高光边框", "Kyant0 Highlight.Default 光学描边强度"),
                    value = glassEdgeHighlight,
                    range = 0f..100f,
                    unit = "%",
                    onChange = { v -> updateGlass { it.put("edgeHighlight", (v / 100f).toDouble()) } },
                ),
            )
        }
    }

    val collections = listOf(
        PrismCollection(
            "appearance",
            stringResource(R.string.settings_ext_appearance_category),
            listOf(colors),
        ),
        PrismCollection("liquid-glass", "液态玻璃风格与光学调节", liquidGlassNodes),
        PrismCollection("qs", stringResource(R.string.interface_settings_category_qs), listOf(qs)),
        PrismCollection(
            "system-overlays",
            "系统面板与交互",
            listOf(
                PrismNode.Action(
                    label = NodeLabel(
                        "volume-panel-settings",
                        "音量面板多样式",
                        "PenguinOS 五种样式、左右侧、超时、ColorOS 动效与 Prism 液态玻璃",
                    ),
                    invoke = {
                        context.startActivity(
                            Intent(context, VolumePanelSettingsActivity::class.java)
                        )
                    },
                ),
                PrismNode.Action(
                    label = NodeLabel(
                        "power-menu-settings",
                        "自定义电源菜单",
                        "交互网格拖拽缩放、高级重启、手电筒/截屏与 Prism 液态玻璃",
                    ),
                    invoke = {
                        context.startActivity(
                            Intent(context, PowerMenuSettingsActivity::class.java)
                        )
                    },
                ),
            ),
        ),
        PrismCollection("surface-blur", "面板透明度与模糊", surfaceBlurNodes),
        PrismCollection(
            "fonts",
            stringResource(R.string.interface_settings_category_fonts),
            listOf(font, PrismNode.Metric(
                NodeLabel("font-info", stringResource(R.string.custom_font_title)),
                stringResource(R.string.custom_font_footer),
            )),
        ),
        PrismCollection("icons", stringResource(R.string.interface_settings_category_icons), listOf(icons)),
    )
    PrismHost(
        shell = PrismShell(
            title = title,
            sections = listOf(PrismSection("interface", title, "", collections)),
            selectedSection = "interface",
            onSelectSection = {},
            commands = listOf(
                PrismNode.Action(NodeLabel("back", stringResource(R.string.app_name)), onNavigateUp),
            ),
        ),
        archetype = archetype,
    )
}

@Composable
private fun systemIconStyleLabel(style: SystemIconStyle): String {
    return stringResource(
        when (style) {
            SystemIconStyle.DEFAULT -> R.string.system_small_icons_default
            SystemIconStyle.PUI -> R.string.system_small_icons_pui
        }
    )
}
