/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.penguin.dex

import android.app.ActivityManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.UserManager
import android.provider.Settings
import android.view.Display
import android.view.WindowManagerGlobal

/** The connected screens running a DeX desktop, as the window manager decides them. */
fun dexDisplays(context: Context): List<Display> {
    if (context.userId != ActivityManager.getCurrentUser() ||
        !context.getSystemService(UserManager::class.java).isUserUnlocked ||
        Settings.Secure.getInt(context.contentResolver,
            Settings.Secure.UWU_EXTERNAL_DESKTOP_ENABLED, 0) == 0 ||
        Settings.Secure.getInt(context.contentResolver, Settings.Secure.MIRROR_BUILT_IN_DISPLAY, 0) != 0
    ) return emptyList()

    val wm = WindowManagerGlobal.getWindowManagerService() ?: return emptyList()
    return context.getSystemService(DisplayManager::class.java).displays.filter {
        it.displayId != Display.DEFAULT_DISPLAY &&
            (it.flags and (Display.FLAG_PRIVATE or Display.FLAG_TRUSTED)) == Display.FLAG_TRUSTED &&
            it.canHostTasks() &&
            runCatching { wm.isEligibleForDesktopMode(it.displayId) }.getOrDefault(false)
    }
}
