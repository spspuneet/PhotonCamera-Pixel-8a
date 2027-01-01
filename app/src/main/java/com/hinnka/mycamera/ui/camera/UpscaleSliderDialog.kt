package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hinnka.mycamera.R
import com.hinnka.mycamera.camera.CameraState
import com.hinnka.mycamera.camera.MultiFrameConfig
import java.util.Locale
import kotlin.math.roundToInt

internal fun upscaleLabel(scale: Float): String =
    java.text.NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 2
    }.format(scale.toDouble()) + "×"

// Estimate the crop from the current session's actual capture stream, rather
// than the marketing sensor resolution. Rotation does not change pixel count.
private fun estimateMegapixels(state: CameraState, scale: Float, preserveZoomGrid: Boolean): Double {
    val size = state.currentCaptureSize
    val zoom = if (state.isRawCaptureEnabled && !preserveZoomGrid)
        state.zoomRatio.coerceAtLeast(1f) else 1f
    val width = maxOf(size.width, size.height).toDouble() / zoom
    val height = minOf(size.width, size.height).toDouble() / zoom
    val ratio = maxOf(state.aspectRatio.widthRatio, state.aspectRatio.heightRatio).toDouble() /
        minOf(state.aspectRatio.widthRatio, state.aspectRatio.heightRatio).coerceAtLeast(1)
    val baseWidth = minOf(width, height * ratio).roundToInt().coerceAtLeast(1)
    val baseHeight = minOf(height, width / ratio).roundToInt().coerceAtLeast(1)
    val bounded = MultiFrameConfig.boundedPhotoOutputScale(size.width, size.height, scale)
    val outW = MultiFrameConfig.scaledRawOutputDimension(baseWidth, bounded)
    val outH = MultiFrameConfig.scaledRawOutputDimension(baseHeight, bounded)
    return outW.toDouble() * outH / 1_000_000.0
}

@Composable
internal fun UpscaleSliderDialog(
    scale: Float,
    state: CameraState?,
    preserveZoomGrid: Boolean,
    onDismiss: () -> Unit,
    onApply: (Float) -> Unit,
) {
    var selected by remember { mutableStateOf((MultiFrameConfig.normalizeOutputScale(scale) * 100).roundToInt() / 100f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.photo_upscale_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(upscaleLabel(selected), style = MaterialTheme.typography.headlineMedium)
                state?.let {
                    val mp = estimateMegapixels(it, selected, preserveZoomGrid)
                    Text(stringResource(R.string.photo_upscale_estimated_mp, mp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = selected,
                    onValueChange = { selected = (it * 100f).roundToInt() / 100f },
                    valueRange = 1f..2f,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(upscaleLabel(1f), style = MaterialTheme.typography.labelSmall)
                    Text(upscaleLabel(2f), style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(selected); onDismiss() }) { Text(stringResource(R.string.photo_upscale_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
    )
}
