package dev.fitface.studio.core.model

data class SpriteFrameTarget(
    val projectId: Long,
    val variant: String,
    val index: Int,
    val sequenceId: Int,
    val x: Int,
    val y: Int,
    val isHand: Boolean = false,
)

data class SpriteFrame(
    val index: Int,
    val preview: PreviewFrame,
    val originalWidth: Int,
    val originalHeight: Int,
    val linkedIndices: List<Int>,
    val sharedWithWidgets: Boolean,
    val edited: Boolean,
    val opaque: Boolean,
)
