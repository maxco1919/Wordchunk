package com.wordchunk.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 每日学习汇总，供首页「今日任务」、连续打卡与学习统计使用。
 *
 * 一天一行，以本机日期 "yyyy-MM-dd" 为主键；每次评分/听写提交时累加。
 */
@Entity(tableName = "daily_stats")
data class DailyStatEntity(
    @PrimaryKey val dayKey: String,
    val reviewedCount: Int = 0,
    val newCount: Int = 0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val fuzzyCount: Int = 0
)
