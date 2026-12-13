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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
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

private val EVENT_ITEMS = listOf(
    "media" to "媒体播放与控制",
    "notification" to "新消息通知卡片",
    "call" to "通话状态",
    "audio_recording" to "录音状态",
    "timer" to "倒计时",
    "stopwatch" to "秒表",
    "alarm" to "闹钟提醒",
    "charging" to "充电与电量信息",
    "bluetooth" to "蓝牙设备连接与耳机电量",
    "hotspot" to "个人热点",
    "ringer" to "响铃/静音模式切换",
    "vpn" to "VPN 连接状态",
    "clipboard" to "剪贴板复制提示",
    "torch" to "手电筒控制",
    "promoted_ongoing" to "实时活动通知",
    "sports" to "赛事实时比分",
    "app_switch" to "快速应用切换历史",
    "biometric_unlock" to "生物识别解锁反馈",
)

class DynamicBarSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                DynamicBarSettingsScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private fun getDbInt(context: Context, key: String, def: Int): Int =
    Settings.Secure.getIntForUser(context.contentResolver, key, def, UserHandle.myUserId())

private fun putDbInt(context: Context, key: String, value: Int) {
    Settings.Secure.putIntForUser(context.contentResolver, key, value, UserHandle.myUserId())
}

private fun readDisabledEvents(context: Context): Set<String> {
    val raw = Settings.Secure.getStringForUser(
        context.contentResolver,
        "ax_dynamic_bar_events",
        UserHandle.myUserId(),
    ) ?: return emptySet()
    return runCatching {
        val arr = JSONArray(raw)
        buildSet {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i)
                if (s.isNotBlank()) add(s)
            }
        }
    }.getOrDefault(emptySet())
}

private fun writeDisabledEvents(context: Context, disabled: Set<String>) {
    val arr = JSONArray()
    disabled.sorted().forEach { arr.put(it) }
    Settings.Secure.putStringForUser(
        context.contentResolver,
        "ax_dynamic_bar_events",
        arr.toString(),
        UserHandle.myUserId(),
    )
}

@Composable
private fun DynamicBarSettingsScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    var enabled by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_enabled", 0) != 0) }
    var keyguardEnabled by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_keyguard_enabled", 1) != 0) }
    var kgBatteryMode by remember { mutableIntStateOf(getDbInt(context, "ax_dynamic_bar_keyguard_battery_chip_mode", 1).coerceIn(0, 2)) }
    var cardStyle by remember { mutableIntStateOf(getDbInt(context, "ax_dynamic_bar_card_style", 3).coerceIn(0, 3)) }
    var centerIsland by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_center_island", 0) != 0) }
    var chipMorph by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_chip_morph", 1) != 0) }
    var haptics by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_haptics", 1) != 0) }
    var compactNotif by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_compact_notifications", 1) != 0) }

    var lyricsEnabled by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_lyrics", 1) != 0) }
    var lyricsLang by remember { mutableIntStateOf(getDbInt(context, "ax_dynamic_bar_lyrics_language", 0).coerceIn(0, 2)) }
    var lyricsTranslate by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_lyrics_online_translation", 0) != 0) }
    var lyricsKeepOn by remember { mutableStateOf(getDbInt(context, "ax_dynamic_bar_lyrics_keep_screen_on", 0) != 0) }

    var disabledEvents by remember { mutableStateOf(readDisabledEvents(context)) }

    val collections = listOf(
        PrismCollection(
            "db-main",
            "动态栏核心与外观",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("db-on", "启用动态栏 (Dynamic Bar)", "在状态栏与锁屏以灵动胶囊和可交互卡片承接实时事件"),
                    checked = enabled,
                    onChange = { v ->
                        enabled = v
                        putDbInt(context, "ax_dynamic_bar_enabled", if (v) 1 else 0)
                    },
                ),
                PrismNode.Choice(
                    label = NodeLabel("db-style", "展开卡片材质", "支持 Prism 引擎液态玻璃实时联动"),
                    options = listOf("磨砂玻璃", "通知栏色调", "深邃纯黑", "Prism 液态玻璃"),
                    selected = cardStyle,
                    onSelect = { idx ->
                        cardStyle = idx
                        putDbInt(context, "ax_dynamic_bar_card_style", idx)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-center", "居中挖孔灵动岛模式", "在居中前置挖孔周围以黑底灵动岛形式展开"),
                    checked = centerIsland,
                    onChange = { v ->
                        centerIsland = v
                        putDbInt(context, "ax_dynamic_bar_center_island", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-morph", "胶囊平滑形变动画", "胶囊展开与收起时启用弹性形变过渡"),
                    checked = chipMorph,
                    onChange = { v ->
                        chipMorph = v
                        putDbInt(context, "ax_dynamic_bar_chip_morph", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-haptics", "交互触感反馈", "点击、滑动和展开动态栏卡片时触发细腻震动"),
                    checked = haptics,
                    onChange = { v ->
                        haptics = v
                        putDbInt(context, "ax_dynamic_bar_haptics", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-compact-notif", "紧凑通知胶囊", "新消息以精简横幅呈现，点击可展开完整卡片"),
                    checked = compactNotif,
                    onChange = { v ->
                        compactNotif = v
                        putDbInt(context, "ax_dynamic_bar_compact_notifications", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
            ),
        ),
        PrismCollection(
            "db-keyguard",
            "锁屏与歌词",
            listOf(
                PrismNode.Toggle(
                    label = NodeLabel("db-kg", "锁屏动态栏胶囊", "在锁屏底部显示可展开的媒体与实时活动胶囊"),
                    checked = keyguardEnabled,
                    onChange = { v ->
                        keyguardEnabled = v
                        putDbInt(context, "ax_dynamic_bar_keyguard_enabled", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("db-kg-bat", "锁屏电量胶囊模式"),
                    options = listOf("隐藏", "仅充电时显示", "始终显示"),
                    selected = kgBatteryMode,
                    onSelect = { idx ->
                        kgBatteryMode = idx
                        putDbInt(context, "ax_dynamic_bar_keyguard_battery_chip_mode", idx)
                    },
                    enabled = enabled && keyguardEnabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-lyrics", "媒体卡片实时歌词", "在展开的音乐卡片中同步显示逐行歌词"),
                    checked = lyricsEnabled,
                    onChange = { v ->
                        lyricsEnabled = v
                        putDbInt(context, "ax_dynamic_bar_lyrics", if (v) 1 else 0)
                    },
                    enabled = enabled,
                ),
                PrismNode.Choice(
                    label = NodeLabel("db-lyrics-lang", "歌词语言显示"),
                    options = listOf("原词", "罗马音", "翻译歌词"),
                    selected = lyricsLang,
                    onSelect = { idx ->
                        lyricsLang = idx
                        putDbInt(context, "ax_dynamic_bar_lyrics_language", idx)
                    },
                    enabled = enabled && lyricsEnabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-lyrics-trans", "启用在线歌词翻译"),
                    checked = lyricsTranslate,
                    onChange = { v ->
                        lyricsTranslate = v
                        putDbInt(context, "ax_dynamic_bar_lyrics_online_translation", if (v) 1 else 0)
                    },
                    enabled = enabled && lyricsEnabled,
                ),
                PrismNode.Toggle(
                    label = NodeLabel("db-lyrics-wake", "歌词展开时保持亮屏"),
                    checked = lyricsKeepOn,
                    onChange = { v ->
                        lyricsKeepOn = v
                        putDbInt(context, "ax_dynamic_bar_lyrics_keep_screen_on", if (v) 1 else 0)
                    },
                    enabled = enabled && lyricsEnabled,
                ),
            ),
        ),
        PrismCollection(
            "db-events",
            "支持的实时事件类型",
            EVENT_ITEMS.map { (id, title) ->
                PrismNode.Toggle(
                    label = NodeLabel("db-ev-$id", title),
                    checked = id !in disabledEvents,
                    onChange = { on ->
                        val next = if (on) disabledEvents - id else disabledEvents + id
                        disabledEvents = next
                        writeDisabledEvents(context, next)
                    },
                    enabled = enabled,
                )
            },
        ),
    )

    PrismHost(
        shell = PrismShell(
            title = "动态栏",
            sections = listOf(PrismSection("dynamic-bar", "动态栏", "", collections)),
            selectedSection = "dynamic-bar",
            onSelectSection = {},
            commands = listOf(PrismNode.Action(NodeLabel("back", "返回"), onNavigateUp)),
        ),
        archetype = archetype,
    )
}
