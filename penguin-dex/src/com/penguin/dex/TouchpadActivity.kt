/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.penguin.dex

import android.app.Activity
import android.app.KeyguardManager
import android.database.ContentObserver
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.hardware.input.VirtualMouse
import android.hardware.input.VirtualMouseButtonEvent
import android.hardware.input.VirtualMouseConfig
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.Display
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/** The phone as the DeX desktop's touchpad, through a mouse of its own on that screen. */
class TouchpadActivity : Activity() {

    private var mouse: VirtualMouse? = null
    private var targetDisplayId = Display.INVALID_DISPLAY
    private val handler = Handler(Looper.getMainLooper())
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) {}
        override fun onDisplayRemoved(displayId: Int) = checkSession()
        override fun onDisplayChanged(displayId: Int) = checkSession()
    }
    private val settingsObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) = checkSession()
    }

    override fun onStart() {
        super.onStart()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.setBackgroundColor(Color.BLACK)

        val display = dexDisplays(this).firstOrNull {
            it.displayId == intent.getIntExtra(EXTRA_DISPLAY, Display.INVALID_DISPLAY)
        }
        if (display == null || getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
            Settings.Secure.getInt(contentResolver, TOUCHPAD_SETTING, 1) == 0) {
            setContentView(label(getString(R.string.touchpad_no_display), 0.8f))
            return
        }
        val touchpad = try {
            getSystemService(InputManager::class.java)
                .createVirtualMouse(
                    VirtualMouseConfig.Builder()
                        .setInputDeviceName("Penguin DeX touchpad")
                        .setVendorId(VENDOR)
                        .setProductId(PRODUCT)
                        .setAssociatedDisplayId(display.displayId)
                        .build()
                )
        } catch (error: RuntimeException) {
            Log.w("PenguinDex", "Could not create desktop touchpad", error)
            setContentView(label(getString(R.string.touchpad_unavailable), 0.8f))
            return
        }
        mouse = touchpad
        targetDisplayId = display.displayId
        getSystemService(DisplayManager::class.java).registerDisplayListener(displayListener, handler)
        for (setting in listOf(TOUCHPAD_SETTING, Settings.Secure.MIRROR_BUILT_IN_DISPLAY,
            Settings.Secure.UWU_EXTERNAL_DESKTOP_ENABLED)) {
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(setting), false, settingsObserver,
            )
        }

        val pad = TouchpadView(this, touchpad)
        val hint = label(getString(R.string.touchpad_hint), 0.45f)
        val buttons =
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(button(R.string.touchpad_left, MotionEvent.BUTTON_PRIMARY), weighted())
                addView(View(this@TouchpadActivity), LinearLayout.LayoutParams(dp(2), MATCH_PARENT))
                addView(button(R.string.touchpad_right, MotionEvent.BUTTON_SECONDARY), weighted())
            }
        setContentView(
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                addView(
                    FrameLayout(this@TouchpadActivity).apply {
                        addView(hint)
                        addView(pad)
                    },
                    LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f),
                )
                addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, dp(88)))
            }
        )
    }

    override fun onStop() {
        releaseMouse()
        super.onStop()
    }

    override fun onPause() {
        releaseMouse()
        super.onPause()
        if (!isChangingConfigurations) finish()
    }

    private fun checkSession() {
        if (Settings.Secure.getInt(contentResolver, TOUCHPAD_SETTING, 1) == 0 ||
            dexDisplays(this).none { it.displayId == targetDisplayId }) {
            releaseMouse()
            finish()
        }
    }

    private fun releaseMouse() {
        val activeMouse = mouse ?: return
        mouse = null
        targetDisplayId = Display.INVALID_DISPLAY
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        contentResolver.unregisterContentObserver(settingsObserver)
        activeMouse.close()
    }

    private fun dp(value: Int) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics)
            .toInt()

    private fun weighted() = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)

    private fun label(text: String, alpha: Float) =
        TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            this.alpha = alpha
            gravity = Gravity.CENTER
            textSize = 15f
            setPadding(dp(40), 0, dp(40), 0)
        }

    /** A button bar held down for as long as it is touched, so it can drag as well as click. */
    private fun button(label: Int, code: Int) =
        TextView(this).apply {
            text = getString(label)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textSize = 15f
            setBackgroundColor(0xFF1C1C1E.toInt())
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        view.setBackgroundColor(0xFF3A3A3C.toInt())
                        press(code, MotionEvent.ACTION_BUTTON_PRESS)
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        view.setBackgroundColor(0xFF1C1C1E.toInt())
                        press(code, MotionEvent.ACTION_BUTTON_RELEASE)
                    }
                }
                true
            }
        }

    private fun press(code: Int, action: Int) {
        mouse?.sendButtonEvent(
            VirtualMouseButtonEvent.Builder().setButtonCode(code).setAction(action).build()
        )
    }

    companion object {
        const val EXTRA_DISPLAY = "display"
        const val TOUCHPAD_SETTING = "penguin_dex_touchpad"
        // Google's vendor id, with a product id of PenguinOS's own.
        private const val VENDOR = 0x18d1
        private const val PRODUCT = 0x5044
    }
}
