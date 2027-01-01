package dev.fitface.studio.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.HandSweep
import dev.fitface.studio.core.ui.FitButton
import dev.fitface.studio.core.ui.FitButtonStyle

internal data class WidgetMotionActions(
    val onSweep: (HandSweep) -> Unit,
    val onBlink: (Int) -> Unit,
    val onOpenPivot: () -> Unit,
)

@Composable
internal fun HandSweepControl(key: Int, current: HandSweep, enabled: Boolean, onSweep: (HandSweep) -> Unit) {
    var open by rememberSaveable(key) { mutableStateOf(false) }
    FitButton(stringResource(R.string.editor_hand_sweep), { open = true }, Modifier.fillMaxWidth(),
        enabled, style = FitButtonStyle.Secondary)
    if (open) {
        var start by rememberSaveable { mutableStateOf(current.start.toString()) }
        var end by rememberSaveable { mutableStateOf(current.end.toString()) }
        val sweep = start.toIntOrNull()?.let { first -> end.toIntOrNull()?.let { HandSweep(first, it) } }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.editor_hand_sweep)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.editor_hand_sweep_help))
                    OutlinedTextField(start, { start = it.take(6) }, label = {
                        Text(stringResource(R.string.editor_hand_sweep_start))
                    }, singleLine = true)
                    OutlinedTextField(end, { end = it.take(6) }, label = {
                        Text(stringResource(R.string.editor_hand_sweep_end))
                    }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = sweep?.isSupported == true && sweep != current, onClick = {
                    sweep?.let(onSweep)
                    open = false
                }) { Text(stringResource(R.string.editor_widget_font_apply)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.editor_cancel)) } },
        )
    }
}

@Composable
internal fun ImageBlinkControl(key: Int, enabled: Boolean, onBlink: (Int) -> Unit) {
    var open by rememberSaveable(key) { mutableStateOf(false) }
    FitButton(stringResource(R.string.editor_image_blink), { open = true }, Modifier.fillMaxWidth(),
        enabled, style = FitButtonStyle.Secondary)
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.editor_image_blink)) },
            text = { Text(stringResource(R.string.editor_image_blink_help)) },
            confirmButton = {
                TextButton(onClick = { open = false; onBlink(500) }) {
                    Text(stringResource(R.string.editor_image_blink_half_second))
                }
                TextButton(onClick = { open = false; onBlink(1000) }) {
                    Text(stringResource(R.string.editor_image_blink_second))
                }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.editor_cancel)) } },
        )
    }
}
