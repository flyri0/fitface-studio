package dev.fitface.studio.feature.editor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun SpriteFramesDialog(
    editor: SpriteFramesState,
    scopeLabel: String?,
    isWorking: Boolean,
    onDismiss: () -> Unit,
    onChange: (Int, String?) -> Unit,
) {
    var index by rememberSaveable(editor.target) { mutableIntStateOf(0) }
    var picking by rememberSaveable(editor.target) { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { onChange(picking, it.toString()) }
    }
    val frames = editor.frames
    val frame = frames?.getOrNull(index)
    val hand = editor.target.isHand
    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        title = { Text(stringResource(if (hand) R.string.editor_hand_image else R.string.editor_sprite_frames)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isWorking || (frames == null && editor.error == null)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (frames != null && frame != null) {
                    scopeLabel?.let { Text(stringResource(R.string.editor_sprite_frames_scope, it)) }
                    if (!hand) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(frames, key = { it.index }) { choice ->
                                FilterChip(
                                    selected = index == choice.index,
                                    onClick = { index = choice.index },
                                    enabled = !isWorking,
                                    label = { Text(stringResource(R.string.editor_sprite_frame, choice.index + 1)) },
                                    leadingIcon = { Image(choice.preview.rememberBitmap(), null, Modifier.size(24.dp)) },
                                )
                            }
                        }
                    }
                    Image(
                        frame.preview.rememberBitmap(),
                        contentDescription = if (hand) stringResource(R.string.editor_hand_image)
                            else stringResource(R.string.editor_sprite_frame, index + 1),
                        modifier = Modifier.align(Alignment.CenterHorizontally).size(104.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    val resolution = if (hand) R.string.editor_hand_image_resolution else R.string.editor_sprite_frame_resolution
                    Text(stringResource(resolution, frame.originalWidth, frame.originalHeight))
                    if (frame.linkedIndices.isNotEmpty()) {
                        Text(stringResource(R.string.editor_sprite_frames_linked,
                            frame.linkedIndices.joinToString(", ") { (it + 1).toString() }))
                    }
                    if (frame.sharedWithWidgets) Text(stringResource(R.string.editor_sprite_frames_shared))
                    if (frame.opaque) Text(stringResource(R.string.editor_sprite_frames_opaque))
                    if (frame.edited) {
                        TextButton(onClick = { onChange(index, null) }, enabled = !isWorking) {
                            Text(stringResource(if (hand) R.string.editor_hand_image_restore else R.string.editor_sprite_frame_restore))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                picking = index
                picker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
            }, enabled = frame != null && !isWorking) {
                Text(stringResource(R.string.editor_sprite_frame_replace))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isWorking) {
                Text(stringResource(R.string.editor_sprite_frames_done))
            }
        },
    )
}
