/*
 * Copyright (C) 2026 AuroraAOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.lockscreen

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import org.prismengine.core.BaselineMd3eArchetype
import org.prismengine.core.CollectionRole
import org.prismengine.core.LiveTileMeta
import org.prismengine.core.NodeLabel
import org.prismengine.core.PrismCollection
import org.prismengine.core.PrismHost
import org.prismengine.core.PrismNode
import org.prismengine.core.PrismSection
import org.prismengine.core.PrismShell
import org.prismengine.core.TileSpan
import org.prismengine.runtime.PackSnapshot
import org.prismengine.runtime.PrismThemePublication
import org.prismengine.runtime.archetype
import org.uwuaosp.settingsext.SettingsExtTheme
import org.uwuaosp.settingsext.aod.AodWallpaperSettingsActivity
import org.uwuaosp.settingsext.depthwallpaper.DepthWallpaperActivity
import org.uwuaosp.settingsext.weather.LockscreenWeatherSettingsActivity

/**
 * Full lock-screen editor ported from PenguinOS (`lockscreen_clock_preview_settings.xml` +
 * `security_lockscreen_settings.xml`), built natively on Prism Engine semantic primitives
 * (`PrismHost` / `PrismShell` / `PrismCollection` / `PrismNode`) so it inherits the active
 * `.prism` archetype automatically.
 */
class LockscreenEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                LockscreenEditorScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private const val KEY_CLOCK_STYLE = "lock_screen_custom_clock_style"
private const val KEY_ALBUM_ART_COLOR = "lock_screen_custom_clock_album_art_color"
private const val KEY_CUSTOM_CLOCK_WEATHER = "custom_clock_weather"
private const val KEY_COLOR_MODE = "lock_screen_custom_clock_color_mode"
private const val KEY_GRADIENT_ENABLED = "lock_screen_custom_clock_gradient_enabled"
private const val KEY_SIZE_SCALE = "lock_screen_custom_clock_size_scale"
private const val KEY_CUSTOM_COLOR = "lock_screen_custom_clock_custom_color"
private const val KEY_OPACITY = "lock_screen_custom_clock_opacity"
private const val KEY_AOD_ANIM = "lock_screen_custom_clock_aod_anim"
private const val KEY_WOBBLE_CHARGE = "lock_screen_custom_clock_wobble_on_charge"
private const val KEY_MARGIN_TOP = "lock_screen_custom_clock_margin_top"
private const val KEY_MARGIN_START = "lock_screen_custom_clock_margin_start"

private const val SYS_LS_CLOCK_HIDE = "ls_clock_hide"
private const val SYS_LS_BATTERY_INFO = "lockscreen_battery_info"
private const val SYS_FINGERPRINT_RIPPLE = "enable_ripple_effect"
private const val SYS_LS_TIMEOUT = "lockscreen_display_timeout"

private val PRESET_COLOR_NAMES = listOf("纯白", "浅紫", "天蓝", "薄荷", "暖金", "樱粉", "珊瑚", "青碧", "深炭")
private val PRESET_COLOR_VALUES = listOf(
    0xFFFFFFFF.toInt(),
    0xFFD9CCFF.toInt(),
    0xFFA8D8FF.toInt(),
    0xFFA8F0C6.toInt(),
    0xFFFFE0A3.toInt(),
    0xFFFFB5C2.toInt(),
    0xFFFF8A65.toInt(),
    0xFF80CBC4.toInt(),
    0xFF202124.toInt(),
)

private val COLOR_MODE_KEYS = listOf("default", "accent", "custom")
private val COLOR_MODE_LABELS = listOf("壁纸/默认", "系统强调色", "自定义颜色")

private val TIMEOUT_VALUES = listOf(0, 5, 10, 15, 30, 60)
private val TIMEOUT_LABELS = listOf("系统默认", "5 秒", "10 秒", "15 秒", "30 秒", "60 秒")

private fun getSecInt(c: Context, key: String, def: Int): Int =
    runCatching {
        Settings.Secure.getIntForUser(c.contentResolver, key, def, UserHandle.myUserId())
    }.getOrDefault(def)

private fun putSecInt(c: Context, key: String, v: Int): Boolean =
    runCatching {
        Settings.Secure.putIntForUser(c.contentResolver, key, v, UserHandle.myUserId())
    }.getOrDefault(false)

private fun getSecStr(c: Context, key: String, def: String): String =
    runCatching {
        Settings.Secure.getStringForUser(c.contentResolver, key, UserHandle.myUserId())
    }.getOrNull() ?: def

private fun putSecStr(c: Context, key: String, v: String): Boolean =
    runCatching {
        Settings.Secure.putStringForUser(c.contentResolver, key, v, UserHandle.myUserId())
    }.getOrDefault(false)

private fun getSysInt(c: Context, key: String, def: Int): Int =
    runCatching {
        Settings.System.getIntForUser(c.contentResolver, key, def, UserHandle.myUserId())
    }.getOrDefault(def)

private fun putSysInt(c: Context, key: String, v: Int): Boolean =
    runCatching {
        Settings.System.putIntForUser(c.contentResolver, key, v, UserHandle.myUserId())
    }.getOrDefault(false)

@Composable
private fun LockscreenEditorScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current

    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var clockStyle by remember { mutableIntStateOf(getSecInt(context, KEY_CLOCK_STYLE, 0).coerceIn(0, 94)) }
    var colorMode by remember { mutableStateOf(getSecStr(context, KEY_COLOR_MODE, "default")) }
    var customColor by remember { mutableIntStateOf(getSecInt(context, KEY_CUSTOM_COLOR, 0xFFFFFFFF.toInt())) }
    var gradientEnabled by remember { mutableStateOf(getSecInt(context, KEY_GRADIENT_ENABLED, 0) != 0) }
    var albumArtColor by remember { mutableStateOf(getSecInt(context, KEY_ALBUM_ART_COLOR, 0) != 0) }
    var clockWeather by remember { mutableStateOf(getSecInt(context, KEY_CUSTOM_CLOCK_WEATHER, 1) != 0) }
    var sizeScale by remember { mutableFloatStateOf(getSecInt(context, KEY_SIZE_SCALE, 100).toFloat().coerceIn(50f, 150f)) }
    var opacity by remember { mutableFloatStateOf(getSecInt(context, KEY_OPACITY, 100).toFloat().coerceIn(0f, 100f)) }
    var aodAnim by remember { mutableStateOf(getSecInt(context, KEY_AOD_ANIM, 1) != 0) }
    var wobbleCharge by remember { mutableStateOf(getSecInt(context, KEY_WOBBLE_CHARGE, 1) != 0) }
    var marginTop by remember { mutableFloatStateOf(getSecInt(context, KEY_MARGIN_TOP, 15).toFloat().coerceIn(0f, 100f)) }
    var marginStart by remember { mutableFloatStateOf(getSecInt(context, KEY_MARGIN_START, 0).toFloat().coerceIn(-100f, 100f)) }

    var hideClock by remember { mutableStateOf(getSysInt(context, SYS_LS_CLOCK_HIDE, 0) != 0) }
    var clockLiquidGlass by remember { mutableStateOf(getSecInt(context, "lock_screen_clock_liquid_glass", 1) != 0) }
    var batteryInfo by remember { mutableStateOf(getSysInt(context, SYS_LS_BATTERY_INFO, 1) != 0) }
    var fpRipple by remember { mutableStateOf(getSysInt(context, SYS_FINGERPRINT_RIPPLE, 1) != 0) }
    var lsTimeout by remember { mutableIntStateOf(getSysInt(context, SYS_LS_TIMEOUT, 0)) }

    val wallpaperBitmap: Bitmap? = remember(context) {
        runCatching {
            val wm = WallpaperManager.getInstance(context)
            (wm.drawable as? BitmapDrawable)?.bitmap
        }.getOrNull()
    }

    fun warnWriteFailure(ok: Boolean) {
        if (!ok) {
            Toast.makeText(context, "写入系统设置失败，请检查权限", Toast.LENGTH_SHORT).show()
        }
    }

    val previewNode = PrismNode.Custom(
        label = NodeLabel("lockscreen-preview", "锁屏实时预览"),
        liveTile = LiveTileMeta(TileSpan.Banner),
    ) {
        LockscreenPreviewBanner(
            wallpaper = wallpaperBitmap,
            clockStyle = clockStyle,
            hideClock = hideClock,
            sizeScale = sizeScale,
            opacity = opacity,
            marginTop = marginTop,
            marginStart = marginStart,
            colorMode = colorMode,
            customColor = customColor,
            context = context,
        )
    }

    val isCustom = clockStyle != 0

    val styleNodes = listOf(
        PrismNode.Action(
            label = NodeLabel(
                "open-clock-preview",
                "锁屏时钟样式选择器（完整原版预览）",
                "左右滑动实时预览全部 94 套表盘，含完整配色、边距、透明度与渐变设置",
            ),
            invoke = {
                context.startActivity(Intent(context, LockscreenClockPreviewActivity::class.java))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel(
                "clock-liquid-glass",
                "时钟字形液态玻璃",
                "可独立关闭锁屏与桌面时钟液态玻璃而不影响其他界面",
            ),
            checked = clockLiquidGlass,
            onChange = { checked ->
                clockLiquidGlass = checked
                warnWriteFailure(putSecInt(context, "lock_screen_clock_liquid_glass", if (checked) 1 else 0))
                runCatching {
                    val cur = Settings.Secure.getString(context.contentResolver, "prism_glass_json")
                    val obj = if (!cur.isNullOrBlank()) org.json.JSONObject(cur) else org.json.JSONObject()
                    if (checked && !obj.optBoolean("enabled", true)) obj.put("enabled", true)
                    obj.put("lock", checked)
                    context.sendBroadcast(
                        Intent("org.auroraaosp.action.SET_PRISM_GLASS")
                            .setPackage("com.android.systemui")
                            .putExtra("glass_json", obj.toString()),
                    )
                }
                context.sendBroadcast(
                    Intent("org.auroraaosp.action.SET_CLOCK_GLASS")
                        .setPackage("com.android.systemui")
                        .putExtra("enabled", checked),
                )
                // Notify Launcher3 as well so the home clock updates immediately.
                context.sendBroadcast(Intent("org.prismengine.action.THEME_CHANGED"))
            },
        ),
        PrismNode.Choice(
            label = NodeLabel(
                "clock-style-mode",
                "时钟模式",
                if (clockStyle == 0) "当前：系统默认 / ColorOS 灵动时钟" else "当前：自定义样式 #$clockStyle",
            ),
            options = listOf("系统默认 (0)", "样式 #1", "样式 #12", "样式 #36", "样式 #76"),
            selected = when (clockStyle) {
                0 -> 0
                1 -> 1
                12 -> 2
                36 -> 3
                76 -> 4
                else -> 0
            },
            onSelect = { idx ->
                val target = when (idx) {
                    0 -> 0
                    1 -> 1
                    2 -> 12
                    3 -> 36
                    4 -> 76
                    else -> 0
                }
                clockStyle = target
                warnWriteFailure(putSecInt(context, KEY_CLOCK_STYLE, target))
            },
        ),
        PrismNode.Slider(
            label = NodeLabel(
                "clock-style-index",
                "全部样式编号 (0–94)",
                if (clockStyle == 0) "0 = 系统默认与灵动时钟" else "Penguin 自定义表盘 #$clockStyle",
            ),
            value = clockStyle.toFloat(),
            range = 0f..94f,
            steps = 93,
            unit = "#",
            onChange = { v ->
                val next = v.roundToInt().coerceIn(0, 94)
                clockStyle = next
                putSecInt(context, KEY_CLOCK_STYLE, next)
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("clock-hide", "隐藏锁屏时钟", "完全隐藏锁屏顶部时钟"),
            checked = hideClock,
            onChange = { checked ->
                hideClock = checked
                warnWriteFailure(putSysInt(context, SYS_LS_CLOCK_HIDE, if (checked) 1 else 0))
            },
        ),
    )

    val colorNodes = listOf(
        PrismNode.Choice(
            label = NodeLabel("clock-color-mode", "时钟配色模式", "适用于自定义锁屏表盘"),
            options = COLOR_MODE_LABELS,
            selected = COLOR_MODE_KEYS.indexOf(colorMode).coerceAtLeast(0),
            enabled = isCustom,
            onSelect = { idx ->
                val mode = COLOR_MODE_KEYS.getOrElse(idx) { "default" }
                colorMode = mode
                warnWriteFailure(putSecStr(context, KEY_COLOR_MODE, mode))
            },
        ),
        PrismNode.Choice(
            label = NodeLabel("clock-custom-color", "自定义颜色预设", "配色模式为「自定义颜色」时生效"),
            options = PRESET_COLOR_NAMES,
            selected = PRESET_COLOR_VALUES.indexOf(customColor).coerceAtLeast(0),
            enabled = isCustom && colorMode == "custom",
            onSelect = { idx ->
                val c = PRESET_COLOR_VALUES.getOrElse(idx) { 0xFFFFFFFF.toInt() }
                customColor = c
                warnWriteFailure(putSecInt(context, KEY_CUSTOM_COLOR, c))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("clock-gradient", "渐变色时钟", "为自定义表盘开启线性渐变"),
            checked = gradientEnabled,
            enabled = isCustom,
            onChange = { checked ->
                gradientEnabled = checked
                warnWriteFailure(putSecInt(context, KEY_GRADIENT_ENABLED, if (checked) 1 else 0))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("clock-album-color", "媒体封面取色", "播放音乐时时钟跟随专辑封面主色"),
            checked = albumArtColor,
            enabled = isCustom,
            onChange = { checked ->
                albumArtColor = checked
                warnWriteFailure(putSecInt(context, KEY_ALBUM_ART_COLOR, if (checked) 1 else 0))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("clock-weather", "表盘内显示天气", "在自定义表盘中显示天气信息"),
            checked = clockWeather,
            enabled = isCustom,
            onChange = { checked ->
                clockWeather = checked
                warnWriteFailure(putSecInt(context, KEY_CUSTOM_CLOCK_WEATHER, if (checked) 1 else 0))
            },
        ),
    )

    val layoutNodes = listOf(
        PrismNode.Slider(
            label = NodeLabel("clock-size", "时钟大小缩放"),
            value = sizeScale,
            range = 50f..150f,
            unit = "%",
            enabled = isCustom,
            onChange = { v ->
                sizeScale = v
                putSecInt(context, KEY_SIZE_SCALE, v.roundToInt())
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("clock-opacity", "时钟不透明度"),
            value = opacity,
            range = 0f..100f,
            unit = "%",
            enabled = isCustom,
            onChange = { v ->
                opacity = v
                putSecInt(context, KEY_OPACITY, v.roundToInt())
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("clock-margin-top", "顶部边距"),
            value = marginTop,
            range = 0f..100f,
            unit = "dp",
            enabled = isCustom,
            onChange = { v ->
                marginTop = v
                putSecInt(context, KEY_MARGIN_TOP, v.roundToInt())
            },
        ),
        PrismNode.Slider(
            label = NodeLabel("clock-margin-start", "水平偏移"),
            value = marginStart,
            range = -100f..100f,
            unit = "dp",
            enabled = isCustom,
            onChange = { v ->
                marginStart = v
                putSecInt(context, KEY_MARGIN_START, v.roundToInt())
            },
        ),
    )

    val behaviorNodes = listOf(
        PrismNode.Toggle(
            label = NodeLabel("clock-aod-anim", "息屏唤醒过渡动画", "AOD 与锁屏切换时的时钟动画"),
            checked = aodAnim,
            onChange = { checked ->
                aodAnim = checked
                warnWriteFailure(putSecInt(context, KEY_AOD_ANIM, if (checked) 1 else 0))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("clock-wobble", "充电弹性抖动", "接入电源时时钟轻微弹性反馈"),
            checked = wobbleCharge,
            onChange = { checked ->
                wobbleCharge = checked
                warnWriteFailure(putSecInt(context, KEY_WOBBLE_CHARGE, if (checked) 1 else 0))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("ls-battery-info", "锁屏充电信息", "充电时显示电压、电流与温度"),
            checked = batteryInfo,
            onChange = { checked ->
                batteryInfo = checked
                warnWriteFailure(putSysInt(context, SYS_LS_BATTERY_INFO, if (checked) 1 else 0))
            },
        ),
        PrismNode.Toggle(
            label = NodeLabel("ls-fp-ripple", "指纹解锁波纹", "解锁瞬间显示光晕波纹"),
            checked = fpRipple,
            onChange = { checked ->
                fpRipple = checked
                warnWriteFailure(putSysInt(context, SYS_FINGERPRINT_RIPPLE, if (checked) 1 else 0))
            },
        ),
        PrismNode.Choice(
            label = NodeLabel("ls-timeout", "锁屏亮屏超时", "锁屏界面无操作后自动息屏时间"),
            options = TIMEOUT_LABELS,
            selected = TIMEOUT_VALUES.indexOf(lsTimeout).coerceAtLeast(0),
            onSelect = { idx ->
                val sec = TIMEOUT_VALUES.getOrElse(idx) { 0 }
                lsTimeout = sec
                warnWriteFailure(putSysInt(context, SYS_LS_TIMEOUT, sec))
            },
        ),
    )

    val linkNodes = listOf(
        PrismNode.Action(
            label = NodeLabel("open-prism-studio", "液态玻璃与灵动动效", "在 Prism Studio 调节字形液态玻璃与解锁飞行曲线"),
            invoke = {
                runCatching {
                    context.startActivity(
                        Intent().setComponent(
                            ComponentName("org.prismengine.studio", "org.prismengine.studio.StudioActivity")
                        )
                    )
                }.onFailure {
                    Toast.makeText(context, "未安装 Aurora Prism Studio", Toast.LENGTH_SHORT).show()
                }
            },
        ),
        PrismNode.Action(
            label = NodeLabel("open-depth-wallpaper", "景深壁纸", "管理锁屏人物前景与时钟遮挡"),
            invoke = { context.startActivity(Intent(context, DepthWallpaperActivity::class.java)) },
        ),
        PrismNode.Action(
            label = NodeLabel("open-ls-weather", "锁屏天气", "配置天气源与锁屏天气字段"),
            invoke = { context.startActivity(Intent(context, LockscreenWeatherSettingsActivity::class.java)) },
        ),
        PrismNode.Action(
            label = NodeLabel("open-aod-wallpaper", "息屏显示壁纸", "配置 AOD 息屏壁纸"),
            invoke = { context.startActivity(Intent(context, AodWallpaperSettingsActivity::class.java)) },
        ),
    )

    val collections = listOf(
        PrismCollection("preview", null, listOf(previewNode), CollectionRole.PrimaryControls),
        PrismCollection("clock-style", "时钟样式", styleNodes, CollectionRole.PrimaryControls),
        PrismCollection("clock-color", "配色与内容", colorNodes, CollectionRole.PrimaryControls),
        PrismCollection("clock-layout", "尺寸与位置", layoutNodes, CollectionRole.PrimaryControls),
        PrismCollection("ls-behavior", "锁屏动画与行为", behaviorNodes, CollectionRole.PrimaryControls),
        PrismCollection("ls-links", "关联能力", linkNodes, CollectionRole.PrimaryControls),
    )

    PrismHost(
        shell = PrismShell(
            title = "锁屏编辑",
            sections = listOf(PrismSection("lockscreen", "锁屏编辑", "", collections)),
            selectedSection = "lockscreen",
            onSelectSection = {},
            commands = listOf(
                PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp),
            ),
        ),
        archetype = archetype,
    )
}

@Composable
private fun LockscreenPreviewBanner(
    wallpaper: Bitmap?,
    clockStyle: Int,
    hideClock: Boolean,
    sizeScale: Float,
    opacity: Float,
    marginTop: Float,
    marginStart: Float,
    colorMode: String,
    customColor: Int,
    context: Context,
) {
    val now = remember { System.currentTimeMillis() }
    val timeText = remember(now) {
        DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "hh:mm", now).toString()
    }
    val dateText = remember(now) {
        SimpleDateFormat("M月d日 EEEE", Locale.getDefault()).format(Date(now))
    }
    val displayColor = when (colorMode) {
        "custom" -> Color(customColor)
        "accent" -> MaterialTheme.colorScheme.primary
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1A233A), Color(0xFF2B1E3E), Color(0xFF142A36))
                )
            ),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
        }
        if (!hideClock) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .padding(top = (14f + marginTop * 0.45f).dp)
                    .offset(x = (marginStart * 0.4f).dp)
                    .alpha((opacity / 100f).coerceIn(0.15f, 1f)),
            ) {
                Text(
                    text = dateText,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = timeText,
                    color = displayColor,
                    fontSize = (54f * (sizeScale / 100f)).coerceIn(28f, 78f).sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (clockStyle == 0) "默认 / 灵动时钟" else "自定义表盘 #$clockStyle",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 11.sp,
                )
            }
        }
    }
}
