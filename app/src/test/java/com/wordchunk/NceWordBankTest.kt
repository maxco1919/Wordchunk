package com.wordchunk

import com.wordchunk.core.importer.WordBankParser
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** 校验随仓库提供的《新概念英语》1-4 册词库能被软件导入器完整解析。 */
class NceWordBankTest {

    private val bankDir: File by lazy {
        val candidates = listOf(
            File("../wordbanks/nce"),
            File("wordbanks/nce"),
            File("../../wordbanks/nce")
        )
        candidates.firstOrNull { it.isDirectory }
            ?: error("未找到 wordbanks/nce 目录，当前工作目录：${File(".").absolutePath}")
    }

    private val expected = mapOf(
        "新概念英语第一册.csv" to 860,
        "新概念英语第二册.csv" to 839,
        "新概念英语第三册.csv" to 1040,
        "新概念英语第四册.csv" to 780,
        "新概念英语1-4册合订.csv" to 3335
    )

    @Test
    fun `新概念英语词库全部通过软件导入校验`() {
        assertEquals(expected.keys, bankDir.listFiles()?.map { it.name }?.toSet())
        expected.forEach { (name, count) ->
            val outcome = WordBankParser.parse(File(bankDir, name).readBytes(), name)
            assertTrue(outcome.headerDetected, "$name 未识别到表头")
            assertEquals(0, outcome.invalidCount, "$name 存在被跳过的非法行")
            assertEquals(count, outcome.validCount, "$name 词条数不符")
            assertEquals(',', outcome.delimiter)
            assertEquals(0, outcome.mapping.unit)
            assertEquals(1, outcome.mapping.term)
            assertEquals(2, outcome.mapping.phonetic)
            assertEquals(3, outcome.mapping.meaning)
            val first = outcome.rows.first().word
            assertNotNull(first)
            assertTrue(first.unit?.endsWith("Lesson 1") == true, "$name 课次列异常")
            assertTrue(first.meaning.isNotBlank(), "$name 缺少释义")
            assertTrue(first.phonetic?.startsWith("[") == true, "$name 缺少音标")
        }
    }
}
