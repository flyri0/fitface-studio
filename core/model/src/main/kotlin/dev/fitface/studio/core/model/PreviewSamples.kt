package dev.fitface.studio.core.model

import java.time.LocalDateTime

/** Simulated watch readings for one open editor session. */
data class PreviewSamples(
    val clock: LocalDateTime = LocalDateTime.of(2024, 12, 28, 10, 8),
    val secondClock: LocalDateTime = LocalDateTime.of(2024, 12, 28, 13, 8),
    val readings: Map<PreviewMetric, Int> = emptyMap(),
) {
    operator fun get(metric: PreviewMetric): Int = readings[metric] ?: metric.defaultValue

    companion object {
        val DEFAULT = PreviewSamples()
        val clockSources = setOf(1, 2, 3, 5, 9, 10, 11, 13, 14, 15, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 117, 118, 119)
        val secondClockSources = setOf(106, 107, 109, 110, 122, 123, 124, 125)

        fun isClockSource(source: Int) = source in clockSources || source in secondClockSources
    }
}

/** The ranges are for testing. A dial goal keeps the scale used by the default preview. */
enum class PreviewMetric(
    val source: Int,
    val defaultValue: Int,
    val range: IntRange,
    val dialGoal: Int? = null,
) {
    STEPS(29, 7500, 0..99999, 10000),
    BATTERY(37, 75, 0..100, 100),
    HEART_RATE(41, 72, 0..250, 200),
    CALORIES(48, 350, 0..9999, 500),
    DISTANCE(55, 5, 0..999),
    TEMPERATURE(62, 25, -99..99),
    WEATHER_ICON(69, 0, 0..23),
    SOURCE_70(70, 50, 0..100, 100),
    ACTIVE_MINUTES(71, 30, 0..1440, 60),
    FLOORS(72, 6, 0..999),
    BLOOD_OXYGEN(102, 98, 0..100),
    SLEEP(104, 8, 0..24, 10),
    WATER(115, 4, 0..99, 8);

    companion object {
        private val bySource = entries.associateBy { it.source }
        fun forSource(source: Int): PreviewMetric? = bySource[source]
    }
}
