package com.wordchunk

import com.wordchunk.core.review.MasteryLevel
import com.wordchunk.core.review.StatsCalculator
import java.time.LocalDate
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatsCalculatorTest {

    private val today = LocalDate.of(2026, 12, 21)

    @Test
    fun `今天已学从今天往前连续计数`() {
        val active = setOf(
            today,
            today.minusDays(1),
            today.minusDays(2),
            today.minusDays(4)
        )
        assertEquals(3, StatsCalculator.currentStreak(today, active))
    }

    @Test
    fun `今天未学但昨天学过不算断签`() {
        val active = setOf(today.minusDays(1), today.minusDays(2))
        assertEquals(2, StatsCalculator.currentStreak(today, active))
    }

    @Test
    fun `昨天和今天都没学则连续打卡为零`() {
        assertTrue(StatsCalculator.currentStreak(today, emptySet()) == 0)
        assertEquals(0, StatsCalculator.currentStreak(today, setOf(today.minusDays(2))))
    }

    @Test
    fun `近七天柱状数据补零并按日期升序`() {
        val counts = mapOf(
            today to 12,
            today.minusDays(2) to 5
        )
        val bars = StatsCalculator.dayBars(today, counts)
        assertEquals(7, bars.size)
        assertEquals(today.minusDays(6), bars.first().date)
        assertEquals(today, bars.last().date)
        assertTrue(bars.last().isToday)
        assertEquals("今天", bars.last().label)
        assertEquals(12, bars.last().count)
        assertEquals(5, bars[4].count)
        assertEquals(0, bars[5].count)
    }

    @Test
    fun `正确率忽略模糊且无数据返回空`() {
        assertEquals(0.75f, StatsCalculator.accuracy(3, 1))
        assertNull(StatsCalculator.accuracy(0, 0))
    }

    @Test
    fun `掌握度按是否学过与连续次数分档`() {
        assertEquals(MasteryLevel.NEW, StatsCalculator.masteryOf(studied = false, streak = 5))
        assertEquals(MasteryLevel.LEARNING, StatsCalculator.masteryOf(studied = true, streak = 2))
        assertEquals(MasteryLevel.MASTERED, StatsCalculator.masteryOf(studied = true, streak = 3))
    }

    @Test
    fun `日期键按本机时区换算且可解析`() {
        val key = StatsCalculator.dayKey(1_700_000_000_000L, java.time.ZoneId.of("UTC"))
        assertEquals("2023-11-14", key)
        assertEquals(LocalDate.of(2023, 11, 14), StatsCalculator.parseDayKey(key))
        assertNull(StatsCalculator.parseDayKey("not-a-date"))
    }
}
