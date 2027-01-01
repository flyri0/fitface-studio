package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.tintedColor
import kotlinx.serialization.Serializable

@Serializable
data class ArtworkTint(val colour: Int, val frames: Set<Int>) {
    companion object {
        /** Apply to original samples so retinting always starts with the same brightness and alpha. */
        fun overlay(entry: ContainerEntry, tints: Collection<ArtworkTint>): ContainerEntry {
            if (tints.isEmpty()) return entry
            val images = FaceRecordParser.scanImages(entry)
            val data = entry.data.copyOf()
            tints.forEach { tint ->
                tint.frames.forEach { index ->
                    val image = images[index]
                    if (image.isIndexed) {
                        repeat(INDEXED_PALETTE_ENTRIES) { i ->
                            val address = image.pixelOffset + i * 4
                            val color = tintedColor(data.u32(address).toInt(), tint.colour)
                            data.putU32(address, color.toLong() and 0xFFFF_FFFFL)
                        }
                    } else {
                        val pixels = FaceRecordParser.decodeImage(entry, image)
                        pixels.argb.forEachIndexed { i, pixel ->
                            val color = tintedColor(pixel, tint.colour)
                            val red = ((color ushr 16 and 255) * 31 + 127) / 255
                            val green = ((color ushr 8 and 255) * 63 + 127) / 255
                            val blue = ((color and 255) * 31 + 127) / 255
                            data.putU16(image.samplesOffset + i * image.bytesPerPixel, (red shl 11) or (green shl 5) or blue)
                        }
                    }
                }
            }
            return entry.copy(data = data)
        }
    }
}
