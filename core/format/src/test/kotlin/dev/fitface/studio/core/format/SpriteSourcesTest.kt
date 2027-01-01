package dev.fitface.studio.core.format

import dev.fitface.studio.core.model.PreviewSamples
import dev.fitface.studio.core.model.SpriteSource
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SpriteSourcesTest {
    @Test fun creationOffersTheSelectorsThatCanChooseAnImage() {
        val spriteSelectors = requireNotNull(WidgetSchema.spec(WIDGET_SPRITE).sources)
        assertEquals(spriteSelectors - setOf(9, 13), SpriteSource.entries.map { it.id }.toSet())
    }

    @Test fun numericCalendarSpritesFollowEachDigitAcrossMonthAndYearBoundaries() {
        val before = PreviewSamples(clock = LocalDateTime.of(2029, 12, 31, 23, 59))
        val after = before.copy(clock = before.clock.plusMinutes(1))
        val digits = listOf(
            SpriteSource.DAY_TENS, SpriteSource.DAY_UNITS, SpriteSource.MONTH_TENS, SpriteSource.MONTH_UNITS,
            SpriteSource.YEAR_THOUSANDS, SpriteSource.YEAR_HUNDREDS, SpriteSource.YEAR_TENS, SpriteSource.YEAR_UNITS,
        )
        fun frames(samples: PreviewSamples) = digits.map { WidgetPreviewSample.spriteFrame(it.id, it.frameCount, samples) }
        assertEquals(listOf(3, 1, 1, 2, 2, 0, 2, 9), frames(before))
        assertEquals(listOf(0, 1, 0, 1, 2, 0, 3, 0), frames(after))
        assertEquals(11, WidgetPreviewSample.spriteFrame(SpriteSource.MONTH.id, 12, before))
        assertEquals(0, WidgetPreviewSample.spriteFrame(SpriteSource.MONTH.id, 12, after))
    }
}
