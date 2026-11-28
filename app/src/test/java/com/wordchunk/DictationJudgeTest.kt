package com.wordchunk

import com.wordchunk.core.review.DictationJudge
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DictationJudgeTest {

    @Test
    fun `完全一致判对`() {
        assertTrue(DictationJudge.isCorrect("apple", "apple"))
    }

    @Test
    fun `忽略大小写与首尾空格`() {
        assertTrue(DictationJudge.isCorrect("  Apple  ", "apple"))
    }

    @Test
    fun `空输入不判对`() {
        assertFalse(DictationJudge.isCorrect("", "apple"))
        assertFalse(DictationJudge.isCorrect("   ", "apple"))
        assertTrue(DictationJudge.isBlank("   "))
    }

    @Test
    fun `拼错判错`() {
        assertFalse(DictationJudge.isCorrect("aple", "apple"))
    }

    @Test
    fun `少打字母时后续位置全部标红`() {
        val flags = DictationJudge.charFlags("aple", "apple")
        assertEquals(5, flags.size)
        assertEquals(true, flags[0])
        assertEquals(true, flags[1])
        assertEquals(false, flags[2])
    }

    @Test
    fun `全对时每一位都为真`() {
        val flags = DictationJudge.charFlags("apple", "apple")
        assertTrue(flags.all { it })
    }

    @Test
    fun `弯引号归一化`() {
        assertTrue(DictationJudge.isCorrect("don\u2019t", "don't"))
    }

    @Test
    fun `填空输入不超过占位格数`() {
        assertEquals("appl", DictationJudge.slotInput("apple!", "apple".dropLast(1)))
        assertEquals("apple", DictationJudge.slotInput("apples", "apple"))
    }

    @Test
    fun `填空输入过滤标点与换行`() {
        assertEquals("don't", DictationJudge.slotInput("don't\n。", "don't"))
        assertEquals("sb\u2019s", DictationJudge.slotInput("sb\u2019s", "sb's"))
    }
}
