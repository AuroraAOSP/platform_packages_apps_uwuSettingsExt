/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.penguin.dex

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Display

/** Offers the touchpad for as long as a DeX desktop is on a connected screen. */
class DexService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var notifications: NotificationManager
    private val controlCentres = mutableMapOf<Int, ControlCentre>()
    private val updateTask = Runnable { updateSession() }

    private val userReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = update()
    }

    private val touchpadObserver =
        object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = update()
        }

    private val displayListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = update()

            override fun onDisplayRemoved(displayId: Int) = update()

            override fun onDisplayChanged(displayId: Int) = update()
        }

    override fun onCreate() {
        super.onCreate()
        notifications = getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_dex), NotificationManager.IMPORTANCE_LOW)
        )
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, handler)
        for (setting in listOf(TouchpadActivity.TOUCHPAD_SETTING,
            CONTROL_CENTRE, Settings.Secure.UWU_EXTERNAL_DESKTOP_ENABLED,
            Settings.Secure.MIRROR_BUILT_IN_DISPLAY)) {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(setting), false, touchpadObserver,
            )
        }
        registerReceiver(userReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_USER_FOREGROUND)
            addAction(Intent.ACTION_USER_BACKGROUND)
            addAction(Intent.ACTION_SCREEN_OFF)
        }, Context.RECEIVER_NOT_EXPORTED)
        update()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CONTROL_CENTRE) {
            toggleControlCentre(intent.getIntExtra(EXTRA_DISPLAY, Display.INVALID_DISPLAY))
        }
        return START_STICKY
    }

    private fun toggleControlCentre(displayId: Int) {
        if (Settings.Secure.getInt(contentResolver, CONTROL_CENTRE, 1) == 0) return
        if (getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        val display = dexDisplays(this).firstOrNull { it.displayId == displayId } ?: return
        controlCentres[displayId]?.let {
            it.dismiss()
            return
        }
        try {
            val centre = ControlCentre(createDisplayContext(display)) {
                controlCentres.remove(displayId)
            }
            controlCentres[displayId] = centre
            centre.show()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Could not open the desktop control centre", error)
            controlCentres[displayId]?.dismiss(immediate = true)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        contentResolver.unregisterContentObserver(touchpadObserver)
        unregisterReceiver(userReceiver)
        controlCentres.values.toList().forEach { it.dismiss(immediate = true) }
        notifications.cancel(NOTIFICATION)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun update() {
        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
    }

    private fun updateSession() {
        val displays = dexDisplays(this)
        val displayIds = displays.map { it.displayId }.toSet()
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val controlsEnabled = Settings.Secure.getInt(contentResolver, CONTROL_CENTRE, 1) != 0
        val touchpadEnabled =
            Settings.Secure.getInt(contentResolver, TouchpadActivity.TOUCHPAD_SETTING, 1) != 0
        controlCentres.toMap().forEach { (id, centre) ->
            if (id !in displayIds || locked || !controlsEnabled) centre.dismiss(immediate = true)
        }
        val display = displays.firstOrNull()
        if (display == null || (!controlsEnabled && !touchpadEnabled)) {
            notifications.cancel(NOTIFICATION)
            return
        }
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_touchpad)
            .setContentTitle(getString(R.string.dex_running_title))
            .setOngoing(true)
            .setLocalOnly(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
        val controlCentre = PendingIntent.getService(
            this, display.displayId,
            Intent(this, DexService::class.java).setAction(ACTION_CONTROL_CENTRE)
                .putExtra(EXTRA_DISPLAY, display.displayId),
            PendingIntent.FLAG_IMMUTABLE,
        )
        if (controlsEnabled) {
            builder.addAction(Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_touchpad),
                getString(R.string.cc_open), controlCentre,
            ).setAuthenticationRequired(true).build())
        }
        if (touchpadEnabled) {
            val touchpad = PendingIntent.getActivity(
                this, display.displayId,
                Intent(this, TouchpadActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(TouchpadActivity.EXTRA_DISPLAY, display.displayId),
                PendingIntent.FLAG_IMMUTABLE,
                ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle(),
            )
            builder.setContentText(getString(R.string.dex_running_text)).setContentIntent(touchpad)
        }
        notifications.notify(NOTIFICATION, builder.build())
    }

    companion object {
        private const val ACTION_CONTROL_CENTRE = "com.penguin.dex.action.CONTROL_CENTRE"
        private const val EXTRA_DISPLAY = "display"
        private const val CONTROL_CENTRE = "penguin_dex_control_centre"
        private const val TAG = "PenguinDex"
        private const val CHANNEL = "dex"
        private const val NOTIFICATION = 1
    }
}
