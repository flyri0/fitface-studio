package dev.fitface.studio.core.format

/** Converts in-place font replacements in pre-lineage projects into numbered binding references. */
object LegacyFontBindings {
    fun preserveOriginals(original: Fit3Container, edited: Fit3Container): Fit3Container {
        val stock = FaceResources.fontBindings(original)
        val live = FaceResources.fontBindings(edited)
        val changed = stock.indices.filter { index ->
            live.getOrNull(index)?.let { !it.data.contentEquals(stock[index].data) } == true
        }
        if (changed.isEmpty()) return edited
        if (live.map { FaceResources.bindingNumber(it.basename) } != live.indices.toList() ||
            stock.map { FaceResources.bindingNumber(it.basename) } != stock.indices.toList() || live.size < stock.size
        ) throw Fit3FormatException("This older project's numbered font table is invalid.")
        StructuralEditor.requireValidAndTight(edited)
        val variants = FaceResources.variantEntries(edited).associateWith(FaceRecordParser::scanWidgets)
        val named = variants.values.flatten().mapNotNull { it.fontBindingIndex }.toSet()
        val bindings = live.mapIndexed { i, entry -> stock.getOrNull(i)?.data ?: entry.data }.toMutableList()
        val redirects = mutableMapOf<Int, Int>()
        changed.filter { it in named }.forEach { index ->
            FontBinding.parse(live[index])
            val data = live[index].data
            val match = bindings.indexOfFirst { WidgetImporter.rendersAlike(it, data) }
            redirects[index] = if (match >= 0) match else {
                if (bindings.size >= StyleHeader.MAX_FONT_BINDINGS) {
                    throw Fit3FormatException("This older project has no free font slot for its modified bindings.")
                }
                bindings.add(data)
                bindings.lastIndex
            }
        }
        val replacements = changed.associate { live[it].index to bindings[it] }.toMutableMap()
        variants.forEach { (entry, records) ->
            val bytes = entry.data.copyOf()
            bytes[0x11] = bindings.size.toByte()
            records.forEach { record ->
                redirects[record.fontBindingIndex]?.let { index ->
                    bytes[record.fieldOffset(requireNotNull(record.fontBindingField))] = index.toByte()
                }
            }
            if (!bytes.contentEquals(entry.data)) replacements[entry.index] = bytes
        }
        val additions = (live.size until bindings.size).associate { "font_$it.bin" to bindings[it] }
        return StructuralEditor.rebuild(edited, replacements, additions).container
    }
}
