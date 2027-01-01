package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.HandSweep

/** Changes the native reading range's endpoint angles while keeping its pivot and source. */
object WidgetHandEditor {
    fun setSweep(
        source: Fit3Container,
        indices: Map<String, Int>,
        sequenceId: Int,
        x: Int,
        y: Int,
        sweep: HandSweep,
    ): StructuralEdit {
        if (!sweep.isSupported) throw Fit3FormatException("The hand's sweep must span at most 360 degrees.")
        StructuralEditor.requireValidAndTight(source)
        val matches = StyleWidgetMatch.resolve(source, indices.keys.toList(), indices) { entry, records ->
            records.singleOrNull { it.globalIndex == indices[entry.basename] && it.widgetType == WIDGET_HAND &&
                it.sequenceId == sequenceId && it.x == x && it.y == y }
        }
        val changes = matches.associate { (entry, hand) ->
            entry.index to entry.data.copyOf().also {
                it.putU16(hand.fieldOffset(0x24), sweep.start and 0xFFFF)
                it.putU16(hand.fieldOffset(0x26), sweep.end and 0xFFFF)
            }
        }
        return StructuralEditor.rebuild(source, changes)
    }
}
