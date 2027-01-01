package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.HandSweep
import dev.fitface.studio.core.model.HandPivot

/** Edits the native Hand fields in place. */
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

    fun setPivot(source: Fit3Container, style: String, index: Int, sequenceId: Int,
        x: Int, y: Int, pivot: HandPivot,
    ): StructuralEdit {
        StructuralEditor.requireValidAndTight(source)
        val (entry, hand) = StyleWidgetMatch.resolve(source, listOf(style)) { _, records ->
            records.singleOrNull { it.globalIndex == index && it.widgetType == WIDGET_HAND &&
                it.sequenceId == sequenceId && it.x == x && it.y == y }
        }.single()
        val image = FaceRecordParser.resourceImages(entry, hand).single()
        if (!pivot.fits(image.width, image.height)) {
            throw Fit3FormatException("The pivot must be within the hand image.")
        }
        val data = entry.data.copyOf().apply {
            putU16(hand.fieldOffset(0x20), pivot.x)
            putU16(hand.fieldOffset(0x22), pivot.y)
        }
        return StructuralEditor.rebuild(source, mapOf(entry.index to data))
    }
}
