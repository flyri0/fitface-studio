package dev.fitface.studio.core.model

/** The frame tables offered by the type-3 Sprite constructor on SM-R390 AZA3. */
enum class SpriteSource(
    val id: Int,
    val frameCount: Int,
    val group: Group,
    val usesProgress: Boolean = false,
) {
    WEEKDAY(17, 7, Group.DATE),
    DAY_TENS(19, 4, Group.DATE),
    DAY_UNITS(20, 10, Group.DATE),
    MONTH(21, 12, Group.DATE),
    MONTH_TENS(22, 2, Group.DATE),
    MONTH_UNITS(23, 10, Group.DATE),
    YEAR_THOUSANDS(25, 10, Group.DATE),
    YEAR_HUNDREDS(26, 10, Group.DATE),
    YEAR_TENS(27, 10, Group.DATE),
    YEAR_UNITS(28, 10, Group.DATE),
    HOUR(1, 24, Group.TIME),
    HOUR_TENS(2, 3, Group.TIME),
    HOUR_UNITS(3, 10, Group.TIME),
    AM_PM(5, 2, Group.TIME),
    MINUTE_TENS(10, 6, Group.TIME),
    MINUTE_UNITS(11, 10, Group.TIME),
    SECOND_TENS(14, 6, Group.TIME),
    SECOND_UNITS(15, 10, Group.TIME),
    SECOND_CLOCK_HOUR_TENS(106, 3, Group.TIME),
    SECOND_CLOCK_HOUR_UNITS(107, 10, Group.TIME),
    SECOND_CLOCK_MINUTE_TENS(109, 6, Group.TIME),
    SECOND_CLOCK_MINUTE_UNITS(110, 10, Group.TIME),
    HOUR_PLUS_TWO(117, 12, Group.TIME),
    HOUR_PLUS_FOUR(118, 12, Group.TIME),
    HOUR_PLUS_SIX(119, 12, Group.TIME),
    SECOND_CLOCK_AM_PM(125, 2, Group.TIME),
    BATTERY(37, 11, Group.READING, usesProgress = true),
    WEATHER(69, 24, Group.READING),
    STEPS(29, 11, Group.READING, usesProgress = true),
    HEART_RATE(41, 11, Group.READING, usesProgress = true),
    CALORIES(48, 11, Group.READING, usesProgress = true),
    ACTIVITY_SOURCE_70(70, 11, Group.READING, usesProgress = true),
    ACTIVE_MINUTES(71, 11, Group.READING, usesProgress = true),
    WATER(115, 11, Group.READING, usesProgress = true);

    enum class Group { DATE, TIME, READING }

    companion object {
        private val byId = entries.associateBy { it.id }
        fun forId(id: Int): SpriteSource? = byId[id]
    }
}
