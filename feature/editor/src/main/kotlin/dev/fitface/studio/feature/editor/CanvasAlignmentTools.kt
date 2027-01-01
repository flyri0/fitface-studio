package dev.fitface.studio.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.WidgetGuide
import dev.fitface.studio.core.model.drawLeft
import dev.fitface.studio.core.model.drawTop
import dev.fitface.studio.core.model.visualBounds
import kotlin.math.abs
import kotlin.math.roundToInt

internal const val CANVAS_GRID_STEP = 8
private const val ALIGN_CAPTURE_PX = 7f
private const val ALIGN_RELEASE_PX = 11f
private const val ALIGN_SWITCH_PX = 3f

internal data class CanvasAlignment(val grid: Boolean = false, val snap: Boolean = true, val guides: Boolean = true)

internal data class AlignmentBox(val left: Int, val top: Int, val width: Int, val height: Int)

internal fun WidgetGuide.alignmentBox(): AlignmentBox = visualBounds.let {
    AlignmentBox(drawLeft + it.left, drawTop + it.top, it.width, it.height)
}

internal fun stationaryAlignmentPeers(widgets: List<WidgetGuide>, movingIndex: Int?): List<WidgetGuide> {
    if (movingIndex == null) return widgets.filter { it.placement.isVisibleOnCanvas }
    // Native alignment moves attached widgets along with their anchor.
    val attached = widgets.groupBy { it.alignedToGlobalIndex }
    val moving = mutableSetOf(movingIndex)
    val pending = ArrayDeque(listOf(movingIndex))
    while (pending.isNotEmpty()) {
        attached[pending.removeFirst()].orEmpty().forEach { child ->
            if (moving.add(child.globalIndex)) pending.addLast(child.globalIndex)
        }
    }
    return widgets.filter { it.placement.isVisibleOnCanvas && it.globalIndex !in moving }
}

internal data class AlignedAxis(val position: Float, val line: Float? = null, val lockedToObject: Boolean = false)

internal fun alignDragAxis(
    position: Float,
    extent: Int,
    references: List<Pair<Int, Int>>,
    settings: CanvasAlignment,
    drawOffset: Int = 0,
    previous: AlignedAxis? = null,
    constrain: (Float) -> Float = { it },
): AlignedAxis {
    if (!settings.snap && !settings.guides) return AlignedAxis(position)

    fun anchor(line: Float, offset: Float): AlignedAxis {
        // The watch stores whole pixels. Draw the same position the drop will write.
        val stored = (line - offset - drawOffset).roundToInt().toFloat()
        return AlignedAxis(stored, line, lockedToObject = true)
    }

    val targets = references.flatMap { (start, size) ->
        val left = start.toFloat()
        val right = (start + size).toFloat()
        // Centre lines align centres. Edges also meet opposite edges for flush placement.
        listOf(
            anchor(left, 0f), anchor(right, extent.toFloat()),
            anchor(left + size / 2f, extent / 2f),
            anchor(left, extent.toFloat()), anchor(right, 0f),
        )
    }.filter { constrain(it.position) == it.position }
    val closest = targets.minByOrNull { abs(it.position - position) }
    if (!settings.snap) {
        return AlignedAxis(position, closest?.line?.takeIf { closest.position == position.roundToInt().toFloat() })
    }

    val nearby = closest?.takeIf { abs(it.position - position) <= ALIGN_CAPTURE_PX }
    val held = previous?.takeIf {
        it.lockedToObject && it in targets && abs(it.position - position) <= ALIGN_RELEASE_PX
    }
    if (held != null && (nearby == null ||
            abs(held.position - position) <= abs(nearby.position - position) + ALIGN_SWITCH_PX)
    ) return held
    if (nearby != null) return nearby

    if (settings.grid) {
        val line = ((position + drawOffset) / CANVAS_GRID_STEP).roundToInt() * CANVAS_GRID_STEP.toFloat()
        val stored = line - drawOffset
        if (constrain(stored) == stored) return AlignedAxis(stored, line)
    }
    return AlignedAxis(position)
}

@Composable
internal fun CanvasAlignmentDialog(
    settings: CanvasAlignment,
    onSettings: (CanvasAlignment) -> Unit,
    panel: AlignmentBox,
    widget: WidgetGuide?,
    candidates: List<WidgetGuide>,
    onPlace: (Int, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var referenceIndex by rememberSaveable(widget?.globalIndex) { mutableStateOf<Int?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val others = stationaryAlignmentPeers(candidates, widget?.globalIndex)
    val reference = others.firstOrNull { it.globalIndex == referenceIndex }
    val target = reference?.alignmentBox() ?: panel
    fun align(horizontal: Boolean, anchor: Int) {
        val selected = widget?.takeIf { it.canEditPosition } ?: return
        val box = selected.alignmentBox()
        val bounds = selected.visualBounds
        val horizontalDelta = ((target.width - box.width) * anchor / 2.0).roundToInt()
        val verticalDelta = ((target.height - box.height) * anchor / 2.0).roundToInt()
        onPlace(selected.globalIndex,
            if (horizontal) target.left + horizontalDelta - bounds.left else selected.drawLeft,
            if (horizontal) selected.drawTop else target.top + verticalDelta - bounds.top)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_canvas_alignment)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AlignmentToggle(stringResource(R.string.editor_canvas_snap), settings.snap) { onSettings(settings.copy(snap = it)) }
                AlignmentToggle(stringResource(R.string.editor_canvas_grid), settings.grid) { onSettings(settings.copy(grid = it)) }
                AlignmentToggle(stringResource(R.string.editor_canvas_guides), settings.guides) { onSettings(settings.copy(guides = it)) }
                if (widget?.canEditPosition == true) {
                    Box {
                        TextButton(onClick = { choosing = true }) {
                            Text(stringResource(R.string.editor_align_to,
                                reference?.readingLabel() ?: stringResource(R.string.editor_align_canvas)))
                        }
                        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.editor_align_canvas)) },
                                onClick = { referenceIndex = null; choosing = false })
                            others.forEach { item ->
                                DropdownMenuItem(text = {
                                    Text(stringResource(R.string.editor_align_reference_widget, item.globalIndex, item.readingLabel()))
                                }, onClick = { referenceIndex = item.globalIndex; choosing = false })
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { align(true, 0) }) { Text(stringResource(R.string.editor_align_left)) }
                        TextButton(onClick = { align(true, 1) }) { Text(stringResource(R.string.editor_align_center)) }
                        TextButton(onClick = { align(true, 2) }) { Text(stringResource(R.string.editor_align_right)) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { align(false, 0) }) { Text(stringResource(R.string.editor_align_top)) }
                        TextButton(onClick = { align(false, 1) }) { Text(stringResource(R.string.editor_align_middle)) }
                        TextButton(onClick = { align(false, 2) }) { Text(stringResource(R.string.editor_align_bottom)) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_sprite_frames_done)) } },
    )
}

@Composable
private fun AlignmentToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}
