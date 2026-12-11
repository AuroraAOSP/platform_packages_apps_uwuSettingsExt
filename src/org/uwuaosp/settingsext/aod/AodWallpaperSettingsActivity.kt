// SPDX-License-Identifier: Apache-2.0
package org.uwuaosp.settingsext.aod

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.prismengine.core.BaselineMd3eArchetype
import org.prismengine.core.CollectionRole
import org.prismengine.core.NodeLabel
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

/**
 * Ambient AOD Wallpaper settings expressed in Prism semantic primitives.
 * Writes `aurora_aod_wallpaper_enabled`, `aurora_aod_wallpaper_dim`, and
 * `aurora_aod_wallpaper_gain` in `Settings.Secure` (user explicit choice takes
 * precedence over active `.prism` theme pack `system/motion.json` `ambientAod`).
 */
class AodWallpaperSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                AodWallpaperScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private const val KEY_ENABLED = "aurora_aod_wallpaper_enabled"
private const val KEY_DIM = "aurora_aod_wallpaper_dim"
private const val KEY_GAIN = "aurora_aod_wallpaper_gain"

private fun secureFlag(context: Context, key: String, default: Boolean): Boolean =
    Settings.Secure.getIntForUser(
        context.contentResolver,
        key,
        if (default) 1 else 0,
        UserHandle.myUserId(),
    ) != 0

private fun writeSecureFlag(context: Context, key: String, value: Boolean) {
    Settings.Secure.putIntForUser(
        context.contentResolver,
        key,
        if (value) 1 else 0,
        UserHandle.myUserId(),
    )
}

@Composable
private fun AodWallpaperScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    var enabled by remember(context) { mutableStateOf(secureFlag(context, KEY_ENABLED, false)) }
    var dim by remember(context) { mutableStateOf(secureFlag(context, KEY_DIM, true)) }
    var gain by remember(context) { mutableStateOf(secureFlag(context, KEY_GAIN, true)) }
    var screenOffAnim by remember(context) {
        mutableStateOf(secureFlag(context, "aurora_aod_screen_off_animation", true))
    }
    var autoBrightness by remember(context) {
        mutableStateOf(secureFlag(context, "aurora_aod_auto_brightness", true))
    }
    var dimPercent by remember(context) {
        mutableStateOf(
            Settings.Secure.getIntForUser(
                context.contentResolver, "aurora_aod_dim_percent", 33, UserHandle.myUserId()
            ).coerceIn(10, 80).toFloat()
        )
    }
    var activeTimeoutSec by remember(context) {
        mutableStateOf(
            Settings.Secure.getIntForUser(
                context.contentResolver, "aurora_aod_active_timeout_sec", 10, UserHandle.myUserId()
            ).coerceIn(3, 60).toFloat()
        )
    }
    var liftToShow by remember(context) {
        mutableStateOf(secureFlag(context, "aurora_aod_lift_to_show", true))
    }
    var aliveAodClock by remember(context) {
        mutableStateOf(secureFlag(context, "aurora_alive_aod_clock_enabled", true))
    }
    var systemAodWallpaper by remember(context) {
        mutableStateOf(secureFlag(context, Settings.Secure.DOZE_ALWAYS_ON_WALLPAPER_ENABLED, false))
    }
    var burnInMaxSessionMin by remember(context) {
        mutableStateOf(
            Settings.Secure.getIntForUser(
                context.contentResolver, "aurora_oled_burnin_care_max_session_min", 10, UserHandle.myUserId()
            ).coerceIn(1, 60).toFloat()
        )
    }

    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    val screenOffAnimToggle = PrismNode.Toggle(
        label = NodeLabel(
            "aod-screen-off-anim",
            "非常亮熄屏显示动画",
            "关闭屏幕常亮时，按电源键仍保留完整熄屏动画与短暂熄屏显示，超时后直接彻底熄屏",
        ),
        checked = screenOffAnim,
        onChange = { checked ->
            screenOffAnim = checked
            writeSecureFlag(context, "aurora_aod_screen_off_animation", checked)
        },
    )

    val master = PrismNode.Toggle(
        label = NodeLabel(
            "aod-wallpaper-master",
            stringResource(R.string.aod_wallpaper_enable_title),
            stringResource(R.string.aod_wallpaper_enable_summary),
        ),
        checked = enabled,
        enabled = true,
        onChange = { checked ->
            enabled = checked
            writeSecureFlag(context, KEY_ENABLED, checked)
        },
    )

    val dimToggle = PrismNode.Toggle(
        label = NodeLabel(
            "aod-wallpaper-dim",
            stringResource(R.string.aod_wallpaper_dim_title),
            stringResource(R.string.aod_wallpaper_dim_summary),
        ),
        checked = dim,
        enabled = enabled,
        onChange = { checked ->
            dim = checked
            writeSecureFlag(context, KEY_DIM, checked)
        },
    )

    val gainToggle = PrismNode.Toggle(
        label = NodeLabel(
            "aod-wallpaper-gain",
            stringResource(R.string.aod_wallpaper_gain_title),
            stringResource(R.string.aod_wallpaper_gain_summary),
        ),
        checked = gain,
        enabled = enabled,
        onChange = { checked ->
            gain = checked
            writeSecureFlag(context, KEY_GAIN, checked)
        },
    )

    val autoBrightnessToggle = PrismNode.Toggle(
        label = NodeLabel("aod-auto-brightness", "环境光自适应熄屏亮度", "根据当前环境光平滑调节熄屏显示亮度"),
        checked = autoBrightness,
        onChange = { checked ->
            autoBrightness = checked
            writeSecureFlag(context, "aurora_aod_auto_brightness", checked)
        },
    )

    val dimPercentSlider = PrismNode.Slider(
        label = NodeLabel("aod-dim-percent", "熄屏亮度比例", "息屏活跃期目标亮度占比（默认 33%）"),
        value = dimPercent,
        range = 10f..80f,
        unit = "%",
        onChange = { v ->
            dimPercent = v
            Settings.Secure.putIntForUser(
                context.contentResolver, "aurora_aod_dim_percent", Math.round(v), UserHandle.myUserId()
            )
        },
    )

    val timeoutSlider = PrismNode.Slider(
        label = NodeLabel("aod-active-timeout", "熄屏显示活跃时长", "超时后常亮模式降亮度，非常亮模式直接熄屏"),
        value = activeTimeoutSec,
        range = 3f..60f,
        unit = "秒",
        onChange = { v ->
            activeTimeoutSec = v
            Settings.Secure.putIntForUser(
                context.contentResolver, "aurora_aod_active_timeout_sec", Math.round(v), UserHandle.myUserId()
            )
        },
    )

    val liftToggle = PrismNode.Toggle(
        label = NodeLabel("aod-lift-to-show", "抬手唤醒熄屏显示", "拿起手机时平滑亮起熄屏显示"),
        checked = liftToShow,
        onChange = { checked ->
            liftToShow = checked
            writeSecureFlag(context, "aurora_aod_lift_to_show", checked)
        },
    )

    val aliveClockToggle = PrismNode.Toggle(
        label = NodeLabel("aod-alive-clock", "Alive 熄屏时钟", "配合 Alive 动态壁纸在熄屏时显示专属时钟"),
        checked = aliveAodClock,
        onChange = { checked ->
            aliveAodClock = checked
            writeSecureFlag(context, "aurora_alive_aod_clock_enabled", checked)
        },
    )

    val sysAodWallpaperToggle = PrismNode.Toggle(
        label = NodeLabel("aod-sys-wallpaper", "系统息屏壁纸显示", "在熄屏显示中保留锁屏壁纸图层"),
        checked = systemAodWallpaper,
        onChange = { checked ->
            systemAodWallpaper = checked
            writeSecureFlag(context, Settings.Secure.DOZE_ALWAYS_ON_WALLPAPER_ENABLED, checked)
        },
    )

    val burnInSessionSlider = PrismNode.Slider(
        label = NodeLabel("aod-burnin-session", "OLED 防烧屏单次最长时长", "防烧屏任务单次运行上限"),
        value = burnInMaxSessionMin,
        range = 1f..60f,
        unit = "分钟",
        onChange = { v ->
            burnInMaxSessionMin = v
            Settings.Secure.putIntForUser(
                context.contentResolver, "aurora_oled_burnin_care_max_session_min", Math.round(v), UserHandle.myUserId()
            )
        },
    )

    val collections = listOf(
        PrismCollection(
            id = "aod-behavior",
            title = "熄屏显示行为与超时",
            nodes = listOf(screenOffAnimToggle, timeoutSlider, liftToggle),
            role = CollectionRole.PrimaryControls,
        ),
        PrismCollection(
            id = "aod-brightness",
            title = "亮度与防烧屏",
            nodes = listOf(autoBrightnessToggle, dimPercentSlider, burnInSessionSlider),
            role = CollectionRole.PrimaryControls,
        ),
        PrismCollection(
            id = "aod-wallpaper-main",
            title = stringResource(R.string.aod_wallpaper_category_main),
            nodes = listOf(master, sysAodWallpaperToggle, aliveClockToggle),
            role = CollectionRole.PrimaryControls,
        ),
        PrismCollection(
            id = "aod-wallpaper-tuning",
            title = stringResource(R.string.aod_wallpaper_category_tuning),
            nodes = listOf(dimToggle, gainToggle),
            role = CollectionRole.PrimaryControls,
        ),
    )

    val title = stringResource(R.string.aod_wallpaper_title)
    PrismHost(
        shell = PrismShell(
            title = title,
            sections = listOf(PrismSection("aod_wallpaper", title, "", collections)),
            selectedSection = "aod_wallpaper",
            onSelectSection = {},
            commands = listOf(
                PrismNode.Action(NodeLabel("back", stringResource(R.string.app_name)), onNavigateUp),
            ),
        ),
        archetype = archetype,
    )
}
