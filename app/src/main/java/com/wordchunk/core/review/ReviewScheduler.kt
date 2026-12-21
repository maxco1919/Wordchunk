package com.wordchunk.core.review

import com.wordchunk.data.db.entity.StudyResult
import com.wordchunk.data.db.entity.WordStateEntity

/**
 * 复习调度（简化版）。
 *
 * 刻意不做完整 SM-2/FSRS：基础版只需要"答对按阶梯延后、答错立刻重来"，
 * 让复习列表真的能收敛。要换算法时只替换本对象，DAO 与界面不动。
 */
object ReviewScheduler {

    const val DAY_MS: Long = 24L * 60L * 60L * 1000L

    /** 连续答对 1/2/3/4/5/6+ 次后分别间隔的天数。 */
    val INTERVALS_DAYS: IntArray = intArrayOf(1, 2, 4, 7, 15, 30)

    /** 「模糊」的最短回访间隔：6 小时。 */
    const val FUZZY_MIN_INTERVAL_MS: Long = 6L * 60L * 60L * 1000L

    /** 「模糊」的最长回访间隔：1 天，保证第二天一定能再见到。 */
    const val FUZZY_MAX_INTERVAL_MS: Long = DAY_MS

    fun intervalDaysFor(streak: Int): Int {
        if (streak <= 0) return 0
        val index = (streak - 1).coerceAtMost(INTERVALS_DAYS.lastIndex)
        return INTERVALS_DAYS[index]
    }

    fun onCorrect(state: WordStateEntity, now: Long): WordStateEntity {
        val streak = state.streak + 1
        val interval = intervalDaysFor(streak).toLong() * DAY_MS
        return state.copy(
            streak = streak,
            correctCount = state.correctCount + 1,
            lastResult = StudyResult.CORRECT,
            lastReviewedAt = now,
            dueAt = now + interval
        )
    }

    fun onWrong(state: WordStateEntity, now: Long): WordStateEntity = state.copy(
        streak = 0,
        wrongCount = state.wrongCount + 1,
        lastResult = StudyResult.WRONG,
        lastReviewedAt = now,
        dueAt = now
    )

    /**
     * 模糊：连续次数保持不变（不奖励也不清零），间隔取当前阶梯的一半，
     * 并限制在 6 小时到 1 天之间，让不牢的词尽快回访。
     */
    fun onFuzzy(state: WordStateEntity, now: Long): WordStateEntity {
        val keep = state.streak.coerceAtLeast(0)
        val half = intervalDaysFor(keep) * DAY_MS / 2
        val delay = half.coerceIn(FUZZY_MIN_INTERVAL_MS, FUZZY_MAX_INTERVAL_MS)
        return state.copy(
            streak = keep,
            lastResult = StudyResult.FUZZY,
            lastReviewedAt = now,
            dueAt = now + delay
        )
    }

    fun apply(state: WordStateEntity, correct: Boolean, now: Long): WordStateEntity =
        if (correct) onCorrect(state, now) else onWrong(state, now)

    /** 三档反馈的统一入口。 */
    fun apply(state: WordStateEntity, grade: StudyGrade, now: Long): WordStateEntity =
        when (grade) {
            StudyGrade.KNOWN -> onCorrect(state, now)
            StudyGrade.FUZZY -> onFuzzy(state, now)
            StudyGrade.FORGOT -> onWrong(state, now)
        }

    /** 听写结果只累加听写计数，复习间隔仍按"答对/答错"统一推进。 */
    fun applyDictation(state: WordStateEntity, correct: Boolean, now: Long): WordStateEntity {
        val base = apply(state, correct, now)
        return if (correct) {
            base.copy(dictationPass = base.dictationPass + 1)
        } else {
            base.copy(dictationFail = base.dictationFail + 1)
        }
    }

    fun defaultState(wordId: Long): WordStateEntity = WordStateEntity(wordId = wordId)
}
