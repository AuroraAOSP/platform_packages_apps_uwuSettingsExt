/*
 * SPDX-FileCopyrightText: The uwuAOSP Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.interfaceui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PuiSystemIconRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val controller = PuiSystemIconController(context)
        if (controller.activeStyle() != SystemIconStyle.PUI) return

        // The saved style survives an OTA even when the overlay package names change.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                controller.setStyle(SystemIconStyle.PUI)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
