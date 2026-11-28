package com.wordchunk

import com.wordchunk.core.importer.ExampleCodec
import com.wordchunk.core.importer.ExampleSentence
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExampleCodecTest {

    @Test
    fun `编码解码往返保留中英两句`() {
        val raw = ExampleCodec.encode(
            listOf(
                "I remember my first day at school." to "我记得我上学的第一天。",
                "Do you remember me?" to "你还记得我吗？"
            )
        )!!
        val items = ExampleCodec.decode(raw)
        assertEquals(2, items.size)
        assertEquals("I remember my first day at school.", items[0].en)
        assertEquals("我记得我上学的第一天。", items[0].zh)
        assertEquals(ExampleSentence.Source.TB, items[0].source)
        assertEquals(ExampleSentence.Source.ZK, items[1].source)
    }

    @Test
    fun `例句中的逗号不干扰编码`() {
        val raw = ExampleCodec.encode(listOf("Yes, please." to "好的，谢谢。"))!!
        val item = ExampleCodec.decode(raw).single()
        assertEquals("Yes, please.", item.en)
        assertEquals("好的，谢谢。", item.zh)
    }

    @Test
    fun `用户自建词库的普通例句按英文单句处理`() {
        val item = ExampleCodec.decode("I like apples.").single()
        assertEquals("I like apples.", item.en)
        assertEquals("", item.zh)
        assertEquals(ExampleSentence.Source.CUSTOM, item.source)
    }

    @Test
    fun `空例句返回空列表`() {
        assertTrue(ExampleCodec.decode(null).isEmpty())
        assertTrue(ExampleCodec.decode("   ").isEmpty())
        assertTrue(ExampleCodec.encode(listOf("" to "空")).isNullOrEmpty())
    }
}
