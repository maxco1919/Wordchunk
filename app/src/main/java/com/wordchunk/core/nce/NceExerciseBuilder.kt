package com.wordchunk.core.nce

import kotlin.random.Random

enum class NceQuestionKind(val label: String) {
    WORD_TO_MEANING("看英文选中文"),
    MEANING_TO_WORD("看中文选英文"),
    SENTENCE_BLANK("课文填空")
}

data class NceQuestion(
    val kind: NceQuestionKind,
    val prompt: String,
    val hint: String?,
    val options: List<String>,
    val answer: String
) {
    val answerIndex: Int get() = options.indexOf(answer)
}

/**
 * 根据单课的单词与课文确定性生成练习：英译中、中译英、课文填空。
 * 同一单元每次生成的题目一致（题目顺序与选项打乱由单元 id 作为种子）。
 */
object NceExerciseBuilder {

    fun build(
        unit: NceUnit,
        pool: List<NceWord>,
        limit: Int = 8,
        seed: Long = unit.id.hashCode().toLong()
    ): List<NceQuestion> {
        if (limit <= 0) return emptyList()
        val rng = Random(seed)
        val unitWords = unit.words.distinctBy { it.term.lowercase() }
        val allWords = (unitWords + pool).distinctBy { it.term.lowercase() }
        if (allWords.size < 4 || unitWords.isEmpty()) return emptyList()

        val questions = mutableListOf<NceQuestion>()
        val targetWords = unitWords.shuffled(rng).take(minOf(6, unitWords.size))

        targetWords.forEachIndexed { index, word ->
            if (questions.size >= limit) return@forEachIndexed
            val kind = if (index % 2 == 0) NceQuestionKind.WORD_TO_MEANING else NceQuestionKind.MEANING_TO_WORD
            val answer = if (kind == NceQuestionKind.WORD_TO_MEANING) word.meaning else word.term
            val candidates = allWords
                .filter { it.term.lowercase() != word.term.lowercase() }
                .map { if (kind == NceQuestionKind.WORD_TO_MEANING) it.meaning else it.term }
            val distractors = pickDistractors(candidates, answer, 3, rng)
            if (distractors.size < 3) return@forEachIndexed
            questions += NceQuestion(
                kind = kind,
                prompt = if (kind == NceQuestionKind.WORD_TO_MEANING) word.term else word.meaning,
                hint = null,
                options = (distractors + answer).shuffled(rng),
                answer = answer
            )
        }

        val remaining = limit - questions.size
        if (remaining > 0) {
            val sentenceQuestions = mutableListOf<NceQuestion>()
            val usedWords = mutableSetOf<String>()
            for (sentence in unit.sentences) {
                if (sentenceQuestions.size >= remaining) break
                if (sentence.en.length > 240) continue
                val matched = unitWords.firstOrNull { word ->
                    word.term.length >= 2 &&
                        word.term.lowercase() !in usedWords &&
                        containsWord(sentence.en, word.term)
                } ?: continue
                val blanked = replaceWord(sentence.en, matched.term)
                if (blanked == sentence.en) continue
                val answer = matched.term
                val candidates = allWords
                    .filter { it.term.lowercase() != matched.term.lowercase() }
                    .map { it.term }
                val distractors = pickDistractors(candidates, answer, 3, rng)
                if (distractors.size < 3) continue
                usedWords += matched.term.lowercase()
                sentenceQuestions += NceQuestion(
                    kind = NceQuestionKind.SENTENCE_BLANK,
                    prompt = blanked,
                    hint = sentence.zh,
                    options = (distractors + answer).shuffled(rng),
                    answer = answer
                )
            }
            questions += sentenceQuestions
        }
        return questions.take(limit)
    }

    private fun pickDistractors(
        candidates: List<String>,
        answer: String,
        count: Int,
        rng: Random
    ): List<String> {
        val pool = candidates
            .filter { it.isNotBlank() && it.lowercase() != answer.lowercase() }
            .distinctBy { it.lowercase() }
        if (pool.size < count) return emptyList()
        return pool.shuffled(rng).take(count)
    }

    private fun containsWord(sentence: String, term: String): Boolean =
        wordRegex(term).containsMatchIn(sentence)

    private fun replaceWord(sentence: String, term: String): String =
        wordRegex(term).replaceFirst(sentence, "____")

    private fun wordRegex(term: String): Regex =
        Regex("(?i)(?<![\\p{L}])${Regex.escape(term)}(?![\\p{L}])")
}
