package com.wordchunk

import com.wordchunk.core.text.TargetFinder
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TargetFinderTest {

    @Test
    fun `定位句中目标词`() {
        val sentence = "I remember my first day at school."
        val range = TargetFinder.findTargetRange(sentence, "remember")!!
        assertEquals("remember", sentence.substring(range))
    }

    @Test
    fun `忽略大小写并容忍词形变化`() {
        assertEquals("Remember", "Remember me".let { s ->
            val r = TargetFinder.findTargetRange(s, "remember")!!
            s.substring(r)
        })
        val plays = "He plays football every day."
        val range = TargetFinder.findTargetRange(plays, "play")!!
        assertEquals("plays", plays.substring(range))
    }

    @Test
    fun `短语按整段匹配`() {
        val sentence = "You're welcome to join us."
        val range = TargetFinder.findTargetRange(sentence, "You're welcome")!!
        assertEquals("You're welcome", sentence.substring(range))
    }

    @Test
    fun `找不到时返回空`() {
        assertNull(TargetFinder.findTargetRange("A cat sits here.", "remember"))
    }

    @Test
    fun `音节区间映射到例句`() {
        val sentence = "I remember my first day."
        val range = TargetFinder.mapChunkRange(sentence, "remember", 2, 5)!!
        assertEquals("mem", sentence.substring(range))
        assertNull(TargetFinder.mapChunkRange(sentence, "remember", 20, 24))
    }
}
