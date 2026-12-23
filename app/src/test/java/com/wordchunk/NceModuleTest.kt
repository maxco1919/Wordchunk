package com.wordchunk

import com.wordchunk.core.nce.NceCatalogParser
import com.wordchunk.core.nce.NceExerciseBuilder
import com.wordchunk.core.nce.NceQuestionKind
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** 校验新概念英语模块的内置课程数据与练习生成器。 */
class NceModuleTest {

    private val assetsDir: File by lazy {
        listOf(
            File("src/main/assets/nce"),
            File("../app/src/main/assets/nce"),
            File("app/src/main/assets/nce")
        ).firstOrNull { it.isDirectory }
            ?: error("未找到 assets/nce 目录，当前工作目录：${File(".").absolutePath}")
    }

    @Test
    fun `内置新概念课程数据完整且可解析`() {
        val meta = NceCatalogParser.parseMeta(File(assetsDir, "books.txt").readText())
        assertEquals(listOf("nce1", "nce2", "nce3", "nce4"), meta.map { it.id })
        val expectedUnits = mapOf("nce1" to 72, "nce2" to 96, "nce3" to 60, "nce4" to 48)
        var totalSentences = 0
        var totalWords = 0

        meta.forEach { bookMeta ->
            val book = NceCatalogParser.parseBook(bookMeta, File(assetsDir, "${bookMeta.id}.txt").readText())
            assertEquals(expectedUnits[bookMeta.id], book.units.size, "${bookMeta.id} 单元数不符")
            assertEquals(bookMeta.unitCount, book.units.size, "${bookMeta.id} 元数据单元数不符")
            assertEquals(book.units.map { it.index }, (1..book.units.size).toList())
            assertEquals(book.units.size, book.units.map { it.id }.toSet().size)

            book.units.forEach { unit ->
                assertTrue(unit.label.startsWith("Lesson"), "${unit.id} 课次标签异常")
                assertTrue(unit.title.isNotBlank(), "${unit.id} 标题为空")
                assertTrue(unit.sentences.isNotEmpty(), "${unit.id} 没有课文句子")
                assertTrue(unit.words.isNotEmpty(), "${unit.id} 没有单词")
                assertTrue(unit.sentences.all { it.en.isNotBlank() && it.zh.isNotBlank() })
                assertTrue(unit.words.all { it.term.isNotBlank() && it.meaning.isNotBlank() })
            }
            totalSentences += book.units.sumOf { it.sentences.size }
            totalWords += book.units.sumOf { it.words.size }
        }
        assertEquals(5649, totalSentences)
        assertEquals(3519, totalWords)
    }

    @Test
    fun `练习生成器生成四选一题目且结果稳定`() {
        val meta = NceCatalogParser.parseMeta(File(assetsDir, "books.txt").readText()).first()
        val book = NceCatalogParser.parseBook(meta, File(assetsDir, "${meta.id}.txt").readText())
        val unit = book.units.first()
        val pool = book.units.flatMap { it.words }

        val questions = NceExerciseBuilder.build(unit, pool)
        assertTrue(questions.size in 5..8, "题目数量异常：${questions.size}")
        questions.forEach { question ->
            assertEquals(4, question.options.size, "题目选项不是四个：${question.prompt}")
            assertEquals(4, question.options.map { it.lowercase() }.toSet().size, "选项存在重复")
            assertTrue(question.answer in question.options, "正确答案不在选项中")
            assertTrue(question.answerIndex in 0..3)
            assertTrue(question.prompt.isNotBlank())
        }
        assertTrue(questions.any { it.kind == NceQuestionKind.WORD_TO_MEANING })
        assertTrue(questions.any { it.kind == NceQuestionKind.MEANING_TO_WORD })
        val blankQuestions = questions.filter { it.kind == NceQuestionKind.SENTENCE_BLANK }
        assertTrue(blankQuestions.isNotEmpty(), "没有生成课文填空题")
        blankQuestions.forEach { question ->
            assertTrue(question.prompt.contains("____"), "填空题没有挖空")
            assertNotNull(question.hint)
        }
        assertEquals(questions, NceExerciseBuilder.build(unit, pool), "同一单元两次生成结果不一致")
    }

    @Test
    fun `解析器忽略不完整行`() {
        val meta = NceCatalogParser.parseMeta("BOOK\tn1\t第一册\tFirst\t初阶\t1\nBAD\tline\n")
        assertEquals(1, meta.size)
        val book = NceCatalogParser.parseBook(
            meta.first(),
            listOf(
                "BOOK\tn1\t第一册\tFirst\t初阶",
                "U\t1\tLesson 1\tTitle",
                "W\texcuse\t[ik'skju:z]\tv. 原谅",
                "S\tExcuse me!\t打扰一下！",
                "S\tbroken",
                "W\tbadline",
                "U\t2\tLesson 2\tSecond",
                "W\tme\t[mi:]\tpron. 我"
            ).joinToString("\n")
        )
        assertEquals(2, book.units.size)
        assertEquals("n1-1", book.units[0].id)
        assertEquals(1, book.units[0].words.size)
        assertEquals(1, book.units[0].sentences.size)
        assertEquals(0, book.units[1].sentences.size)
    }
}
