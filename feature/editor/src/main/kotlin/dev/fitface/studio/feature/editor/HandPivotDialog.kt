package dev.fitface.studio.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.HandPivot
import dev.fitface.studio.core.model.ImageFit
import dev.fitface.studio.core.model.ImagePlacement
import dev.fitface.studio.core.model.PreviewFrame
import kotlin.math.roundToInt

@Composable
internal fun HandPivotDialog(
    editor: HandPivotState,
    scopeLabel: String?,
    isWorking: Boolean,
    onDismiss: () -> Unit,
    onApply: (HandPivot) -> Unit,
) {
    var x by rememberSaveable(editor.target) { mutableStateOf(editor.pivot.x.toString()) }
    var y by rememberSaveable(editor.target) { mutableStateOf(editor.pivot.y.toString()) }
    val image = editor.image
    val xValue = x.toIntOrNull()
    val yValue = y.toIntOrNull()
    val pivot = if (xValue != null && yValue != null && image != null) {
        HandPivot(xValue, yValue).takeIf { it.fits(image.width, image.height) }
    } else null

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        title = { Text(stringResource(R.string.editor_hand_pivot)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isWorking || (image == null && editor.error == null)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (image != null) {
                    scopeLabel?.let { Text(stringResource(R.string.editor_sprite_frames_scope, it)) }
                    Text(stringResource(R.string.editor_hand_pivot_help))
                    PivotArtwork(image, pivot, !isWorking) { picked ->
                        x = picked.x.toString()
                        y = picked.y.toString()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            x, { x = it.take(6) }, modifier = Modifier.weight(1f), enabled = !isWorking,
                            label = { Text(stringResource(R.string.editor_hand_pivot_x)) },
                            supportingText = { Text(stringResource(R.string.editor_hand_pivot_range, image.width)) },
                            isError = xValue == null || xValue !in 0..image.width,
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        OutlinedTextField(
                            y, { y = it.take(6) }, modifier = Modifier.weight(1f), enabled = !isWorking,
                            label = { Text(stringResource(R.string.editor_hand_pivot_y)) },
                            supportingText = { Text(stringResource(R.string.editor_hand_pivot_range, image.height)) },
                            isError = yValue == null || yValue !in 0..image.height,
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isWorking && pivot != null && pivot != editor.pivot,
                onClick = { pivot?.let(onApply) },
            ) { Text(stringResource(R.string.editor_hand_pivot_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isWorking) { Text(stringResource(R.string.editor_cancel)) } },
    )
}

private val pivotArtworkPlacement = ImagePlacement(fit = ImageFit.CONTAIN)

@Composable
private fun PivotArtwork(image: PreviewFrame, pivot: HandPivot?, enabled: Boolean, onPick: (HandPivot) -> Unit) {
    val pick by rememberUpdatedState(onPick)
    val outline = MaterialTheme.colorScheme.outline
    fun imageRect(width: Float, height: Float): Rect {
        val (offset, size) = fittedRect(image.width, image.height, width, height, pivotArtworkPlacement)
        return Rect(offset, size)
    }
    Box(Modifier.fillMaxWidth().height(168.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Image(image.rememberBitmap(), stringResource(R.string.editor_hand_image), Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().pointerInput(image, enabled) {
            if (enabled) detectTapGestures { point ->
                val rect = imageRect(size.width.toFloat(), size.height.toFloat())
                if (point in rect) {
                    pick(HandPivot(
                        ((point.x - rect.left) * image.width / rect.width).roundToInt().coerceIn(0, image.width),
                        ((point.y - rect.top) * image.height / rect.height).roundToInt().coerceIn(0, image.height),
                    ))
                }
            }
        }) {
            val rect = imageRect(size.width, size.height)
            drawRect(outline, topLeft = rect.topLeft, size = rect.size, style = Stroke(1.dp.toPx()))
            if (pivot != null) {
                val point = Offset(
                    rect.left + rect.width * pivot.x / image.width,
                    rect.top + rect.height * pivot.y / image.height,
                )
                drawCircle(Color.Black, radius = 5.dp.toPx(), center = point, style = Stroke(3.dp.toPx()))
                drawCircle(Color.White, radius = 5.dp.toPx(), center = point, style = Stroke(1.dp.toPx()))
                drawCircle(Color.White, radius = 1.dp.toPx(), center = point)
            }
        }
    }
}
