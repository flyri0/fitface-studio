package dev.fitface.studio.core.format

/** Frame table order is the Sprite's live-reading order. Several positions can name one raster. */
object SpriteFrameArtwork {
    fun images(entry: ContainerEntry, record: WidgetRecord): List<ImageRecord> {
        require(record.widgetType == WIDGET_SPRITE)
        return FaceRecordParser.imagePointerFields(record, FaceRecordParser.imagesByRelativeOffset(entry)).map { it.image }
    }

    fun imagesUsedByOtherWidgets(entry: ContainerEntry, index: Int): Set<Int> {
        val relative = FaceRecordParser.imagesByRelativeOffset(entry)
        return FaceRecordParser.scanWidgets(entry).filter { it.globalIndex != index }
            .flatMap { record -> FaceRecordParser.imagePointerFields(record, relative).map { it.image.index } }
            .toSet()
    }

    /** Encode only palette and samples, at the dimensions and in the format of the original raster. */
    fun encode(image: ImageRecord, pixels: IntArray): String {
        require(pixels.size == image.width * image.height)
        val samples = when (image.format) {
            IMAGE_INDEXED8 -> IndexedImage.quantizeWithClear(pixels)
            IMAGE_RGB565, IMAGE_RGB565_ALPHA -> {
                val alpha = image.format == IMAGE_RGB565_ALPHA
                val input = if (alpha) pixels else IntArray(pixels.size) { index ->
                    val pixel = pixels[index]
                    val opacity = pixel ushr 24
                    val red = ((pixel ushr 16 and 255) * opacity + 127) / 255
                    val green = ((pixel ushr 8 and 255) * opacity + 127) / 255
                    val blue = ((pixel and 255) * opacity + 127) / 255
                    0xFF000000.toInt() or (red shl 16) or (green shl 8) or blue
                }
                PictureWidget.imageRecord(image.width, image.height, input, forceAlpha = alpha)
                    .copyOfRange(IMAGE_HEADER_SIZE, IMAGE_HEADER_SIZE + image.pixelDataSize)
            }
            else -> throw Fit3FormatException("This sprite's pixel format is unsupported.")
        }
        return ClockDigits.encodeCoverage(samples)
    }

    fun overlay(entry: ContainerEntry, frames: Map<Int, String>): ContainerEntry {
        if (frames.isEmpty()) return entry
        val images = FaceRecordParser.scanImages(entry)
        val data = entry.data.copyOf()
        frames.forEach { (index, encoded) ->
            val image = images.getOrNull(index) ?: throw Fit3FormatException("A saved sprite frame is missing.")
            val samples = try {
                ClockDigits.coverage(encoded, image.pixelDataSize)
            } catch (failure: Fit3FormatException) {
                throw Fit3FormatException("A saved sprite frame does not match its image record.", failure)
            }
            samples.copyInto(data, image.pixelOffset)
        }
        return entry.copy(data = data)
    }
}
