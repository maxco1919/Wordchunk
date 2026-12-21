package com.wordchunk.core.review

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 单词掌握度分档：未学 / 学习中 / 已掌握。 */
enum class MasteryLevel(val label: String) {
    NEW("未学"),
    LEARNING("学习中"),
    MASTERED("已掌握")
}

/** 近 N 天柱状图的一根柱子。 */
data class DayBar(
    val date: LocalDate,
    val label: String,
    val count: Int,
    val isToday: Boolean
)

/**
 * 学习统计的纯计算：连续打卡、近 7 天柱状数据、正确率与掌握度。
 *
 * 日期一律按本机时区换算成 "yyyy-MM-dd"，不依赖 Android，可直接在 JVM 上单测。
 */
object StatsCalculator {

    /** 连续点「认识」达到该次数即视为已掌握，与 StudyDao 的进度 SQL 保持一致。 */
    const val MASTERED_STREAK = 3

    private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    /** 毫秒时间戳 → 本机日期键。 */
    fun dayKey(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().toString()

    fun parseDayKey(key: String): LocalDate? = runCatching { LocalDate.parse(key) }.getOrNull()

    /**
     * 当前连续打卡天数。
     *
     * 今天已学：从今天往前数；今天还没学：从昨天往前数（当天未结束不算断签）；
     * 昨天也没学则为 0。
     */
    fun currentStreak(today: LocalDate, activeDays: Set<LocalDate>): Int {
        var cursor = if (today in activeDays) today else today.minusDays(1)
        if (cursor !in activeDays) return 0
        var count = 0
        while (cursor in activeDays) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    /** 生成截止今天的最近 [days] 天柱状数据，没有记录的天补 0。 */
    fun dayBars(
        today: LocalDate,
        counts: Map<LocalDate, Int>,
        days: Int = 7
    ): List<DayBar> {
        val span = days.coerceAtLeast(1)
        return (span - 1 downTo 0).map { back ->
            val date = today.minusDays(back.toLong())
            val isToday = date == today
            DayBar(
                date = date,
                label = if (isToday) "今天" else WEEKDAY_LABELS[date.dayOfWeek.value - 1],
                count = counts[date] ?: 0,
                isToday = isToday
            )
        }
    }

    /** 正确率只统计「认识」和「不认识」，「模糊」不算对也不算错；没有数据时返回 null。 */
    fun accuracy(correct: Int, wrong: Int): Float? {
        val total = correct + wrong
        if (total <= 0) return null
        return correct.toFloat() / total
    }

    fun masteryOf(studied: Boolean, streak: Int): MasteryLevel = when {
        !studied -> MasteryLevel.NEW
        streak >= MASTERED_STREAK -> MasteryLevel.MASTERED
        else -> MasteryLevel.LEARNING
    }
}
