package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.AOD_ENTRY_NAME
import dev.fitface.studio.core.model.WidgetPlacement
import dev.fitface.studio.core.model.drawLeft
import dev.fitface.studio.core.model.drawTop

/** Replaces a still picture with a two-frame Animation at the same position and layer. */
object BlinkingImage {
    fun enable(
        source: Fit3Container,
        variant: String,
        index: Int,
        sequenceId: Int,
        x: Int,
        y: Int,
        periodMs: Int,
    ): StructuralEdit {
        require(periodMs in setOf(500, 1000)) { "Choose a blink interval of 500 or 1000 ms." }
        if (variant == AOD_ENTRY_NAME) throw Fit3FormatException("Blinking is available on numbered styles.")
        StructuralEditor.requireValidAndTight(source)
        val entry = StyleWidgetMatch.requireVariantEntry(source.entryByBasename(variant))
        val record = FaceRecordParser.scanWidgets(entry).singleOrNull {
            it.globalIndex == index && it.widgetType == WIDGET_STATIC && it.sequenceId == sequenceId &&
                it.x == x && it.y == y
        } ?: throw Fit3FormatException("Select the still image again.")
        val guide = FaceRecordParser.widgetGuides(entry).single { it.globalIndex == index }
        if (guide.placement != WidgetPlacement.CANVAS ||
            guide.drawLeft !in Short.MIN_VALUE..Short.MAX_VALUE || guide.drawTop !in Short.MIN_VALUE..Short.MAX_VALUE) {
            throw Fit3FormatException("Select a still image placed on the canvas.")
        }
        val image = FaceRecordParser.resourceImages(entry, record).single()
        val visible = FaceRecordParser.decodeImage(entry, image)
        val on = MovingPicture.frameRecord(visible.width, visible.height, visible.argb)
        val off = MovingPicture.frameRecord(visible.width, visible.height, IntArray(visible.argb.size))
        val header = StyleHeader.parse(entry)
        val timed = ByteArray(48).also {
            it.putU32(0, WIDGET_ANIMATION.toLong())
            it.putU32(0x0C, ((index shl 16) or it.size).toLong() and 0xFFFF_FFFFL)
            it.putU16(0x18, guide.drawLeft and 0xFFFF)
            it.putU16(0x1A, guide.drawTop and 0xFFFF)
            it[0x24] = 2
            it[0x25] = 0xFF.toByte()
            it.putU16(0x26, periodMs)
            it.putU32(0x28, header.imageBytes)
            it.putU32(0x2C, header.imageBytes + on.size)
        }
        val bytes = WidgetImporter.styleBytes(entry.data,
            entry.data.copyOfRange(STYLE_HEADER_SIZE, record.recordOffset) + timed +
                entry.data.copyOfRange(record.recordOffset + record.recordSize, header.storedImageOffset),
            header.widgetCount, entry.data.copyOfRange(header.storedImageOffset, entry.data.size) + on + off,
            header.fontBindingCount)
        val result = StructuralEditor.rebuild(source, mapOf(entry.index to bytes))
        val before = FaceRecordParser.widgetGuides(entry)
        val after = FaceRecordParser.widgetGuides(result.container.entryByBasename(variant))
        if (before.zip(after).any { (a, b) ->
            a.globalIndex != b.globalIndex || a.drawLeft != b.drawLeft || a.drawTop != b.drawTop ||
                a.width != b.width || a.height != b.height
        }) throw Fit3FormatException("Blinking would change a widget's position.")
        return result
    }
}
