package dev.fitface.studio.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.fitface.studio.core.model.CompositeFont
import dev.fitface.studio.core.model.FirmwareFont
import dev.fitface.studio.core.ui.FitButton
import dev.fitface.studio.core.ui.FitButtonStyle
import dev.fitface.studio.core.ui.FitHeading
import dev.fitface.studio.core.ui.FitIconButton
import dev.fitface.studio.core.ui.InfoText

@Composable
internal fun CompositeFontControls(
    variant: String,
    widgetIndex: Int,
    font: CompositeFont,
    enabled: Boolean,
    onFont: (CompositeFont) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    var open by rememberSaveable(variant, widgetIndex) { mutableStateOf(false) }
    if (compact) {
        FitIconButton(stringResource(R.string.editor_composite_font_change), { open = true }, modifier, enabled) {
            Text(stringResource(R.string.editor_composite_font_short), style = MaterialTheme.typography.labelMedium)
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FitHeading(stringResource(R.string.editor_composite_font_heading)) {
                InfoText(stringResource(R.string.editor_composite_font_info))
            }
            Text(stringResource(R.string.editor_composite_font_current, firmwareFontName(font.selector), font.pixelSize))
            FitButton(stringResource(R.string.editor_composite_font_change), { open = true },
                Modifier.fillMaxWidth(), enabled, style = FitButtonStyle.Secondary)
        }
    }
    if (open && enabled) {
        CompositeFontDialog(font, onDismiss = { open = false }) {
            open = false
            onFont(it)
        }
    }
}

@Composable
private fun CompositeFontDialog(
    font: CompositeFont,
    onDismiss: () -> Unit,
    onFont: (CompositeFont) -> Unit,
) {
    var selector by rememberSaveable { mutableStateOf<Int?>(null) }
    var size by rememberSaveable { mutableStateOf(font.pixelSize) }
    val family = FirmwareFont.entries.firstOrNull { it.selector == selector }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (family == null) stringResource(R.string.editor_composite_font_change)
                else firmwareFontName(family.selector))
        },
        text = {
            key(selector) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.editor_composite_font_coverage))
                    Column(Modifier.selectableGroup().padding(top = 8.dp)) {
                        if (family == null) {
                            FirmwareFont.entries.forEach { option ->
                                FontChoice(firmwareFontName(option.selector), option.selector == font.selector) {
                                    size = option.sizes.minBy { kotlin.math.abs(it.toLong() - font.pixelSize) }
                                    selector = option.selector
                                }
                            }
                        } else {
                            family.sizes.forEach { option ->
                                FontChoice(stringResource(R.string.editor_composite_font_size, option), option == size) {
                                    size = option
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (family != null) {
                TextButton(onClick = { onFont(CompositeFont(family.selector, size)) }) {
                    Text(stringResource(R.string.editor_composite_font_apply))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (family == null) onDismiss() else selector = null }) {
                Text(stringResource(if (family == null) R.string.editor_cancel else R.string.editor_composite_font_back))
            }
        },
    )
}

@Composable
private fun FontChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Text(label)
    }
}

@Composable
private fun firmwareFontName(selector: Int): String = when (selector) {
    0 -> stringResource(R.string.editor_composite_font_misans)
    1 -> stringResource(R.string.editor_composite_font_roboto_regular)
    2 -> stringResource(R.string.editor_composite_font_roboto_bold)
    3 -> stringResource(R.string.editor_composite_font_roboto_medium)
    15 -> stringResource(R.string.editor_composite_font_led)
    else -> stringResource(R.string.editor_composite_font_numbered, selector)
}
