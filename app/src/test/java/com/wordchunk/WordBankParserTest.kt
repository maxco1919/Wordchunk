package com.wordchunk

import com.wordchunk.core.importer.WordBankParser
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WordBankParserTest {

    private fun parse(text: String, name: String = "test.csv") =
        WordBankParser.parse(text.toByteArray(Charsets.UTF_8), name)

    @Test
    fun `带表头的 CSV 自动识别列`() {
        val outcome = parse("word,meaning\napple,苹果\nbook,书\n")
        assertTrue(outcome.headerDetected)
        assertEquals(2, outcome.validCount)
        assertEquals(0, outcome.mapping.term)
        assertEquals(1, outcome.mapping.meaning)
    }

    @Test
    fun `中文表头也能识别`() {
        val outcome = parse("单词,释义\napple,苹果\n")
        assertTrue(outcome.headerDetected)
        assertEquals(1, outcome.validCount)
    }

    @Test
    fun `无表头时默认第一列单词第二列释义`() {
        val outcome = parse("apple,苹果\nbook,书\n")
        assertTrue(!outcome.headerDetected)
        assertEquals(2, outcome.validCount)
        assertEquals("apple", outcome.rows.first().word?.term)
        assertEquals("苹果", outcome.rows.first().word?.meaning)
    }

    @Test
    fun `引号内的逗号不会被切开`() {
        val outcome = parse("word,meaning\napple,\"苹果, 苹果树\"\n")
        assertEquals(1, outcome.validCount)
        assertEquals("苹果, 苹果树", outcome.rows.first().word?.meaning)
    }

    @Test
    fun `制表符分隔的文本`() {
        val outcome = WordBankParser.parse(
            "abandon\t放弃\nabsorb\t吸收\n".toByteArray(Charsets.UTF_8),
            "test.txt"
        )
        assertEquals(2, outcome.validCount)
        assertEquals('\t', outcome.delimiter)
    }

    @Test
    fun `空格分隔的单行文本`() {
        val outcome = WordBankParser.parse(
            "abandon 放弃\n".toByteArray(Charsets.UTF_8),
            "test.txt"
        )
        assertEquals(1, outcome.validCount)
        assertEquals("abandon", outcome.rows.first().word?.term)
        assertEquals("放弃", outcome.rows.first().word?.meaning)
    }

    @Test
    fun `缺释义的行被跳过并给出原因`() {
        val outcome = parse("word,meaning\napple,苹果\nbook,\n")
        assertEquals(1, outcome.validCount)
        assertEquals(1, outcome.invalidCount)
        assertEquals("缺少释义", outcome.rows.last().skipReason)
    }

    @Test
    fun `含数字的所谓单词被跳过`() {
        val outcome = parse("word,meaning\nabc123,测试\napple,苹果\n")
        assertEquals(1, outcome.validCount)
        assertEquals("单词含非法字符", outcome.rows.first().skipReason)
    }

    @Test
    fun `BOM 不影响表头识别`() {
        val text = "\uFEFFword,meaning\napple,苹果\n"
        val outcome = WordBankParser.parse(text.toByteArray(Charsets.UTF_8), "bom.csv")
        assertTrue(outcome.headerDetected)
        assertEquals(1, outcome.validCount)
    }

    @Test
    fun `注释行与空行被忽略`() {
        val outcome = WordBankParser.parse(
            "# 这是我的词表\n\napple,苹果\n\nbook,书\n".toByteArray(Charsets.UTF_8),
            "note.txt"
        )
        assertEquals(2, outcome.validCount)
    }

    @Test
    fun `GBK 编码文件能正确解码`() {
        // "你好" 的 GBK 字节是 C4 E3 BA C3，其中 C4 E3 不是合法的 UTF-8 序列
        val text = "hello,你好\nworld,世界"
        val bytes = text.toByteArray(charset("GBK"))
        val outcome = WordBankParser.parse(bytes, "gbk.csv")
        assertEquals("GBK", outcome.charset)
        assertEquals(2, outcome.validCount)
        assertEquals("你好", outcome.rows.first().word?.meaning)
    }

    @Test
    fun `音标与例句列可以被识别`() {
        val outcome = parse("word,phonetic,meaning,example\napple,/ˈæpl/,苹果,I ate an apple.\n")
        assertNotNull(outcome.mapping.phonetic)
        assertNotNull(outcome.mapping.example)
        val word = outcome.rows.first().word
        assertNotNull(word)
        assertEquals("/ˈæpl/", word.phonetic)
        assertEquals("I ate an apple.", word.example)
    }

    @Test
    fun `结构化例句中的逗号不影响列切分`() {
        val example = "⟦Yes, please.⟧⟦好的，谢谢。⟧"
        val csv = "unit,word,phonetic,meaning,example\nUnit 1,yes,/jes/,是的,\"$example\"\n"
        val outcome = parse(csv)
        assertEquals(',', outcome.delimiter)
        assertEquals(5, outcome.columnCount)
        assertEquals(example, outcome.rows.first().word?.example)
    }

    @Test
    fun `单元列被识别并写入词条`() {
        val outcome = parse("unit,word,meaning\nUnit 1,apple,苹果\nUnit 2,book,书\n")
        assertTrue(outcome.headerDetected)
        assertEquals(0, outcome.mapping.unit)
        assertEquals("Unit 1", outcome.rows.first().word?.unit)
        assertEquals("Unit 2", outcome.rows[1].word?.unit)
    }

    @Test
    fun `没有单元列时单元为空`() {
        val outcome = parse("word,meaning\napple,苹果\n")
        assertEquals(null, outcome.mapping.unit)
        assertEquals(null, outcome.rows.first().word?.unit)
    }
}
