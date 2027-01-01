package dev.fitface.studio.core.data

import dev.fitface.studio.core.model.PreviewFrame
import dev.fitface.studio.core.model.RotationBounds
import dev.fitface.studio.core.model.WidgetAnimation
import dev.fitface.studio.core.model.WidgetCategory
import dev.fitface.studio.core.model.WidgetGuide
import dev.fitface.studio.core.model.WidgetImageLayer
import dev.fitface.studio.core.model.WidgetPlacement

/** A current-record scene, shared by numbered styles and the always-on display. */
internal data class WidgetPreview(
    val composed: PreviewFrame,
    val widgetOverlay: PreviewFrame,
    val widgetImageLayers: List<WidgetImageLayer>,
    /** Substitute ROM glyphs, missing resources or unavailable source readings. */
    val isApproximate: Boolean,
    /** Every Animation with more than one frame, decoded for the canvas to play; its layer is frame 0. */
    val animations: List<WidgetAnimation> = emptyList(),
)

internal fun List<WidgetGuide>.withHandBounds(layers: List<WidgetImageLayer>): List<WidgetGuide> {
    val hands = filter { it.category == WidgetCategory.HAND }.map { it.globalIndex }.toSet()
    if (hands.isEmpty()) return this
    val bounds = layers.filter { it.globalIndex in hands }.mapNotNull { layer ->
        val frame = layer.frame
        var left = frame.width
        var right = -1
        var top = frame.height
        var bottom = -1
        frame.argb.forEachIndexed { index, argb ->
            if (argb ushr 24 != 0) {
                val x = index % frame.width
                val y = index / frame.width
                left = minOf(left, x)
                right = maxOf(right, x)
                top = minOf(top, y)
                bottom = maxOf(bottom, y)
            }
        }
        if (right < left) null else layer.globalIndex to RotationBounds(
            layer.offsetX + left, layer.offsetY + top, right - left + 1, bottom - top + 1,
        )
    }.toMap()
    return map { widget ->
        if (widget.category != WidgetCategory.HAND) widget else {
            val hand = bounds[widget.globalIndex]
            widget.copy(placement = if (hand != null) WidgetPlacement.CANVAS else WidgetPlacement.HIDDEN, sampledBounds = hand)
        }
    }
}
