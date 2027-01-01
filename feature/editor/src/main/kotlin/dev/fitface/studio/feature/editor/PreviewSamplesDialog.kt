package dev.fitface.studio.feature.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.EditorSnapshot
import dev.fitface.studio.core.model.PreviewMetric
import dev.fitface.studio.core.model.PreviewSamples
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
internal fun PreviewSamplesDialog(
    snapshot: EditorSnapshot,
    enabled: Boolean,
    onApply: (PreviewSamples) -> Unit,
    onDismiss: () -> Unit,
) {
    val initial = snapshot.previewSamples
    val sources = snapshot.widgets.flatMap { it.readingSources }.toSet()
    val hasClock = sources.any { it in PreviewSamples.clockSources }
    val hasSecondClock = sources.any { it in PreviewSamples.secondClockSources }
    val metrics = PreviewMetric.entries.filter { it.source in sources }
    val hasReadings = hasClock || hasSecondClock || metrics.isNotEmpty()
    val clock = rememberSampleClock(initial.clock)
    val secondClock = rememberSampleClock(initial.secondClock)
    val primary = clock.value()
    val secondary = secondClock.value()
    val fields = metrics.associateWith { metric ->
        key(metric) { rememberSaveable { mutableStateOf(initial[metric].toString()) } }
    }
    val values = fields.mapValues { (metric, input) ->
        input.value.trim().toIntOrNull()?.takeIf { it in metric.range }
    }
    val updated = if (primary != null && secondary != null && values.values.none { it == null }) {
        val readings = initial.readings.toMutableMap()
        for ((metric, value) in values) {
            if (value == metric.defaultValue) readings.remove(metric)
            else readings[metric] = requireNotNull(value)
        }
        PreviewSamples(primary, secondary, readings)
    } else null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.editor_sample_data)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(if (hasReadings) R.string.editor_sample_hint else R.string.editor_sample_empty))
                if (hasClock) {
                    SampleClockFields(R.string.editor_sample_clock, clock)
                }
                if (hasSecondClock) {
                    SampleClockFields(R.string.editor_sample_second_clock, secondClock)
                }
                for ((metric, input) in fields) {
                    SampleField(
                        input, metric.label(),
                        stringResource(R.string.editor_sample_range, metric.range.first, metric.range.last),
                        values[metric] == null,
                    )
                }
                if (initial != PreviewSamples.DEFAULT) {
                    TextButton(onClick = { onApply(PreviewSamples.DEFAULT) }, enabled = enabled) {
                        Text(stringResource(R.string.editor_sample_defaults))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = enabled && hasReadings && updated != null,
                onClick = { updated?.let(onApply) },
            ) { Text(stringResource(R.string.editor_sample_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.editor_cancel)) }
        },
    )
}

private val sampleTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

@Composable
private fun rememberSampleClock(initial: LocalDateTime): SampleClockDraft {
    val date = rememberSaveable { mutableStateOf(initial.toLocalDate().toString()) }
    val time = rememberSaveable { mutableStateOf(initial.toLocalTime().format(sampleTimeFormat)) }
    return SampleClockDraft(date, time)
}

private class SampleClockDraft(val date: MutableState<String>, val time: MutableState<String>) {
    val parsedDate = runCatching { LocalDate.parse(date.value.trim()) }.getOrNull()?.takeIf { it.year in 1..9999 }
    val parsedTime = runCatching { LocalTime.parse(time.value.trim()) }.getOrNull()?.takeIf { it.nano == 0 }

    fun value(): LocalDateTime? = if (parsedDate != null && parsedTime != null) {
        LocalDateTime.of(parsedDate, parsedTime)
    } else null
}

@Composable
private fun SampleClockFields(@StringRes title: Int, draft: SampleClockDraft) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    SampleField(draft.date, R.string.editor_sample_date, "yyyy-MM-dd", draft.parsedDate == null)
    SampleField(draft.time, R.string.editor_sample_time, "HH:mm:ss", draft.parsedTime == null)
}

@Composable
private fun SampleField(
    input: MutableState<String>,
    @StringRes label: Int,
    hint: String,
    invalid: Boolean,
) {
    OutlinedTextField(
        value = input.value,
        onValueChange = { input.value = it },
        label = { Text(stringResource(label)) },
        supportingText = { Text(hint) },
        isError = invalid,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@StringRes
private fun PreviewMetric.label(): Int = when (this) {
    PreviewMetric.STEPS -> R.string.editor_sample_steps
    PreviewMetric.BATTERY -> R.string.editor_sample_battery
    PreviewMetric.HEART_RATE -> R.string.editor_sample_heart_rate
    PreviewMetric.CALORIES -> R.string.editor_sample_calories
    PreviewMetric.DISTANCE -> R.string.editor_sample_distance
    PreviewMetric.TEMPERATURE -> R.string.editor_sample_temperature
    PreviewMetric.WEATHER_ICON -> R.string.editor_sample_weather
    PreviewMetric.SOURCE_70 -> R.string.editor_sample_source_70
    PreviewMetric.ACTIVE_MINUTES -> R.string.editor_sample_active_minutes
    PreviewMetric.FLOORS -> R.string.editor_sample_floors
    PreviewMetric.BLOOD_OXYGEN -> R.string.editor_sample_blood_oxygen
    PreviewMetric.SLEEP -> R.string.editor_sample_sleep
    PreviewMetric.WATER -> R.string.editor_sample_water
}
