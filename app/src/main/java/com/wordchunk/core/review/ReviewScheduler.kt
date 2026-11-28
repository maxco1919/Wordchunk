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

    fun apply(state: WordStateEntity, correct: Boolean, now: Long): WordStateEntity =
        if (correct) onCorrect(state, now) else onWrong(state, now)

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
