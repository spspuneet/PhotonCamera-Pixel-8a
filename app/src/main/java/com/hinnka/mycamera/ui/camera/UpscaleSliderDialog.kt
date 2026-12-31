package com.hinnka.mycamera.ui.camera

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hinnka.mycamera.R
import com.hinnka.mycamera.camera.MultiFrameConfig
import java.util.Locale

internal fun upscaleLabel(scale: Float): String =
    java.text.NumberFormat.getNumberInstance(Locale.getDefault()).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }.format(scale.toDouble()) + "×"

@Composable
internal fun UpscaleSliderDialog(scale: Float, onDismiss: () -> Unit, onApply: (Float) -> Unit) {
    var selected by remember { mutableStateOf(MultiFrameConfig.normalizeOutputScale(scale)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.photo_upscale_title)) },
        text = {
            Column {
                Text(stringResource(R.string.photo_upscale_value, upscaleLabel(selected)))
                Slider(
                    value = selected,
                    onValueChange = { selected = it },
                    valueRange = 1f..2f,
                    steps = 3,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                Text(stringResource(R.string.photo_upscale_help))
            }
        },
        confirmButton = { TextButton(onClick = { onApply(selected); onDismiss() }) { Text(stringResource(R.string.photo_upscale_apply)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }
    )
}
