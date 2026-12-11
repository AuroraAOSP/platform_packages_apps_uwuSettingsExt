/*
 * Copyright (C) 2026 The uwuAOSP Project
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

package org.uwuaosp.settingsext.weather

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.widget.Toast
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
 * Lock-screen weather settings.
 *
 * The page only writes the keys SystemUI's `WeatherViewController` already reads, so it adds an
 * entry point without inventing a second configuration channel:
 * `lockscreen_weather_enabled`, `lockscreen_weather_location`, `lockscreen_weather_text`,
 * `lockscreen_weather_wind_info`, `lockscreen_weather_humidity_info` (all `Settings.System`) and
 * `custom_clock_weather` (`Settings.Secure`, applied only while a custom clock is active).
 *
 * The surface is expressed as Prism semantic primitives (PrismShell / PrismCollection / PrismNode)
 * so the active `.prism` archetype owns layout and interaction, per
 * `PrismEngine docs/prism-engine-architecture.md` §3.1. The legacy hand-rolled
 * SettingsScaffold/PreferenceRow composition is retired here on purpose: mixing two造型 languages
 * on one page is exactly the inconsistency this pilot is meant to remove.
 */
class LockscreenWeatherSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                LockscreenWeatherScreen(onNavigateUp = ::finish)
            }
        }
    }
}

private const val KEY_ENABLED = "lockscreen_weather_enabled"
private const val KEY_CITY = "lockscreen_weather_location"
private const val KEY_TEXT = "lockscreen_weather_text"
private const val KEY_WIND = "lockscreen_weather_wind_info"
private const val KEY_HUMIDITY = "lockscreen_weather_humidity_info"
private const val KEY_CUSTOM_CLOCK_WEATHER = "custom_clock_weather"

internal const val OMNIJAWS_PACKAGE = "org.omnirom.omnijaws"
private const val OMNIJAWS_SETTINGS = "org.omnirom.omnijaws.SettingsActivity"

private fun systemFlag(context: Context, key: String, default: Boolean): Boolean =
    Settings.System.getIntForUser(
        context.contentResolver,
        key,
        if (default) 1 else 0,
        UserHandle.myUserId(),
    ) != 0

private fun writeSystemFlag(context: Context, key: String, value: Boolean) {
    Settings.System.putIntForUser(
        context.contentResolver,
        key,
        if (value) 1 else 0,
        UserHandle.myUserId(),
    )
}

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

/** Mirrors `WeatherViewController.enabledDefault()`: on unless the key was written or uninstalled. */
private fun readEnabled(context: Context): Boolean {
    val cr = context.contentResolver
    if (Settings.System.getString(cr, KEY_ENABLED) != null) return systemFlag(context, KEY_ENABLED, false)
    if (Settings.Secure.getString(cr, KEY_ENABLED) != null) return secureFlag(context, KEY_ENABLED, false)
    return isProviderInstalled(context)
}

private fun isProviderInstalled(context: Context): Boolean = runCatching {
    context.packageManager.getApplicationInfo(OMNIJAWS_PACKAGE, 0)
}.isSuccess

@Composable
private fun LockscreenWeatherScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val providerInstalled = remember(context) { isProviderInstalled(context) }

    var enabled by remember(context) { mutableStateOf(readEnabled(context)) }
    var showCity by remember(context) { mutableStateOf(systemFlag(context, KEY_CITY, false)) }
    var showText by remember(context) { mutableStateOf(systemFlag(context, KEY_TEXT, true)) }
    var showWind by remember(context) { mutableStateOf(systemFlag(context, KEY_WIND, false)) }
    var showHumidity by remember(context) { mutableStateOf(systemFlag(context, KEY_HUMIDITY, false)) }
    var customClockWeather by remember(context) {
        mutableStateOf(secureFlag(context, KEY_CUSTOM_CLOCK_WEATHER, true))
    }

    val updates = remember(context.applicationContext) {
        PrismThemePublication.observe(context.applicationContext)
    }
    val snapshot by updates.collectAsState(initial = PackSnapshot())
    val archetype = remember(snapshot, context.packageName) {
        runCatching { snapshot.archetype(context.packageName) }.getOrDefault(BaselineMd3eArchetype)
    }

    val provider = PrismNode.Action(
        label = NodeLabel(
            "weather-provider",
            stringResource(R.string.settings_ext_weather_provider_title),
            if (providerInstalled) {
                stringResource(R.string.settings_ext_weather_provider_summary)
            } else {
                stringResource(R.string.settings_ext_weather_no_provider)
            },
        ),
        invoke = {
            if (!providerInstalled) {
                Toast.makeText(
                    context,
                    R.string.settings_ext_weather_no_provider,
                    Toast.LENGTH_SHORT,
                ).show()
            } else {
                runCatching {
                    context.startActivity(
                        Intent().setClassName(OMNIJAWS_PACKAGE, OMNIJAWS_SETTINGS),
                    )
                }.onFailure {
                    Toast.makeText(
                        context,
                        R.string.settings_ext_weather_provider_open_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        },
    )

    val master = PrismNode.Toggle(
        label = NodeLabel(
            "weather-enabled",
            stringResource(R.string.settings_ext_weather_master_title),
            stringResource(R.string.settings_ext_weather_master_summary),
        ),
        checked = enabled,
        enabled = providerInstalled,
        onChange = { checked ->
            enabled = checked
            writeSystemFlag(context, KEY_ENABLED, checked)
        },
    )

    val contentEnabled = providerInstalled && enabled
    val city = PrismNode.Toggle(
        label = NodeLabel(
            "weather-city",
            stringResource(R.string.settings_ext_weather_city_title),
            stringResource(R.string.settings_ext_weather_city_summary),
        ),
        checked = showCity,
        enabled = contentEnabled,
        onChange = { checked ->
            showCity = checked
            writeSystemFlag(context, KEY_CITY, checked)
        },
    )
    val text = PrismNode.Toggle(
        label = NodeLabel(
            "weather-text",
            stringResource(R.string.settings_ext_weather_text_title),
            stringResource(R.string.settings_ext_weather_text_summary),
        ),
        checked = showText,
        enabled = contentEnabled,
        onChange = { checked ->
            showText = checked
            writeSystemFlag(context, KEY_TEXT, checked)
        },
    )
    val wind = PrismNode.Toggle(
        label = NodeLabel(
            "weather-wind",
            stringResource(R.string.settings_ext_weather_wind_title),
        ),
        checked = showWind,
        enabled = contentEnabled,
        onChange = { checked ->
            showWind = checked
            writeSystemFlag(context, KEY_WIND, checked)
        },
    )
    val humidity = PrismNode.Toggle(
        label = NodeLabel(
            "weather-humidity",
            stringResource(R.string.settings_ext_weather_humidity_title),
        ),
        checked = showHumidity,
        enabled = contentEnabled,
        onChange = { checked ->
            showHumidity = checked
            writeSystemFlag(context, KEY_HUMIDITY, checked)
        },
    )

    val customClock = PrismNode.Toggle(
        label = NodeLabel(
            "weather-custom-clock",
            stringResource(R.string.settings_ext_weather_custom_clock_title),
            stringResource(R.string.settings_ext_weather_custom_clock_summary),
        ),
        checked = customClockWeather,
        enabled = providerInstalled && enabled,
        onChange = { checked ->
            customClockWeather = checked
            writeSecureFlag(context, KEY_CUSTOM_CLOCK_WEATHER, checked)
        },
    )

    val collections = listOf(
        PrismCollection(
            id = "source",
            title = stringResource(R.string.settings_ext_weather_category_source),
            nodes = listOf(provider, master),
            role = CollectionRole.PrimaryControls,
        ),
        PrismCollection(
            id = "content",
            title = stringResource(R.string.settings_ext_weather_category_content),
            nodes = listOf(city, text, wind, humidity),
            role = CollectionRole.PrimaryControls,
        ),
        PrismCollection(
            id = "clock",
            title = stringResource(R.string.settings_ext_weather_category_clock),
            nodes = listOf(customClock),
            role = CollectionRole.PrimaryControls,
        ),
    )

    val title = stringResource(R.string.settings_ext_weather_title)
    PrismHost(
        shell = PrismShell(
            title = title,
            sections = listOf(PrismSection("weather", title, "", collections)),
            selectedSection = "weather",
            onSelectSection = {},
            commands = listOf(
                PrismNode.Action(NodeLabel("back", stringResource(R.string.app_name)), onNavigateUp),
            ),
        ),
        archetype = archetype,
    )
}
