package com.wordchunk.core.review

/**
 * 三档回忆反馈，参考主流背单词软件的「认识 / 模糊 / 不认识」。
 *
 * - [KNOWN]：能迅速回忆出发音、拼写与释义，按阶梯拉长间隔。
 * - [FUZZY]：有印象但不牢，连续次数保持不变，用较短间隔尽快回访。
 * - [FORGOT]：完全没印象，连续次数清零并立即回到待复习。
 */
enum class StudyGrade(val label: String) {
    FORGOT("不认识"),
    FUZZY("模糊"),
    KNOWN("认识")
}
