package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.AOD_ENTRY_NAME
import dev.fitface.studio.core.model.WidgetFont
import dev.fitface.studio.core.model.FirmwareFont

/** Points text records at a firmware font while protecting other users of their old bindings. */
object WidgetFontEditor {
    fun setFont(
        source: Fit3Container,
        targetIndices: Map<String, Int>,
        widgetType: Int,
        sequenceId: Int,
        x: Int,
        y: Int,
        font: WidgetFont,
        slots: FontSlots,
    ): StructuralEdit? {
        if (FirmwareFont.entries.none { it.selector == font.selector && font.pixelSize in it.sizes }) {
            throw Fit3FormatException("Choose a documented firmware font and size.")
        }
        StructuralEditor.requireValidAndTight(source)
        val variants = targetIndices.keys.toList()
        val selected = variants.firstOrNull()
        val names = variants.filter { (it == AOD_ENTRY_NAME) == (selected == AOD_ENTRY_NAME) }
        val targets = StyleWidgetMatch.resolve(source, names, targetIndices) { entry, records ->
            records.singleOrNull {
                it.globalIndex == targetIndices[entry.basename] && it.widgetType == widgetType && it.usesNumberedFont &&
                    it.sequenceId == sequenceId && it.x == x && it.y == y
            }
        }
        val bindings = FaceResources.fontBindings(source)
        if (bindings.size > StyleHeader.MAX_FONT_BINDINGS ||
            bindings.map { FaceResources.bindingNumber(it.basename) } != bindings.indices.toList()
        ) {
            throw Fit3FormatException("This face's numbered font table is unsupported.")
        }
        val parsed = bindings.map(FontBinding::parse)
        fun matches(binding: FontBinding): Boolean =
            binding.pixelSize == font.pixelSize && binding.family == font.selector &&
                (font.selector != 0 || binding.familyByLanguage.take(69).all { it == 0.toByte() })

        fun bindingOf(record: WidgetRecord): FontBinding? =
            record.fontBindingIndex?.let(parsed::getOrNull)

        val selectedBinding = targets.first().second.fontBindingIndex?.let(bindings::getOrNull)
            ?: throw Fit3FormatException("The selected widget's font binding is missing.")
        val changes = targets.filter { (_, record) ->
            record.usesNumberedFont && bindingOf(record)?.let { !matches(it) } == true
        }
        if (changes.isEmpty()) return null
        val existing = parsed.indexOfFirst(::matches)
        val replacements = linkedMapOf<Int, ByteArray>()
        val additions = linkedMapOf<String, ByteArray>()
        val index = if (existing >= 0) existing else {
            val beingChanged = changes.associate { (entry, record) -> entry.index to record.globalIndex }
            val slot = slots.orphanedSlot(source, bindings.size, beingChanged)
                ?: bindings.size.takeIf { it < StyleHeader.MAX_FONT_BINDINGS }
                ?: throw Fit3FormatException("All 10 font slots are in use. Choose a font and size already used by this face.")
            // Keep the descriptive role from the selected record's binding. Only byte 1
            // selects the family. Clearing the table also makes MiSans apply in every locale.
            val binding = selectedBinding.data.copyOf()
            binding.fill(0, 0, FontBinding.LANGUAGE_SLOTS)
            binding[1] = font.selector.toByte()
            binding.putU32(0x58, font.pixelSize)
            if (slot == bindings.size) additions["font_$slot.bin"] = binding
            else replacements[bindings[slot].index] = binding
            slot
        }
        changes.forEach { (entry, record) ->
            val field = record.fieldOffset(requireNotNull(record.fontBindingField))
            if (entry.data[field] != index.toByte()) {
                replacements[entry.index] = entry.data.copyOf().also { it[field] = index.toByte() }
            }
        }
        if (additions.isNotEmpty()) {
            FaceResources.variantEntries(source).forEach { entry ->
                val payload = replacements.getOrPut(entry.index, entry.data::copyOf)
                payload[0x11] = (bindings.size + 1).toByte()
            }
        }
        return StructuralEditor.rebuild(source, replacements, additions)
            .copy(changedStyles = changes.map { (entry, _) -> entry.basename })
    }
}
