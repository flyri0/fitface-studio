package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.SpriteSource
import dev.fitface.studio.core.model.drawLeft
import dev.fitface.studio.core.model.drawTop
import java.io.ByteArrayOutputStream

/** An appended type-3 widget with one native raster per slot. */
object SpriteWidget {
    fun insert(
        target: Fit3Container,
        variant: String,
        source: SpriteSource,
        width: Int,
        height: Int,
        frames: List<IntArray>,
    ): WidgetImportEdit {
        StructuralEditor.requireValidAndTight(target)
        val entry = StyleWidgetMatch.requireVariantEntry(target.entryByBasename(variant))
        val panel = FaceRecordParser.panelSize(entry)
        require(width in 1..panel.width && height in 1 until panel.height) { "Sprite frames must fit the face." }
        require(frames.size == source.frameCount && frames.all { it.size == width * height }) {
            "The reading requires ${source.frameCount} equally sized frames."
        }
        val records = FaceRecordParser.scanWidgets(entry)
        if (records.size >= WidgetImporter.ROOT_TARGET || records.withIndex().any { (i, record) -> record.globalIndex != i }) {
            throw Fit3FormatException("The target widget table cannot accept another record.")
        }
        val header = StyleHeader.parse(entry)
        if (header.computedImageOffset != header.storedImageOffset ||
            header.storedImageOffset + header.imageBytes != entry.size) {
            throw Fit3FormatException("The target style is not tightly packed.")
        }
        val alpha = frames.any { pixels -> pixels.any { it ushr 24 != 0xFF } }
        val offsets = IntArray(frames.size)
        val images = ByteArrayOutputStream().apply {
            frames.forEachIndexed { index, pixels ->
                offsets[index] = size()
                write(PictureWidget.imageRecord(width, height, pixels, forceAlpha = alpha))
            }
        }.toByteArray()
        val left = (panel.width - width) / 2
        val top = (panel.height - height) / 2
        fun record(index: Int, imageBase: Int) = ByteArray(0x24 + offsets.size * 4).apply {
            putU32(0, WIDGET_SPRITE.toLong())
            putU32(0x04, source.id.toLong())
            putU32(0x0C, (index.toLong() shl 16) or size.toLong())
            putU16(0x18, left)
            putU16(0x1A, top)
            // The native battery in face 00001 uses mode 1 and 11 frames.
            if (source == SpriteSource.BATTERY) putU16(0x1C, 1)
            putU32(0x20, offsets.size.toLong())
            offsets.forEachIndexed { slot, offset -> putU32(0x24 + slot * 4, (imageBase + offset).toLong()) }
        }
        val oldWidgets = entry.data.copyOfRange(STYLE_HEADER_SIZE, header.storedImageOffset)
        val oldImages = entry.data.copyOfRange(header.storedImageOffset, entry.size)
        val payload = WidgetImporter.styleBytes(entry.data, oldWidgets + record(records.size, header.imageBytes),
            records.size + 1, oldImages + images, header.fontBindingCount)
        val edit = StructuralEditor.rebuild(target, mapOf(entry.index to payload))
        val result = edit.container.entryByBasename(variant)
        val guide = FaceRecordParser.widgetGuides(result).last()
        check(guide.globalIndex == records.size && guide.readingSources == listOf(source.id) &&
            guide.frameCount == source.frameCount && guide.drawLeft == left && guide.drawTop == top &&
            guide.width == width && guide.height == height)
        val baseline = WidgetImporter.styleBytes(entry.data, record(0, 0), 1, images, header.fontBindingCount)
        return WidgetImportEdit(edit, guide.globalIndex, entry.copy(data = baseline, size = baseline.size), emptyMap())
    }
}
