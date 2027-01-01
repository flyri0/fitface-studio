package dev.fitface.studio.feature.editor

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.SpriteSource
import java.time.DayOfWeek
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val spriteImageTypes = arrayOf("image/png", "image/jpeg", "image/webp")

@Composable
internal fun SpriteCreationDialog(
    draft: SpriteDraft,
    scopeLabel: String?,
    working: Boolean,
    onSource: (SpriteSource) -> Unit,
    onSize: (String) -> Unit,
    onFiles: (SpriteSource, Int?, List<SpriteImageFile>) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    var requestSource by rememberSaveable { mutableIntStateOf(draft.source.id) }
    var requestSlot by rememberSaveable { mutableIntStateOf(0) }
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    fun accept(uris: List<Uri>, slot: Int?) {
        val source = SpriteSource.forId(requestSource) ?: return
        if (uris.isEmpty()) return
        scope.launch {
            val files = withContext(Dispatchers.IO) { uris.map { SpriteImageFile(it.toString(), imageName(resolver, it)) } }
            onFiles(source, slot, files)
        }
    }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { accept(listOf(it), requestSlot) }
    }
    val batch = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { accept(it, null) }
    val sizeValid = draft.maxSide.toIntOrNull()?.let { it in 16..402 } == true
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text(stringResource(R.string.editor_create_sprite)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
                scopeLabel?.let { Text(stringResource(R.string.editor_sprite_frames_scope, it)) }
                Box {
                    TextButton(onClick = { choosingSource = true }, enabled = !working) {
                        Text(stringResource(R.string.editor_create_sprite_source, spriteSourceName(draft.source)))
                    }
                    DropdownMenu(choosingSource, { choosingSource = false }, Modifier.heightIn(max = 320.dp)) {
                        SpriteSource.entries.groupBy { it.group }.forEach { (group, sources) ->
                            Text(stringResource(when (group) {
                                SpriteSource.Group.DATE -> R.string.editor_sprite_group_date
                                SpriteSource.Group.TIME -> R.string.editor_sprite_group_time
                                SpriteSource.Group.READING -> R.string.editor_sprite_group_reading
                            }), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.titleSmall)
                            sources.forEach { source ->
                                DropdownMenuItem(text = { Text(spriteSourceName(source)) }, onClick = {
                                    choosingSource = false
                                    onSource(source)
                                })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    draft.maxSide, onSize, Modifier.fillMaxWidth(), enabled = !working, singleLine = true,
                    label = { Text(stringResource(R.string.editor_sprite_max_side)) },
                    supportingText = { Text(stringResource(R.string.editor_sprite_max_side_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = !sizeValid,
                )
                Text(stringResource(R.string.editor_sprite_chosen_frames, draft.files.size, draft.source.frameCount))
                if (draft.source == SpriteSource.DAY_TENS || draft.source == SpriteSource.DAY_UNITS) {
                    Text(stringResource(R.string.editor_sprite_day_hint))
                }
                if (draft.source.id in 25..28) Text(stringResource(R.string.editor_sprite_year_hint))
                TextButton(onClick = {
                    requestSource = draft.source.id
                    batch.launch(spriteImageTypes)
                }, enabled = !working) { Text(stringResource(R.string.editor_sprite_pick_batch)) }
                Text(stringResource(R.string.editor_sprite_order_hint))
                if (draft.wrongBatchSize) {
                    Text(stringResource(R.string.editor_sprite_batch_error, draft.source.frameCount),
                        color = MaterialTheme.colorScheme.error)
                }
                draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                repeat(draft.source.frameCount) { slot ->
                    TextButton(
                        onClick = {
                            requestSource = draft.source.id
                            requestSlot = slot
                            single.launch(spriteImageTypes)
                        },
                        enabled = !working,
                    ) {
                        val selected = draft.files[slot]?.name ?: stringResource(R.string.editor_sprite_pick_frame)
                        Text(stringResource(R.string.editor_sprite_slot, spriteSlotName(draft.source, slot), selected),
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onAdd, enabled = !working && sizeValid && draft.files.size == draft.source.frameCount) {
                Text(stringResource(R.string.editor_create_sprite))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !working) { Text(stringResource(R.string.editor_cancel)) } },
    )
}

private fun imageName(resolver: ContentResolver, uri: Uri): String =
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

@Composable
private fun spriteSlotName(source: SpriteSource, slot: Int): String = when {
    source == SpriteSource.WEEKDAY -> DayOfWeek.of(slot + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())
    source == SpriteSource.MONTH -> Month.of(slot + 1).getDisplayName(TextStyle.FULL, Locale.getDefault())
    source == SpriteSource.AM_PM || source == SpriteSource.SECOND_CLOCK_AM_PM -> if (slot == 0) "AM" else "PM"
    source.usesProgress -> "${slot * 10}%"
    source == SpriteSource.WEATHER -> slot.toString().padStart(2, '0')
    else -> slot.toString()
}

@Composable
private fun spriteSourceName(source: SpriteSource): String =
    stringResource(spriteSourceResource(source))

private fun spriteSourceResource(source: SpriteSource): Int = when (source) {
    SpriteSource.WEEKDAY -> R.string.editor_sprite_source_weekday
    SpriteSource.DAY_TENS -> R.string.editor_sprite_source_day_tens
    SpriteSource.DAY_UNITS -> R.string.editor_sprite_source_day_units
    SpriteSource.MONTH -> R.string.editor_sprite_source_month
    SpriteSource.MONTH_TENS -> R.string.editor_sprite_source_month_tens
    SpriteSource.MONTH_UNITS -> R.string.editor_sprite_source_month_units
    SpriteSource.YEAR_THOUSANDS -> R.string.editor_sprite_source_year_thousands
    SpriteSource.YEAR_HUNDREDS -> R.string.editor_sprite_source_year_hundreds
    SpriteSource.YEAR_TENS -> R.string.editor_sprite_source_year_tens
    SpriteSource.YEAR_UNITS -> R.string.editor_sprite_source_year_units
    SpriteSource.HOUR -> R.string.editor_sprite_source_hour
    SpriteSource.HOUR_TENS -> R.string.editor_sprite_source_hour_tens
    SpriteSource.HOUR_UNITS -> R.string.editor_sprite_source_hour_units
    SpriteSource.AM_PM -> R.string.editor_sprite_source_am_pm
    SpriteSource.MINUTE_TENS -> R.string.editor_sprite_source_minute_tens
    SpriteSource.MINUTE_UNITS -> R.string.editor_sprite_source_minute_units
    SpriteSource.SECOND_TENS -> R.string.editor_sprite_source_second_tens
    SpriteSource.SECOND_UNITS -> R.string.editor_sprite_source_second_units
    SpriteSource.SECOND_CLOCK_HOUR_TENS -> R.string.editor_sprite_source_second_clock_hour_tens
    SpriteSource.SECOND_CLOCK_HOUR_UNITS -> R.string.editor_sprite_source_second_clock_hour_units
    SpriteSource.SECOND_CLOCK_MINUTE_TENS -> R.string.editor_sprite_source_second_clock_minute_tens
    SpriteSource.SECOND_CLOCK_MINUTE_UNITS -> R.string.editor_sprite_source_second_clock_minute_units
    SpriteSource.HOUR_PLUS_TWO -> R.string.editor_sprite_source_hour_plus_two
    SpriteSource.HOUR_PLUS_FOUR -> R.string.editor_sprite_source_hour_plus_four
    SpriteSource.HOUR_PLUS_SIX -> R.string.editor_sprite_source_hour_plus_six
    SpriteSource.SECOND_CLOCK_AM_PM -> R.string.editor_sprite_source_second_clock_am_pm
    SpriteSource.BATTERY -> R.string.editor_sprite_source_battery
    SpriteSource.WEATHER -> R.string.editor_sprite_source_weather
    SpriteSource.STEPS -> R.string.editor_sprite_source_steps
    SpriteSource.HEART_RATE -> R.string.editor_sprite_source_heart_rate
    SpriteSource.CALORIES -> R.string.editor_sprite_source_calories
    SpriteSource.ACTIVITY_SOURCE_70 -> R.string.editor_sprite_source_activity_source_70
    SpriteSource.ACTIVE_MINUTES -> R.string.editor_sprite_source_active_minutes
    SpriteSource.WATER -> R.string.editor_sprite_source_water
}
