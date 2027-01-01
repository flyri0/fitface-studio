package dev.fitface.studio.core.model

/** The explicit size branches documented in docs/bin-format.md#font-bindings--92-bytes. */
enum class FirmwareFont(val selector: Int, val sizes: List<Int>) {
    MI_SANS(0, listOf(10, 12, 16, 18, 20, 22, 24, 26, 28, 32, 34, 36, 40, 44, 48)),
    ROBOTO_REGULAR(1, listOf(12, 14, 16, 20, 22, 24, 26, 28, 30, 32, 34, 36, 40, 48, 50, 86)),
    ROBOTO_BOLD(2, listOf(20, 22, 24, 26, 28, 30, 32, 34, 36, 40, 42, 44, 48, 60)),
    ROBOTO_MEDIUM(3, listOf(16, 20, 23, 24, 28, 30, 32, 36, 40, 44, 48, 86)),
    LED_DIGITAL(15, listOf(32)),
    FAMILY_4(4, listOf(40)),
    FAMILY_5(5, listOf(24, 38)),
    FAMILY_7(7, listOf(40)),
    FAMILY_8(8, listOf(44)),
    FAMILY_9(9, listOf(20, 24)),
    FAMILY_10(10, listOf(24)),
    FAMILY_11(11, listOf(30)),
    FAMILY_12(12, listOf(34)),
}

/** A numbered binding can also contain a stock selector or size outside the picker. */
data class CompositeFont(val selector: Int, val pixelSize: Int)
