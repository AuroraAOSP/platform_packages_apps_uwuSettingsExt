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

package org.uwuaosp.settingsext.moment;

import android.content.Context;
import android.provider.Settings;

import com.android.internal.policy.MomentArcGestureConfig;

import org.uwuaosp.settingsext.util.SettingsUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

public final class MomentSecureSettings {
    private MomentSecureSettings() {
    }

    public static void disableAll(Context context) {
        setEnabled(context, false);
        setArcGestureEnabled(context, false);
        setNavHandleDoubleTapEnabled(context, false);
        setNotificationClickEnabled(context, false);
        setNotificationClickPortraitEnabled(context, false);
        setNotificationClickLandscapeEnabled(context, false);
        setAppJumpEnabled(context, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(context, Settings.Secure.MOMENT_ENABLED, enabled);
    }

    public static boolean isEnabled(Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(
                context, Settings.Secure.MOMENT_ENABLED, defaultValue);
    }

    public static boolean isAppJumpEnabled(Context context) {
        return SettingsUtils.getSecureBoolean(
                context, Settings.Secure.MOMENT_APP_JUMP_ENABLED, false);
    }

    public static void setAppJumpEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(context, Settings.Secure.MOMENT_APP_JUMP_ENABLED, enabled);
    }

    public static List<String> getAppJumpSourcePackages(Context context) {
        String value = Settings.Secure.getString(
                context.getContentResolver(), Settings.Secure.MOMENT_APP_JUMP_SOURCE_PACKAGES);
        if (value == null || value.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(value.split(":"))
                .filter(packageName -> !packageName.isBlank())
                .distinct()
                .collect(Collectors.toList());
    }

    public static void setAppJumpSourcePackages(Context context, List<String> packages) {
        String value = packages.stream()
                .filter(packageName -> packageName != null && !packageName.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.joining(":"));
        Settings.Secure.putString(context.getContentResolver(),
                Settings.Secure.MOMENT_APP_JUMP_SOURCE_PACKAGES, value.isEmpty() ? null : value);
    }
    public static void setArcGestureEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(
                context, Settings.Secure.MOMENT_ARC_GESTURE_ENABLED, enabled);
    }

    public static boolean isArcGestureEnabled(Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(
                context, Settings.Secure.MOMENT_ARC_GESTURE_ENABLED, defaultValue);
    }

    public static int getArcGestureWidthDp(Context context) {
        return MomentArcGestureConfig.getWidthDp(context, context.getUserId());
    }

    public static int getArcGestureHeightDp(Context context) {
        return MomentArcGestureConfig.getHeightDp(context, context.getUserId());
    }

    public static boolean setArcGestureWidthDp(Context context, int width) {
        final int value = Math.max(MomentArcGestureConfig.MIN_WIDTH_DP,
                Math.min(MomentArcGestureConfig.MAX_WIDTH_DP, width));
        return Settings.Secure.putInt(context.getContentResolver(),
                Settings.Secure.MOMENT_ARC_GESTURE_WIDTH, value);
    }

    public static boolean setArcGestureHeightDp(Context context, int height) {
        final int value = Math.max(MomentArcGestureConfig.MIN_HEIGHT_DP,
                Math.min(MomentArcGestureConfig.MAX_HEIGHT_DP, height));
        return Settings.Secure.putInt(context.getContentResolver(),
                Settings.Secure.MOMENT_ARC_GESTURE_HEIGHT, value);
    }

    public static boolean hasCustomArcGestureSize(Context context) {
        return Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.MOMENT_ARC_GESTURE_WIDTH) != null
                || Settings.Secure.getString(context.getContentResolver(),
                        Settings.Secure.MOMENT_ARC_GESTURE_HEIGHT) != null;
    }

    public static boolean resetArcGestureSize(Context context) {
        final boolean widthReset = Settings.Secure.putString(context.getContentResolver(),
                Settings.Secure.MOMENT_ARC_GESTURE_WIDTH, null);
        final boolean heightReset = Settings.Secure.putString(context.getContentResolver(),
                Settings.Secure.MOMENT_ARC_GESTURE_HEIGHT, null);
        return widthReset && heightReset;
    }

    public static void setNavHandleDoubleTapEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(
                context, Settings.Secure.MOMENT_NAV_HANDLE_DOUBLE_TAP_ENABLED, enabled);
    }

    public static boolean isNavHandleDoubleTapEnabled(Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(
                context, Settings.Secure.MOMENT_NAV_HANDLE_DOUBLE_TAP_ENABLED, defaultValue);
    }

    public static void setNotificationClickEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(
                context, Settings.Secure.MOMENT_NOTIFICATION_CLICK_ENABLED, enabled);
    }

    public static boolean isNotificationClickEnabled(Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(
                context, Settings.Secure.MOMENT_NOTIFICATION_CLICK_ENABLED, defaultValue);
    }

    public static void setNotificationClickPortraitEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(
                context, Settings.Secure.MOMENT_NOTIFICATION_CLICK_PORTRAIT_ENABLED, enabled);
    }

    public static boolean isNotificationClickPortraitEnabled(
            Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(context,
                Settings.Secure.MOMENT_NOTIFICATION_CLICK_PORTRAIT_ENABLED, defaultValue);
    }

    public static void setNotificationClickLandscapeEnabled(Context context, boolean enabled) {
        SettingsUtils.putSecureBoolean(
                context, Settings.Secure.MOMENT_NOTIFICATION_CLICK_LANDSCAPE_ENABLED, enabled);
    }

    public static boolean isNotificationClickLandscapeEnabled(
            Context context, boolean defaultValue) {
        return SettingsUtils.getSecureBoolean(context,
                Settings.Secure.MOMENT_NOTIFICATION_CLICK_LANDSCAPE_ENABLED, defaultValue);
    }
}
