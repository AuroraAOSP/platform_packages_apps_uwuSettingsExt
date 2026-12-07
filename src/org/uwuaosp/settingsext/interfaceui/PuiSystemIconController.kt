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

package org.uwuaosp.settingsext.interfaceui

import android.content.Context
import android.content.om.OverlayIdentifier
import android.content.om.OverlayInfo
import android.content.om.OverlayManager
import android.content.om.OverlayManagerTransaction
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class SystemIconStyle {
    DEFAULT,
    PUI,
}

internal class PuiSystemIconController(context: Context) {
    private val context = context.applicationContext
    private val overlayManager = context.getSystemService(OverlayManager::class.java)

    fun activeStyle(): SystemIconStyle {
        val enabled =
            Settings.Secure.getIntForUser(
                context.contentResolver,
                SETTING_STYLE,
                0,
                UserHandle.myUserId(),
            ) == 1
        return if (enabled) SystemIconStyle.PUI else SystemIconStyle.DEFAULT
    }

    suspend fun setStyle(style: SystemIconStyle): Boolean =
        withContext(Dispatchers.IO) {
            val enabled = style == SystemIconStyle.PUI
            val userId = UserHandle.myUserId()
            val user = UserHandle.of(userId)
            val transaction = OverlayManagerTransaction.Builder()
            var compatibleCount = 0
            var requestCount = 0

            try {
                OVERLAY_PACKAGES.forEach { packageName ->
                    val info = overlayManager.getOverlayInfo(packageName, user) ?: return@forEach
                    if (
                        !info.isMutable ||
                            (info.state != OverlayInfo.STATE_DISABLED &&
                                info.state != OverlayInfo.STATE_ENABLED)
                    ) {
                        return@forEach
                    }
                    compatibleCount++
                    if (info.isEnabled != enabled) {
                        transaction.setEnabled(OverlayIdentifier(packageName), enabled, userId)
                        requestCount++
                    }
                }

                check(compatibleCount > 0) { "No compatible PUI system icon overlays are installed" }
                if (requestCount > 0) overlayManager.commit(transaction.build())
                Settings.Secure.putIntForUser(
                    context.contentResolver,
                    SETTING_STYLE,
                    if (enabled) 1 else 0,
                    userId,
                )
            } catch (exception: RuntimeException) {
                Log.e(TAG, "Unable to update PUI system icon overlays", exception)
                return@withContext false
            }
        }

    private companion object {
        const val TAG = "PuiSystemIconController"
        const val SETTING_STYLE = "uwu_pui_system_icon_style"

        val OVERLAY_PACKAGES =
            arrayOf(
                "org.uwuaosp.overlay.pui.settings.app_details",
                "org.uwuaosp.overlay.pui.framework.app_controls",
                "org.uwuaosp.overlay.pui.systemui.media_qs",
                "org.uwuaosp.overlay.pui.settings.media_devices",
                "org.uwuaosp.overlay.pui.framework.platform_logo",
                "org.uwuaosp.overlay.pui.framework.qs",
                "org.uwuaosp.overlay.pui.framework.status",
                "org.uwuaosp.overlay.pui.systemui.brightness",
                "org.uwuaosp.overlay.pui.systemui.bubbles",
                "org.uwuaosp.overlay.pui.settings.dark_theme",
                "org.uwuaosp.overlay.pui.systemui.fingerprint",
                "org.uwuaosp.overlay.pui.systemui.keyguard_lock",
                "org.uwuaosp.overlay.pui.systemui.wifi_disconnected",
                "org.uwuaosp.overlay.pui.systemui.one_handed",
                "org.uwuaosp.overlay.pui.framework.power_menu",
                "org.uwuaosp.overlay.pui.systemui.power_menu",
                "org.uwuaosp.overlay.pui.systemui.privacy",
                "org.uwuaosp.overlay.pui.settings.permissions",
                "org.uwuaosp.overlay.pui.framework.signal",
                "org.uwuaosp.overlay.pui.systemui.mobile_signal",
                "org.uwuaosp.overlay.pui.systemui.mobile_type_size",
                "org.uwuaosp.overlay.pui.systemui.mobile_type",
                "org.uwuaosp.overlay.pui.systemui.call_indicators",
                "org.uwuaosp.overlay.pui.launcher.navigation",
                "org.uwuaosp.overlay.pui.systemui.keyguard_shortcuts",
                "org.uwuaosp.overlay.pui.systemui.qs",
                "org.uwuaosp.overlay.pui.systemui.screen_record",
                "org.uwuaosp.overlay.pui.systemui.status",
                "org.uwuaosp.overlay.pui.systemui.volume",
                "org.uwuaosp.overlay.pui.systemui.qs_extra",
                "org.uwuaosp.overlay.pui.systemui.ringer",
                "org.uwuaosp.overlay.pui.settings.private_dns",
                "org.uwuaosp.overlay.pui.framework.usb",
                "org.uwuaosp.overlay.pui.systemui.qs_utilities",
                "org.uwuaosp.overlay.pui.settings.icons",
                "org.uwuaosp.overlay.pui.settings.category_icons",
                "org.uwuaosp.overlay.pui.settings.connectivity",
                "org.uwuaosp.overlay.pui.launcher.icons",
                "org.uwuaosp.overlay.pui.settings.uwu_features",
                "org.uwuaosp.overlay.pui.settingsext.icons",
                "org.uwuaosp.overlay.pui.systemui.uwu_features",
                "org.uwuaosp.overlay.pui.framework.battery_paths",
                "org.uwuaosp.overlay.pui.systemui.battery",
            )
    }
}
