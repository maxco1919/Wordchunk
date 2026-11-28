package com.wordchunk.core.review

/**
 * 听写判定。纯函数，便于单测，也便于以后换更宽松的匹配策略（比如忽略英美拼写差异）。
 */
object DictationJudge {

    fun normalize(input: String): String =
        input.trim().lowercase().replace('\u2019', '\'')

    fun isBlank(input: String): Boolean = normalize(input).isEmpty()

    /**
     * 逐字母填空的输入过滤：只允许拼写相关字符，且不超过答案占位格数。
     * 词库词条只含字母、空格、连字符和撇号，其他输入（换行、标点、中文）直接丢弃。
     */
    fun slotInput(input: String, answer: String): String =
        input.filter { it.isLetter() || it == ' ' || it == '\'' || it == '’' || it == '-' }
            .take(answer.length)

    fun isCorrect(input: String, answer: String): Boolean {
        val a = normalize(input)
        if (a.isEmpty()) return false
        return a == normalize(answer)
    }

    /**
     * 逐位对比：返回与答案等长的布尔表，true 表示该位拼对。
     * 只做位置对比，不做编辑距离对齐——位置对比对学习者更直观
     * （少打一个字母时，后续所有位置都会标红，正好提示"这里漏了"）。
     */
    fun charFlags(input: String, answer: String): List<Boolean> {
        val a = normalize(input)
        val b = normalize(answer)
        return b.indices.map { i -> i < a.length && a[i] == b[i] }
    }
}
