package com.hinnka.mycamera

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import com.hinnka.mycamera.data.ContentRepository
import com.hinnka.mycamera.gallery.GalleryManager
import com.hinnka.mycamera.phantom.PhantomService
import com.hinnka.mycamera.phantom.PhantomShortcutActivity
import com.hinnka.mycamera.raw.RawColorCalibrationPolicy
import com.hinnka.mycamera.screencapture.PhantomPipPreviewCoordinator
import com.hinnka.mycamera.update.AppUpdateManager
import com.hinnka.mycamera.utils.BuglyHelper
import com.hinnka.mycamera.utils.DeviceUtil
import com.hinnka.mycamera.utils.PLog
import com.hinnka.mycamera.utils.StartupTrace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MyCameraApplication : Application() {
    private val applicationScope = MainScope()

    override fun onCreate() {
        super.onCreate()
        StartupTrace.mark("Application.onCreate start")
        instance = this
        StartupTrace.measure("BuglyHelper.init") {
            BuglyHelper.init(this)
        }
        val contentRepository = ContentRepository.getInstance(this)
        StartupTrace.measure("ContentRepository.initialize") {
            contentRepository.initialize()
        }
        clearLegacyCreativeShortcuts()
        recoverPrivateGalleryIndex()
//        AppUpdateManager.startSilentUpdate(this)

        val userPreferencesRepository = contentRepository.userPreferencesRepository
        applicationScope.launch {
            // Capture, DNG writing and DNG reading all read the policy's mode directly.
            userPreferencesRepository.userPreferences.map { it.rawColorCalibrationMode }
                .distinctUntilChanged()
                .collect { RawColorCalibrationPolicy.mode = it }
        }
        StartupTrace.mark("Application.onCreate end")
    }

    private fun recoverPrivateGalleryIndex() {
        applicationScope.launch {
            try {
                val result = GalleryManager.recoverPrivatePhotoDirectoryToDatabase(this@MyCameraApplication)
                PLog.d(
                    TAG,
                    "Private gallery recovery: scanned=${result.scannedCount}, " +
                        "restored=${result.restoredCount}, existing=${result.skippedExistingCount}, " +
                        "unsupported=${result.skippedUnsupportedCount}, failed=${result.failedCount}"
                )
            } catch (e: Exception) {
                PLog.e(TAG, "Private gallery recovery failed", e)
            }
        }
    }

    private fun clearLegacyCreativeShortcuts() {
        runCatching {
            val manager = getSystemService(android.content.pm.ShortcutManager::class.java)
            manager?.removeAllDynamicShortcuts()
            manager?.disableShortcuts(listOf("phantom_toggle", "lut_manage"))
        }
    }

    companion object {
        private const val TAG = "MyCameraApplication"

        lateinit var instance: MyCameraApplication

        @SuppressLint("StaticFieldLeak")
        lateinit var phantomService: PhantomService

        fun updateWidgets(context: Context) = Unit
    }
}
