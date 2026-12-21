package com.wordchunk

import com.wordchunk.core.review.ReviewScheduler
import com.wordchunk.core.review.StudyGrade
import com.wordchunk.data.db.entity.StudyResult
import com.wordchunk.data.db.entity.WordStateEntity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReviewSchedulerTest {

    private val now = 1_700_000_000_000L
    private val day = ReviewScheduler.DAY_MS

    @Test
    fun `首次答对排到一天后`() {
        val next = ReviewScheduler.onCorrect(WordStateEntity(wordId = 1L), now)
        assertEquals(1, next.streak)
        assertEquals(StudyResult.CORRECT, next.lastResult)
        assertEquals(now + day, next.dueAt)
        assertEquals(1, next.correctCount)
    }

    @Test
    fun `连续答对按阶梯延长`() {
        var state = WordStateEntity(wordId = 1L)
        val expected = listOf(1, 2, 4, 7, 15)
        expected.forEachIndexed { index, days ->
            state = ReviewScheduler.onCorrect(state, now)
            assertEquals(now + days * day, state.dueAt, "第 ${index + 1} 次答对")
        }
    }

    @Test
    fun `间隔最长 30 天`() {
        var state = WordStateEntity(wordId = 1L, streak = 20)
        state = ReviewScheduler.onCorrect(state, now)
        assertEquals(now + 30 * day, state.dueAt)
    }

    @Test
    fun `答错立即回到待复习并累计错次`() {
        val state = WordStateEntity(wordId = 1L, streak = 4, correctCount = 9)
        val next = ReviewScheduler.onWrong(state, now)
        assertEquals(0, next.streak)
        assertEquals(1, next.wrongCount)
        assertEquals(now, next.dueAt)
        assertEquals(StudyResult.WRONG, next.lastResult)
        assertEquals(9, next.correctCount)
    }

    @Test
    fun `听写结果只在对应计数上加一`() {
        val pass = ReviewScheduler.applyDictation(WordStateEntity(wordId = 2L), correct = true, now = now)
        assertEquals(1, pass.dictationPass)
        assertEquals(0, pass.dictationFail)

        val fail = ReviewScheduler.applyDictation(WordStateEntity(wordId = 2L), correct = false, now = now)
        assertEquals(1, fail.dictationFail)
        assertEquals(0, fail.dictationPass)
    }

    @Test
    fun `模糊不清零连续次数并短间隔复习`() {
        val state = WordStateEntity(wordId = 1L, streak = 2, correctCount = 5)
        val next = ReviewScheduler.onFuzzy(state, now)
        assertEquals(2, next.streak)
        assertEquals(StudyResult.FUZZY, next.lastResult)
        assertEquals(now + day, next.dueAt)
        assertEquals(5, next.correctCount)
    }

    @Test
    fun `模糊首次出现六小时后回访`() {
        val next = ReviewScheduler.onFuzzy(WordStateEntity(wordId = 1L), now)
        assertEquals(0, next.streak)
        assertEquals(now + ReviewScheduler.FUZZY_MIN_INTERVAL_MS, next.dueAt)
    }

    @Test
    fun `模糊连续一次后十二小时回访`() {
        val next = ReviewScheduler.onFuzzy(WordStateEntity(wordId = 1L, streak = 1), now)
        assertEquals(1, next.streak)
        assertEquals(now + day / 2, next.dueAt)
    }

    @Test
    fun `三档反馈分别对应认识模糊与不认识`() {
        val base = WordStateEntity(wordId = 1L, streak = 1)
        assertEquals(
            ReviewScheduler.onCorrect(base, now),
            ReviewScheduler.apply(base, StudyGrade.KNOWN, now)
        )
        assertEquals(
            ReviewScheduler.onFuzzy(base, now),
            ReviewScheduler.apply(base, StudyGrade.FUZZY, now)
        )
        assertEquals(
            ReviewScheduler.onWrong(base, now),
            ReviewScheduler.apply(base, StudyGrade.FORGOT, now)
        )
    }

    @Test
    fun `默认状态是未学`() {
        val state = ReviewScheduler.defaultState(7L)
        assertEquals(7L, state.wordId)
        assertEquals(StudyResult.UNSEEN, state.lastResult)
        assertNull(state.dueAt)
        assertNull(state.lastReviewedAt)
    }
}
