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

package org.uwuaosp.settingsext.depthwallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.app.WallpaperManager
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.uwuaosp.compose.widget.preference.PreferenceRow
import org.uwuaosp.compose.widget.preference.PrimarySwitchPreferenceRow
import org.uwuaosp.compose.widget.preference.SettingsSection
import org.uwuaosp.compose.widget.scaffold.SettingsScaffold
import org.uwuaosp.settingsext.R
import org.uwuaosp.settingsext.SettingsExtTheme
import org.uwuaosp.settingsext.util.SettingsHomepageIcon
import java.io.File
import java.io.FileOutputStream

/**
 * Depth wallpaper: the subject is cut out of a photo and stored so a depth-aware lock screen can
 * put the clock behind the person. The segmentation core is the same one PenguinOS ships
 * (`PortraitSegmenter`, Apache-2.0), and the settings are the same three keys
 * (`depth_wallpaper_enabled`, `depth_wallpaper_auto_subject`,
 * `depth_wallpaper_subject_image_uri`), so the page only adds the missing entry point.
 */
class DepthWallpaperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SettingsExtTheme {
                DepthWallpaperScreen(onNavigateUp = ::finish)
            }
        }
    }
}

internal object DepthWallpaperSettings {
    const val KEY_ENABLED = "depth_wallpaper_enabled"
    const val KEY_AUTO_SUBJECT = "depth_wallpaper_auto_subject"
    const val KEY_SUBJECT_URI = "depth_wallpaper_subject_image_uri"

    fun enabled(context: Context): Boolean =
        Settings.System.getIntForUser(
            context.contentResolver, KEY_ENABLED, 0, UserHandle.myUserId(),
        ) != 0

    fun autoSubject(context: Context): Boolean =
        Settings.System.getIntForUser(
            context.contentResolver, KEY_AUTO_SUBJECT, 0, UserHandle.myUserId(),
        ) != 0

    fun subjectPath(context: Context): String? =
        Settings.System.getStringForUser(
            context.contentResolver, KEY_SUBJECT_URI, UserHandle.myUserId(),
        )?.takeIf { it.isNotBlank() && File(it).isFile }

    fun setEnabled(context: Context, value: Boolean) = Settings.System.putIntForUser(
        context.contentResolver, KEY_ENABLED, if (value) 1 else 0, UserHandle.myUserId(),
    )

    fun setAutoSubject(context: Context, value: Boolean) = Settings.System.putIntForUser(
        context.contentResolver, KEY_AUTO_SUBJECT, if (value) 1 else 0, UserHandle.myUserId(),
    )

    fun setSubjectPath(context: Context, path: String?) = Settings.System.putStringForUser(
        context.contentResolver, KEY_SUBJECT_URI, path, UserHandle.myUserId(),
    )

    /** `/data/system/prism/depth` when the platform allows it, otherwise app-private storage. */
    fun depthDir(context: Context): File {
        val systemDir = File("/data/system/prism/depth")
        if (systemDir.isDirectory || systemDir.mkdirs()) {
            if (systemDir.canWrite()) return systemDir
        }
        return File(context.createDeviceProtectedStorageContext().filesDir, "depthwallpaper")
            .also { it.mkdirs() }
    }

    fun clearSaved(context: Context) {
        depthDir(context).listFiles { _, name -> name.startsWith(FILE_PREFIX) }?.forEach { it.delete() }
    }

    /**
     * Keeps a copy of the wallpaper that was active before the first "应用" so "撤销" can put it
     * back. The depth wallpaper replaces the system wallpaper, so without this the user could
     * never return to the image they had.
     */
    fun backupCurrentWallpaper(context: Context): Boolean {
        return runCatching {
            val file = File(depthDir(context), BACKUP_FILE)
            if (file.isFile) return@runCatching true
            // getBitmap() without arguments is deprecated and getBitmap(int) does not exist: the
            // platform exposes getBitmap(hardware, which), so ask for a software bitmap of the
            // system wallpaper.
            val bitmap = WallpaperManager.getInstance(context)
                .getBitmap(false, WallpaperManager.FLAG_SYSTEM) ?: return@runCatching false
            FileOutputStream(file).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    file.delete()
                    return@runCatching false
                }
            }
            true
        }.onFailure { Log.w(TAG, "Could not back up the current wallpaper", it) }
            .getOrDefault(false)
    }

    fun restoreBackupWallpaper(context: Context): Boolean {
        return runCatching {
            val file = File(depthDir(context), BACKUP_FILE)
            if (!file.isFile) {
                Log.i(TAG, "No wallpaper backup to restore")
                return@runCatching false
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@runCatching false
            WallpaperManager.getInstance(context)
                .setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
            Log.i(TAG, "Restored the wallpaper saved before the depth wallpaper")
            true
        }.onFailure { Log.w(TAG, "Could not restore the backed up wallpaper", it) }
            .getOrDefault(false)
    }

    fun clearBackup(context: Context) {
        File(depthDir(context), BACKUP_FILE).delete()
    }

    /**
     * Applies the selected image as the system wallpaper. The page is a depth-wallpaper entry, so
     * "应用" has to leave a visible result even before the parallax layer exists on this ROM.
     */
    fun applyWallpaper(context: Context, uri: Uri?): Boolean {
        if (uri == null) return false
        val bitmap =
            runCatching {
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    }
                }
                .getOrNull() ?: return false
        return runCatching {
                WallpaperManager.getInstance(context)
                    .setBitmap(bitmap, null, true, WallpaperManager.FLAG_SYSTEM)
                true
            }
            .getOrDefault(false)
    }

    fun save(context: Context, bitmap: Bitmap): String? = runCatching {
        val dir = depthDir(context)
        clearSaved(context)
        val file = File(dir, "${FILE_PREFIX}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
        }
        file.absolutePath
    }.getOrNull()

    const val FILE_PREFIX = "DEPTH_WALLPAPER_SUBJECT"
    const val BACKUP_FILE = "DEPTH_WALLPAPER_BACKUP.png"
    private const val TAG = "DepthWallpaper"
}

private sealed interface DepthState {
    data object Idle : DepthState
    data object Running : DepthState
    data class Preview(val bitmap: Bitmap) : DepthState
    data class Failure(val message: String) : DepthState
}

@Composable
private fun DepthWallpaperScreen(onNavigateUp: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var state by remember { mutableStateOf<DepthState>(DepthState.Idle) }
    var applied by remember { mutableStateOf(DepthWallpaperSettings.enabled(context)) }
    var autoSubject by remember { mutableStateOf(DepthWallpaperSettings.autoSubject(context)) }
    var appliedPath by remember { mutableStateOf(DepthWallpaperSettings.subjectPath(context)) }
    var sourceUri by remember { mutableStateOf<Uri?>(null) }

    // Applying also sets the wallpaper, which retints the theme and relaunches this activity.
    // Reload the saved subject so the preview does not fall back to the empty state.
    LaunchedEffect(Unit) {
        val saved = appliedPath
        if (state is DepthState.Idle && saved != null) {
            val bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(saved) }
            if (bitmap != null && state is DepthState.Idle) state = DepthState.Preview(bitmap)
        }
    }

    fun process(uri: Uri) {
        sourceUri = uri
        state = DepthState.Running
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val bitmap = context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it)
                    } ?: return@runCatching null
                    val segmenter = PortraitSegmenter(context)
                    segmenter.init()
                    try {
                        if (!segmenter.isReady()) return@runCatching null
                        segmenter.segment(bitmap)
                    } finally {
                        segmenter.release()
                        if (!bitmap.isRecycled) bitmap.recycle()
                    }
                }.getOrNull()
            }
            state = if (result == null) {
                DepthState.Failure(context.getString(R.string.depth_wallpaper_error_no_subject))
            } else {
                DepthState.Preview(result)
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) process(uri)
    }

    SettingsScaffold(
        title = stringResource(R.string.depth_wallpaper_title),
        showBackButton = true,
        onNavigateUp = onNavigateUp,
    ) {
        SettingsSection(title = stringResource(R.string.depth_wallpaper_category_source)) {
            item {
                PreferenceRow(
                    title = stringResource(R.string.depth_wallpaper_pick_title),
                    summary = stringResource(R.string.depth_wallpaper_pick_summary),
                    iconContent = { SettingsHomepageIcon(iconRes = R.drawable.ic_interface_settings) },
                    onClick = { picker.launch("image/*") },
                )
            }
            item {
                PrimarySwitchPreferenceRow(
                    title = stringResource(R.string.depth_wallpaper_auto_title),
                    summary = stringResource(R.string.depth_wallpaper_auto_summary),
                    checked = autoSubject,
                    onCheckedChange = { checked ->
                        autoSubject = checked
                        DepthWallpaperSettings.setAutoSubject(context, checked)
                    },
                    onClick = {
                        autoSubject = !autoSubject
                        DepthWallpaperSettings.setAutoSubject(context, autoSubject)
                    },
                )
            }
        }

        SettingsSection(title = stringResource(R.string.depth_wallpaper_category_status)) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF101014)),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (val current = state) {
                            is DepthState.Preview -> Image(
                                bitmap = current.bitmap.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            is DepthState.Running -> CircularProgressIndicator()
                            else -> Text(
                                text = stringResource(R.string.depth_wallpaper_preview_empty),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (state is DepthState.Running) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.depth_wallpaper_progress),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (state is DepthState.Failure) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = (state as DepthState.Failure).message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (applied && appliedPath != null) {
                            stringResource(R.string.depth_wallpaper_state_applied, appliedPath!!)
                        } else {
                            stringResource(R.string.depth_wallpaper_state_idle)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.depth_wallpaper_apply_title),
                    summary = stringResource(R.string.depth_wallpaper_apply_summary),
                    // "应用" re-reads the picked photo, so it stays disabled when the activity was
                    // recreated after applying (the uri is gone but the subject preview is restored)
                    // and re-enabled as soon as the user picks another image.
                    enabled = state is DepthState.Preview && sourceUri != null,
                    onClick = {
                        val preview = (state as? DepthState.Preview)?.bitmap ?: return@PreferenceRow
                        DepthWallpaperSettings.backupCurrentWallpaper(context)
                        val saved = DepthWallpaperSettings.save(context, preview)
                        if (saved == null) {
                            state = DepthState.Failure(
                                context.getString(R.string.depth_wallpaper_error_save),
                            )
                        } else if (!DepthWallpaperSettings.applyWallpaper(context, sourceUri)) {
                            DepthWallpaperSettings.setEnabled(context, false)
                            state = DepthState.Failure(
                                context.getString(R.string.depth_wallpaper_error_wallpaper),
                            )
                        } else {
                            DepthWallpaperSettings.setSubjectPath(context, saved)
                            DepthWallpaperSettings.setEnabled(context, true)
                            appliedPath = saved
                            applied = true
                            state = DepthState.Preview(preview)
                        }
                    },
                )
            }
            item {
                PreferenceRow(
                    title = stringResource(R.string.depth_wallpaper_undo_title),
                    summary = stringResource(R.string.depth_wallpaper_undo_summary),
                    enabled = applied || appliedPath != null,
                    onClick = {
                        DepthWallpaperSettings.setEnabled(context, false)
                        DepthWallpaperSettings.setSubjectPath(context, null)
                        DepthWallpaperSettings.restoreBackupWallpaper(context)
                        DepthWallpaperSettings.clearSaved(context)
                        DepthWallpaperSettings.clearBackup(context)
                        applied = false
                        appliedPath = null
                        state = DepthState.Idle
                    },
                )
            }
        }
    }
}
