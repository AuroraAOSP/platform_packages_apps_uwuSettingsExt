/*
 * Copyright (C) 2026 AuroraAOSP
 * Upstream PenguinOS / risingOS Lockscreen Clock Preview & Picker faithfully ported
 * SPDX-License-Identifier: Apache-2.0
 */

package org.uwuaosp.settingsext.lockscreen

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceDataStore
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceViewHolder
import androidx.preference.SeekBarPreference
import androidx.preference.SwitchPreferenceCompat
import androidx.viewpager.widget.PagerAdapter
import androidx.viewpager.widget.ViewPager
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import org.uwuaosp.settingsext.R

/**
 * Complete upstream PenguinOS lock-screen clock style preview & customization page:
 * phone-bezel live wallpaper + 94-layout ViewPager swipe preview + "Apply" FAB +
 * "Browse All 94 Clocks" picker + all original clock customization preferences +
 * dedicated `lock_screen_clock_liquid_glass` toggle.
 */
class LockscreenClockPreviewActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        actionBar?.setDisplayHomeAsUpEnabled(true)
        title = getString(R.string.clock_preview_title)
        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(android.R.id.content, LockscreenClockPreviewFragment())
                .commit()
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}

private class SecureSettingsDataStore(private val context: Context) : PreferenceDataStore() {
    override fun putBoolean(key: String, value: Boolean) {
        Settings.Secure.putIntForUser(
            context.contentResolver, key, if (value) 1 else 0, UserHandle.myUserId()
        )
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        Settings.Secure.getIntForUser(
            context.contentResolver, key, if (defValue) 1 else 0, UserHandle.myUserId()
        ) != 0

    override fun putInt(key: String, value: Int) {
        Settings.Secure.putIntForUser(
            context.contentResolver, key, value, UserHandle.myUserId()
        )
    }

    override fun getInt(key: String, defValue: Int): Int =
        Settings.Secure.getIntForUser(
            context.contentResolver, key, defValue, UserHandle.myUserId()
        )

    override fun putString(key: String, value: String?) {
        Settings.Secure.putStringForUser(
            context.contentResolver, key, value, UserHandle.myUserId()
        )
    }

    override fun getString(key: String, defValue: String?): String? =
        Settings.Secure.getStringForUser(
            context.contentResolver, key, UserHandle.myUserId()
        ) ?: defValue
}

class LockscreenClockPreviewFragment : PreferenceFragmentCompat() {
    private var currentStyleIndex = 0
    private var appliedStyleIndex = 0
    private var previewPager: ViewPager? = null
    private var clockNameView: TextView? = null
    private var applyFab: ExtendedFloatingActionButton? = null

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val ctx = requireContext()
        preferenceManager.preferenceDataStore = SecureSettingsDataStore(ctx)
        setPreferencesFromResource(R.xml.lockscreen_clock_preview_settings, rootKey)

        appliedStyleIndex = Settings.Secure.getIntForUser(
            ctx.contentResolver, KEY_CLOCK_STYLE, 0, UserHandle.myUserId()
        ).coerceIn(0, ClockUtils.CLOCK_LAYOUTS.lastIndex)
        currentStyleIndex = appliedStyleIndex

        findPreference<androidx.preference.SwitchPreferenceCompat>("lock_screen_clock_liquid_glass")?.apply {
            val glassRaw = Settings.Secure.getStringForUser(
                ctx.contentResolver, "prism_glass_json", UserHandle.myUserId()
            )
            val jsonLockEnabled = runCatching {
                if (glassRaw.isNullOrBlank()) true
                else {
                    val obj = org.json.JSONObject(glassRaw)
                    obj.optBoolean("enabled", true) && obj.optBoolean("lock", true)
                }
            }.getOrDefault(true)
            val settingEnabled = Settings.Secure.getIntForUser(
                ctx.contentResolver, "lock_screen_clock_liquid_glass", 1, UserHandle.myUserId()
            ) != 0
            isChecked = jsonLockEnabled && settingEnabled
            setOnPreferenceChangeListener { _, newValue ->
                val enabled = newValue as? Boolean ?: true
                Settings.Secure.putIntForUser(
                    ctx.contentResolver,
                    "lock_screen_clock_liquid_glass",
                    if (enabled) 1 else 0,
                    UserHandle.myUserId(),
                )
                val updatedJson = runCatching {
                    val cur = Settings.Secure.getStringForUser(
                        ctx.contentResolver, "prism_glass_json", UserHandle.myUserId()
                    )
                    val obj = if (!cur.isNullOrBlank()) org.json.JSONObject(cur) else org.json.JSONObject()
                    if (enabled && !obj.optBoolean("enabled", true)) obj.put("enabled", true)
                    obj.put("lock", enabled)
                    obj.toString()
                }.getOrNull()
                if (updatedJson != null) {
                    ctx.sendBroadcast(
                        android.content.Intent("org.auroraaosp.action.SET_PRISM_GLASS")
                            .setPackage("com.android.systemui")
                            .putExtra("glass_json", updatedJson)
                    )
                }
                ctx.sendBroadcast(
                    android.content.Intent("org.auroraaosp.action.SET_CLOCK_GLASS")
                        .setPackage("com.android.systemui")
                        .putExtra("enabled", enabled)
                )
                ctx.sendBroadcast(android.content.Intent("org.prismengine.action.THEME_CHANGED"))
                true
            }
        }

        findPreference<Preference>("lock_screen_custom_clock_custom_color")?.apply {
            updateCustomColorSummary(this)
            setOnPreferenceClickListener {
                showColorPickerDialog(it)
                true
            }
        }
        updateCustomDependentStates()
    }

    override fun onCreateAdapter(preferenceScreen: androidx.preference.PreferenceScreen) =
        object : androidx.preference.PreferenceGroupAdapter(preferenceScreen) {
            override fun onBindViewHolder(holder: PreferenceViewHolder, position: Int) {
                super.onBindViewHolder(holder, position)
                val pref = getItem(position)
                if (pref?.key == "clock_preview_header") {
                    bindPreviewHeader(holder.itemView)
                }
            }
        }

    private fun bindPreviewHeader(root: View) {
        val pager = root.findViewById<ViewPager>(R.id.view_pager) ?: return
        val nameView = root.findViewById<TextView>(R.id.clock_name)
        val fab = root.findViewById<ExtendedFloatingActionButton>(R.id.apply_extended_fab)
        val browseBtn = root.findViewById<Button>(R.id.browse_clocks_button)

        previewPager = pager
        clockNameView = nameView
        applyFab = fab

        val names = ClockUtils.getClockNames()
        if (pager.adapter == null) {
            pager.adapter = ClockPreviewPagerAdapter(requireContext())
            pager.offscreenPageLimit = 1
            pager.addOnPageChangeListener(object : ViewPager.SimpleOnPageChangeListener() {
                override fun onPageSelected(position: Int) {
                    currentStyleIndex = position
                    nameView?.text = "#$position  ${names.getOrElse(position) { "Clock $position" }}"
                    updateApplyFabState()
                }
            })
        }
        pager.setCurrentItem(currentStyleIndex, false)
        nameView?.text = "#$currentStyleIndex  ${names.getOrElse(currentStyleIndex) { "Clock $currentStyleIndex" }}"
        updateApplyFabState()

        fab?.setOnClickListener {
            Settings.Secure.putIntForUser(
                requireContext().contentResolver,
                KEY_CLOCK_STYLE,
                currentStyleIndex,
                UserHandle.myUserId(),
            )
            appliedStyleIndex = currentStyleIndex
            updateApplyFabState()
            updateCustomDependentStates()
            Toast.makeText(
                requireContext(),
                "${getString(R.string.clock_preview_applied)} #$currentStyleIndex",
                Toast.LENGTH_SHORT,
            ).show()
        }

        browseBtn?.setOnClickListener {
            val labels = names.mapIndexed { idx, label -> "#$idx  $label" }.toTypedArray()
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.clock_preview_browse_all)
                .setSingleChoiceItems(labels, currentStyleIndex) { dialog, which ->
                    currentStyleIndex = which
                    pager.setCurrentItem(which, true)
                    dialog.dismiss()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
    }

    private fun updateApplyFabState() {
        val fab = applyFab ?: return
        val isApplied = currentStyleIndex == appliedStyleIndex
        fab.text = getString(if (isApplied) R.string.clock_preview_applied else R.string.clock_preview_apply)
        fab.isEnabled = !isApplied
    }

    private fun updateCustomDependentStates() {
        val customEnabled = appliedStyleIndex != 0
        listOf(
            "lock_screen_custom_clock_album_art_color",
            "custom_clock_weather",
            "lock_screen_custom_clock_color_mode",
            "lock_screen_custom_clock_gradient_enabled",
            "lock_screen_custom_clock_custom_color",
            "lock_screen_custom_clock_size_scale",
            "lock_screen_custom_clock_opacity",
            "lock_screen_custom_clock_margin_top",
            "lock_screen_custom_clock_margin_start",
        ).forEach { key ->
            findPreference<Preference>(key)?.isEnabled = customEnabled
        }
    }

    private fun updateCustomColorSummary(pref: Preference) {
        val color = Settings.Secure.getIntForUser(
            requireContext().contentResolver,
            "lock_screen_custom_clock_custom_color",
            Color.WHITE,
            UserHandle.myUserId(),
        )
        pref.summary = String.format("#%06X", color and 0xFFFFFF)
    }

    private fun showColorPickerDialog(pref: Preference) {
        val ctx = requireContext()
        val cur = Settings.Secure.getIntForUser(
            ctx.contentResolver,
            "lock_screen_custom_clock_custom_color",
            Color.WHITE,
            UserHandle.myUserId(),
        )
        var r = Color.red(cur)
        var g = Color.green(cur)
        var b = Color.blue(cur)

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }
        val preview = View(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 110
            ).apply { bottomMargin = 24 }
            setBackgroundColor(Color.rgb(r, g, b))
        }
        container.addView(preview)

        fun addChannel(label: String, initial: Int, onChange: (Int) -> Unit) {
            val tv = TextView(ctx).apply { text = "$label: $initial" }
            val sb = SeekBar(ctx).apply {
                max = 255
                progress = initial
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        tv.text = "$label: $p"
                        onChange(p)
                        preview.setBackgroundColor(Color.rgb(r, g, b))
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            container.addView(tv)
            container.addView(sb)
        }

        addChannel("R", r) { r = it }
        addChannel("G", g) { g = it }
        addChannel("B", b) { b = it }

        AlertDialog.Builder(ctx)
            .setTitle(R.string.clock_preview_custom_color_title)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val chosen = Color.rgb(r, g, b)
                Settings.Secure.putIntForUser(
                    ctx.contentResolver,
                    "lock_screen_custom_clock_custom_color",
                    chosen,
                    UserHandle.myUserId(),
                )
                Settings.Secure.putStringForUser(
                    ctx.contentResolver,
                    "lock_screen_custom_clock_color_mode",
                    "custom",
                    UserHandle.myUserId(),
                )
                findPreference<ListPreference>("lock_screen_custom_clock_color_mode")?.value = "custom"
                updateCustomColorSummary(pref)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private class ClockPreviewPagerAdapter(private val context: Context) : PagerAdapter() {
        override fun getCount(): Int = ClockUtils.CLOCK_LAYOUTS.size
        override fun isViewFromObject(view: View, obj: Any): Boolean = view === obj

        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            val wrapper = FrameLayout(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
            val layoutId = ClockUtils.CLOCK_LAYOUTS[position]
            val inflated = runCatching {
                LayoutInflater.from(context).inflate(layoutId, wrapper, false)
            }.getOrNull()
            if (inflated != null) {
                val lp = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER,
                )
                inflated.scaleX = 0.62f
                inflated.scaleY = 0.62f
                wrapper.addView(inflated, lp)
            }
            container.addView(wrapper)
            return wrapper
        }

        override fun destroyItem(container: ViewGroup, position: Int, obj: Any) {
            container.removeView(obj as View)
        }
    }

    companion object {
        private const val KEY_CLOCK_STYLE = "lock_screen_custom_clock_style"
    }
}
