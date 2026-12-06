package com.hinnka.mycamera.utils

import android.app.ActivityManager
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.MediaCodecList
import android.os.Build
import android.os.Debug
import android.os.PowerManager

/** Public, read-only app-process capability report. Never opens a camera or records images. */
object HardwareDiagnostics {
    fun collect(context: Context): String = buildString {
        appendLine("PhotonCamera hardware report (app-visible capabilities; no measured capture FPS)")
        appendLine("Device: ${Build.MODEL} / ${Build.DEVICE}; SDK ${Build.VERSION.SDK_INT}; SoC ${Build.SOC_MODEL}")
        appendLine("Package: ${context.packageName}; ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        fun section(name: String, block: () -> Unit) {
            appendLine("\n=== ${name} ===")
            try { block() } catch (e: Exception) { appendLine("Unavailable: ${e.javaClass.simpleName}") }
        }
        val manager = context.getSystemService(CameraManager::class.java)
        section("Camera2 public and physical cameras") {
            val ids = manager.cameraIdList
            appendLine("Public IDs: ${ids.joinToString()}")
            val all = linkedSetOf<String>()
            all.addAll(ids)
            ids.forEach { id ->
                runCatching { all.addAll(manager.getCameraCharacteristics(id).physicalCameraIds) }
            }
            for (id in all) section("Camera ${id} (public=${id in ids})") {
                val c = manager.getCameraCharacteristics(id)
                fun <T> value(k: CameraCharacteristics.Key<T>) {
                    val v = c.get(k)
                    val rendered = when(v) {
                        is IntArray -> v.joinToString()
                        is LongArray -> v.joinToString()
                        is FloatArray -> v.joinToString()
                        is ByteArray -> v.joinToString()
                        is Array<*> -> v.joinToString()
                        else -> v.toString()
                    }
                    appendLine("${k.name}: ${rendered}")
                }
                value(CameraCharacteristics.LENS_FACING)
                value(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
                value(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                value(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                value(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                value(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL)
                value(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)
                value(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                value(CameraCharacteristics.SENSOR_MAX_ANALOG_SENSITIVITY)
                value(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                value(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE)
                value(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                value(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
                value(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_OIS_DATA_MODES)
                value(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_LENS_SHADING_MAP_MODES)
                value(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
                value(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
                value(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)
                val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                if (map != null) {
                    for (format in map.outputFormats) {
                        appendLine("Output format ${format}:")
                        for (size in map.getOutputSizes(format).orEmpty()) {
                            val ns = runCatching { map.getOutputMinFrameDuration(format, size) }.getOrDefault(0L)
                            val stall = runCatching { map.getOutputStallDuration(format, size) }.getOrDefault(0L)
                            appendLine("  ${size.width}x${size.height} minNs=${ns} stallNs=${stall} idealFps=${if (ns > 0) 1e9/ns else 0.0}")
                        }
                    }
                    runCatching {
                        map.highSpeedVideoSizes.forEach { size ->
                            appendLine("High speed ${size}: ${map.getHighSpeedVideoFpsRangesFor(size).joinToString()}")
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= 33) {
                    val hdr = c.get(CameraCharacteristics.REQUEST_AVAILABLE_DYNAMIC_RANGE_PROFILES)
                    appendLine("Dynamic range profile IDs: ${hdr?.supportedProfiles?.joinToString() ?: "none reported"}")
                }
                appendLine("Characteristic key names:")
                c.keys.map { it.name }.sorted().forEach { appendLine("  ${it}") }
                appendLine("Request key names (advertised, not necessarily writable):")
                c.availableCaptureRequestKeys.orEmpty().map { it.name }.sorted().forEach { appendLine("  ${it}") }
                appendLine("Result key names:")
                c.availableCaptureResultKeys.orEmpty().map { it.name }.sorted().forEach { appendLine("  ${it}") }
                if (Build.VERSION.SDK_INT >= 31 && id in ids) {
                    runCatching {
                        val ext = manager.getCameraExtensionCharacteristics(id)
                        appendLine("Camera extensions: ${ext.supportedExtensions.joinToString()}")
                        for (mode in ext.supportedExtensions) {
                            appendLine("Extension ${mode} JPEG: ${ext.getExtensionSupportedSizes(mode, ImageFormat.JPEG).joinToString()}")
                            appendLine("Extension ${mode} YUV: ${ext.getExtensionSupportedSizes(mode, ImageFormat.YUV_420_888).joinToString()}")
                        }
                    }.onFailure { appendLine("Extension query failed: ${it.javaClass.simpleName}") }
                }
            }
        }
        section("Graphics and accelerator feature flags") {
            val pm = context.packageManager
            val am = context.getSystemService(ActivityManager::class.java)
            appendLine("GLES advertised: ${am.deviceConfigurationInfo.glEsVersion}")
            pm.systemAvailableFeatures.filter {
                val n = it.name.orEmpty()
                n.contains("vulkan", true) || n.contains("neural", true) ||
                    n.contains("npu", true) || n.contains("camera", true)
            }.sortedBy { it.name }.forEach { appendLine("${it.name}: version=${it.version}") }
            appendLine("Feature flags do not prove FP16, zero-copy imports or TPU inference.")
        }
        section("MediaCodec encoders (advertised)") {
            for (codec in MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.filter { it.isEncoder }) {
                for (type in codec.supportedTypes.filter { it.startsWith("video/") }) {
                    runCatching {
                        val cap = codec.getCapabilitiesForType(type)
                        val v = cap.videoCapabilities
                        appendLine("${codec.name} ${type}: hardware=${codec.isHardwareAccelerated}; profiles=${cap.profileLevels.joinToString { "${it.profile}:${it.level}" }}")
                        for (fps in listOf(30.0,60.0,120.0,240.0)) {
                            appendLine("  3840x2160@${fps}: ${v?.areSizeAndRateSupported(3840,2160,fps)}; 1920x1080@${fps}: ${v?.areSizeAndRateSupported(1920,1080,fps)}")
                        }
                    }.onFailure { appendLine("${codec.name} ${type}: query failed") }
                }
            }
        }
        section("Motion sensors") {
            val sm = context.getSystemService(SensorManager::class.java)
            for (type in listOf(Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GYROSCOPE_UNCALIBRATED, Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_ROTATION_VECTOR)) {
                val sensor = sm.getDefaultSensor(type)
                appendLine("Type ${type}: ${sensor?.name}; minDelayUs=${sensor?.minDelay}; resolution=${sensor?.resolution}; maxRange=${sensor?.maximumRange}")
            }
        }
        section("Memory and thermal snapshot") {
            val am = context.getSystemService(ActivityManager::class.java)
            val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            appendLine("RAM total=${mem.totalMem}; available=${mem.availMem}; lowMemory=${mem.lowMemory}")
            appendLine("Java heap limit=${Runtime.getRuntime().maxMemory()}; native allocated=${Debug.getNativeHeapAllocatedSize()}; app PSS KiB=${Debug.getPss()}")
            val power = context.getSystemService(PowerManager::class.java)
            appendLine("Thermal status=${power.currentThermalStatus}; headroom(0s)=${power.getThermalHeadroom(0)}")
        }
        appendLine("\nNo camera sessions, live inference, GPU compute benchmark or permission changes were performed.")
    }
}
