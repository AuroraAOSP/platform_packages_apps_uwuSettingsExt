/*
 * Ported from PenguinOS (Lunaris OS), Apache-2.0. Copyright (C) 2024-2026 Lunaris OS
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

package org.uwuaosp.settingsext.depthwallpaper

import android.app.Service
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager

import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

import kotlin.math.roundToInt

private const val TAG = "WallpaperSubjectExtractorService"

private const val SETTING_AUTO_SUBJECT = "depth_wallpaper_auto_subject"
private const val SETTING_SUBJECT_URI = "depth_wallpaper_subject_image_uri"
private const val SETTING_DEPTH_ENABLED = "depth_wallpaper_enabled"

private const val DE_PHOTO_FILE = "wallpaper.jpg"
private const val FILE_PREFIX = "DEPTH_WALLPAPER_SUBJECT"

class WallpaperSubjectExtractorService : Service() {

    companion object {
        @JvmField
        val ACTION_EXTRACT_NOW = "com.android.settings.action.EXTRACT_DEPTH_SUBJECT_NOW"
        /** Set when the caller has just put the photo on the lock screen for us to cut out. */
        const val EXTRA_FROM_LOCK = "from_lock"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var processingThread: Thread? = null
    private var lastScreenW = 0
    private var lastScreenH = 0

    private val delayedExtractRunnable = Runnable {
        if (isAutoSubjectEnabled() && isDepthEnabled()) {
            scheduleExtraction(force = true)
        }
    }

    private fun scheduleDelayedExtraction(delayMs: Long = 300) {
        handler.removeCallbacks(delayedExtractRunnable)
        handler.postDelayed(delayedExtractRunnable, delayMs)
    }

    private val wallpaperReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_WALLPAPER_CHANGED) {
                Log.d(TAG, "ACTION_WALLPAPER_CHANGED received")
                if (isAutoSubjectEnabled() && isDepthEnabled()) {
                    scheduleDelayedExtraction(300)
                }
            }
        }
    }

    private val colorsListener =
        WallpaperManager.OnColorsChangedListener { _, which ->
            if (which and (WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) != 0) {
                if (isAutoSubjectEnabled() && isDepthEnabled()) {
                    scheduleDelayedExtraction(300)
                }
            }
        }

    private val depthEnabledObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (isAutoSubjectEnabled() && isDepthEnabled()) {
                scheduleDelayedExtraction(300)
            }
        }
    }

    private val autoSubjectObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            if (isAutoSubjectEnabled() && isDepthEnabled()) {
                scheduleDelayedExtraction(300)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        lastScreenW = resources.displayMetrics.widthPixels
        lastScreenH = resources.displayMetrics.heightPixels
        WallpaperManager.getInstance(this).addOnColorsChangedListener(colorsListener, handler)
        contentResolver.registerContentObserver(
            Settings.System.getUriFor(SETTING_DEPTH_ENABLED), false, depthEnabledObserver)
        contentResolver.registerContentObserver(
            Settings.System.getUriFor(SETTING_AUTO_SUBJECT), false, autoSubjectObserver)

        try {
            val filter = IntentFilter(Intent.ACTION_WALLPAPER_CHANGED)
            registerReceiver(wallpaperReceiver, filter, Context.RECEIVER_EXPORTED)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register wallpaperReceiver", e)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val w = resources.displayMetrics.widthPixels
        val h = resources.displayMetrics.heightPixels
        if (w != lastScreenW || h != lastScreenH) {
            lastScreenW = w; lastScreenH = h
            if (isAutoSubjectEnabled() && isDepthEnabled()) scheduleExtraction()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_EXTRACT_NOW) {
            scheduleExtraction(force = true,
                    fromLock = intent.getBooleanExtra(EXTRA_FROM_LOCK, false))
        } else if (action == Intent.ACTION_WALLPAPER_CHANGED) {
            if (isAutoSubjectEnabled() && isDepthEnabled()) {
                scheduleDelayedExtraction(300)
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(delayedExtractRunnable)
        try {
            unregisterReceiver(wallpaperReceiver)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to unregister wallpaperReceiver", e)
        }
        WallpaperManager.getInstance(this).removeOnColorsChangedListener(colorsListener)
        contentResolver.unregisterContentObserver(depthEnabledObserver)
        contentResolver.unregisterContentObserver(autoSubjectObserver)
        processingThread?.interrupt()
        super.onDestroy()
    }

    private fun isDepthEnabled() =
        Settings.System.getInt(contentResolver, SETTING_DEPTH_ENABLED, 0) != 0

    private fun isAutoSubjectEnabled() =
        Settings.System.getInt(contentResolver, SETTING_AUTO_SUBJECT, 0) != 0

    private fun scheduleExtraction(force: Boolean = false, fromLock: Boolean = false) {
        processingThread?.interrupt()
        processingThread = Thread {
            try {
                runExtraction(force, fromLock)
            } catch (e: InterruptedException) {
                // extraction cancelled
            } catch (e: Exception) {
                Log.e(TAG, "Extraction threw unexpected exception", e)
            }
        }.also { it.start() }
    }

    private fun runExtraction(force: Boolean, fromLock: Boolean = false) {
        if (!force) {
            if (!isAutoSubjectEnabled() || !isDepthEnabled()) return
        }

        val storageState = Environment.getExternalStorageState()
        if (storageState != Environment.MEDIA_MOUNTED) {
            Log.e(TAG, "External storage not mounted: $storageState")
            return
        }

        val wm = WallpaperManager.getInstance(this)
        val isLive = wm.wallpaperInfo != null
        // A live wallpaper can't be cut out, and the lock image behind it is only Android's
        // fallback, not what is on screen: leave the subject to whoever set the wallpaper.
        if (isLive && !force) return

        val wallpaperBitmap = loadWallpaperBitmap(wm, isLive, fromLock)
        if (wallpaperBitmap == null) {
            Log.e(TAG, "loadWallpaperBitmap returned null — cannot extract")
            return
        }

        val (cropped, _) = centerCropToDisplay(wallpaperBitmap)
        if (cropped !== wallpaperBitmap && !wallpaperBitmap.isRecycled) wallpaperBitmap.recycle()

        val segmenter = PortraitSegmenter(this)
        segmenter.init()

        if (!segmenter.isReady()) {
            Log.e(TAG, "Segmenter not ready after init() — models likely missing from assets/")
            if (!cropped.isRecycled) cropped.recycle()
            return
        }

        try {
            val foreground = segmenter.segment(cropped)
            if (foreground == null) {
                Log.w(TAG, "segment() returned null — no subject detected in wallpaper")
                return
            }

            val savedPath = saveForeground(foreground)
            foreground.recycle()

            if (savedPath == null) {
                Log.e(TAG, "saveForeground() failed — check storage permissions and path")
                return
            }

            Settings.System.putStringForUser(
                contentResolver,
                SETTING_SUBJECT_URI,
                savedPath,
                UserHandle.myUserId(),
            )

            // No SystemUI renderer ships with this port yet: the result is published through
            // depth_wallpaper_subject_image_uri and picked up on the next UI start.
            Log.i(TAG, "Depth subject saved: $savedPath")
        } finally {
            segmenter.release()
            if (!cropped.isRecycled) cropped.recycle()
        }
    }

    private fun saveForeground(foreground: Bitmap): String? {
        return try {
            val dir = DepthWallpaperSettings.depthDir(this)

            if (!dir.exists()) {
                if (!dir.mkdirs()) {
                    Log.e(TAG, "Failed to create save directory")
                    return null
                }
            }

            dir.listFiles { _, name ->
                name.startsWith(FILE_PREFIX) && name.endsWith(".png")
            }?.forEach { it.delete() }

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(dir, "${FILE_PREFIX}_${stamp}.png")

            FileOutputStream(file).use { out ->
                if (!foreground.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    Log.e(TAG, "Bitmap.compress() returned false")
                    return null
                }
            }

            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "saveForeground exception", e)
            null
        }
    }

    private fun loadWallpaperBitmap(wm: WallpaperManager, isLive: Boolean,
            fromLock: Boolean): Bitmap? {
        if (isLive && !fromLock) {
            // Under a live wallpaper the lock image is a stale fallback; never cut that out
            return loadFromDeStorage()
        }

        try {
            val pfd = wm.getWallpaperFile(WallpaperManager.FLAG_LOCK)
            if (pfd != null) {
                val bmp = BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor)
                pfd.close()
                if (bmp != null) return bmp
            }
        } catch (e: Exception) {
            Log.w(TAG, "Lock wallpaper load failed", e)
        }

        try {
            val drawable = wm.drawable
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                return drawable.bitmap.copy(Bitmap.Config.ARGB_8888, false)
            }
        } catch (e: Exception) {
            Log.w(TAG, "WM drawable load failed", e)
        }

        if (!isLive) {
            loadFromDeStorage()?.let { return it }
        }

        Log.e(TAG, "All wallpaper loading strategies failed")
        return null
    }

    private fun loadFromDeStorage(): Bitmap? {
        return try {
            val file = File(createDeviceProtectedStorageContext().filesDir, DE_PHOTO_FILE)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
        } catch (e: Exception) {
            Log.w(TAG, "DE storage load failed", e)
            null
        }
    }

    private fun centerCropToDisplay(bitmap: Bitmap): Pair<Bitmap, Rect> {
        val wm = getSystemService(WindowManager::class.java)
        val maxBounds = wm?.maximumWindowMetrics?.bounds
        val dm = resources.displayMetrics
        val dstW = maxBounds?.width() ?: dm.widthPixels
        val dstH = maxBounds?.height() ?: dm.heightPixels

        val srcW = bitmap.width; val srcH = bitmap.height
        val fullRect = Rect(0, 0, srcW, srcH)

        if (dstW <= 0 || dstH <= 0) return Pair(bitmap, fullRect)

        val srcAR = srcW.toFloat() / srcH
        val dstAR = dstW.toFloat() / dstH

        val cropRect = if (srcAR > dstAR) {
            val cropW = (srcH * dstAR).roundToInt().coerceAtMost(srcW)
            val left = (srcW - cropW) / 2
            Rect(left, 0, left + cropW, srcH)
        } else {
            val cropH = (srcW / dstAR).roundToInt().coerceAtMost(srcH)
            val top = (srcH - cropH) / 2
            Rect(0, top, srcW, top + cropH)
        }

        if (cropRect.width() >= srcW - 2 && cropRect.height() >= srcH - 2) {
            return Pair(bitmap, fullRect)
        }

        return try {
            Pair(
                Bitmap.createBitmap(bitmap, cropRect.left, cropRect.top, cropRect.width(), cropRect.height()),
                cropRect
            )
        } catch (e: Exception) {
            Log.w(TAG, "Center-crop failed", e)
            Pair(bitmap, fullRect)
        }
    }
}
