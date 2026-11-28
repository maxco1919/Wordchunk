package com.wordchunk

import com.wordchunk.core.phonics.SyllableSplitter
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 切分算法的行为锁定。
 *
 * 这些用例同时是 docs/phonics-rules.md 里那张表的来源：
 * 如果实现改了导致用例失败，先确认是规则该改，还是实现写错了，不要直接改期望值。
 */
class SyllableSplitterTest {

    private fun dashed(word: String): String =
        SyllableSplitter.split(word).chunks.joinToString("|") { it.text }

    @Test
    fun `四音节 helicopter`() = assertEquals("he|li|cop|ter", dashed("helicopter"))

    @Test
    fun `三音节 cucumber`() = assertEquals("cu|cum|ber", dashed("cucumber"))

    @Test
    fun `三音节 badminton`() = assertEquals("bad|min|ton", dashed("badminton"))

    @Test
    fun `四音节 significant`() = assertEquals("sig|ni|fi|cant", dashed("significant"))

    @Test
    fun `三音节 banana`() = assertEquals("ba|na|na", dashed("banana"))

    @Test
    fun `三音节 computer`() = assertEquals("com|pu|ter", dashed("computer"))

    @Test
    fun `-le 结尾 apple`() = assertEquals("ap|ple", dashed("apple"))

    @Test
    fun `-le 结尾 table`() = assertEquals("ta|ble", dashed("table"))

    @Test
    fun `-le 结尾 little`() = assertEquals("lit|tle", dashed("little"))

    @Test
    fun `双辅音之间切 sister`() = assertEquals("sis|ter", dashed("sister"))

    @Test
    fun `双辅音之间切 happy`() = assertEquals("hap|py", dashed("happy"))

    @Test
    fun `三字母连缀不拆 construction`() =
        assertEquals("con|struc|tion", dashed("construction"))

    @Test
    fun `ch 连缀不拆 teacher`() = assertEquals("tea|cher", dashed("teacher"))

    @Test
    fun `ck 收束前一音节 chicken`() = assertEquals("chick|en", dashed("chicken"))

    @Test
    fun `静音 e 不构成音节 cake`() = assertEquals("cake", dashed("cake"))

    @Test
    fun `单音节词不切 cat`() = assertEquals("cat", dashed("cat"))

    @Test
    fun `含连字符的词回退为整块`() {
        val result = SyllableSplitter.split("well-known")
        assertTrue(result.fallback)
        assertEquals(1, result.syllableCount)
    }

    @Test
    fun `切分结果必须能拼回原词`() {
        val samples = listOf(
            "helicopter", "cucumber", "badminton", "significant", "construction",
            "umbrella", "hospital", "restaurant", "comfortable", "dangerous",
            "interesting", "expensive", "celebrate", "imagine", "protection"
        )
        samples.forEach { word ->
            val result = SyllableSplitter.split(word)
            assertEquals(word, result.joined(), "拼接校验失败：$word")
            assertTrue(result.chunks.none { it.text.isEmpty() }, "出现空块：$word")
        }
    }

    @Test
    fun `元音相邻时切点落在后一个元音`() {
        val result = SyllableSplitter.split("area")
        assertEquals("area", result.joined())
        assertTrue(result.cutPositions.contains(2))
    }
}
