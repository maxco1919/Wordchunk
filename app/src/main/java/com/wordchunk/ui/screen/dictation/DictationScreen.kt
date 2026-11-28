package com.wordchunk.ui.screen.dictation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.review.DictationJudge
import com.wordchunk.data.model.WordWithState
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.DiffText
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SelectChip
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DictationScope(val label: String) {
    ALL("本词书"),
    UNIT("本单元"),
    WRONG("错词"),
    STARRED("难词")
}

/** 按题号保存作答，供「上一个 / 下一个」回看时恢复输入与判定结果。 */
data class DictationAnswer(val input: String, val correct: Boolean)

data class DictationState(
    val scope: DictationScope = DictationScope.ALL,
    val count: Int = 10,
    val running: Boolean = false,
    val items: List<WordWithState> = emptyList(),
    val index: Int = 0,
    val input: String = "",
    val submitted: Boolean = false,
    val lastCorrect: Boolean = false,
    val correctCount: Int = 0,
    val wrongItems: List<WordWithState> = emptyList(),
    val answers: Map<Int, DictationAnswer> = emptyMap(),
    val finished: Boolean = false,
    val notice: String? = null,
    val units: List<String> = emptyList(),
    val selectedUnit: String? = null
) {
    val current: WordWithState? get() = items.getOrNull(index)
    val ratio: Float
        get() = if (items.isEmpty()) 0f else correctCount.toFloat() / items.size.toFloat()
}

class DictationViewModel(
    private val bookId: Long,
    private val studyRepository: StudyRepository,
    private val bookRepository: WordBookRepository,
    private val tts: TtsSpeaker
) : ViewModel() {

    private val _state = MutableStateFlow(DictationState())
    val state: StateFlow<DictationState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val units = withContext(Dispatchers.IO) { bookRepository.units(bookId).map { it.unit } }
            _state.value = _state.value.copy(units = units, selectedUnit = units.firstOrNull())
        }
    }

    fun selectUnit(unit: String) {
        if (_state.value.running) return
        _state.value = _state.value.copy(selectedUnit = unit)
    }

    fun setScope(scope: DictationScope) {
        if (_state.value.running) return
        _state.value = _state.value.copy(scope = scope)
    }

    fun setCount(count: Int) {
        if (_state.value.running) return
        _state.value = _state.value.copy(count = count)
    }

    fun start() {
        val current = _state.value
        viewModelScope.launch {
            val pool = withContext(Dispatchers.IO) {
                when (current.scope) {
                    DictationScope.ALL -> studyRepository.randomPool(bookId, current.count)
                    DictationScope.UNIT -> studyRepository.randomPool(
                        bookId,
                        current.count,
                        unit = current.selectedUnit
                    )
                    DictationScope.WRONG ->
                        studyRepository.wrongWords(bookId, 300).shuffled().take(current.count)
                    DictationScope.STARRED ->
                        studyRepository.starredWords(bookId, 300).shuffled().take(current.count)
                }
            }
            if (pool.isEmpty()) {
                _state.value = current.copy(
                    notice = "「${current.scope.label}」范围里没有可测的词，换个范围试试。"
                )
                return@launch
            }
            _state.value = current.copy(
                running = true,
                items = pool,
                index = 0,
                input = "",
                submitted = false,
                lastCorrect = false,
                correctCount = 0,
                wrongItems = emptyList(),
                answers = emptyMap(),
                finished = false,
                notice = null
            )
            speakMeaning()
        }
    }

    fun onInputChange(text: String) {
        val item = _state.value.current
        _state.value = _state.value.copy(
            input = if (item == null) text else DictationJudge.slotInput(text, item.term)
        )
    }

    /** 切换题目时恢复该题已保存的作答，避免重复计分。 */
    private fun show(index: Int) {
        val s = _state.value
        val answer = s.answers[index]
        _state.value = s.copy(
            index = index,
            input = answer?.input.orEmpty(),
            submitted = answer != null,
            lastCorrect = answer?.correct ?: false,
            notice = null
        )
        speakMeaning()
    }

    /** 默认题干：朗读中文释义，让听写变成「听中文写英文」。 */
    fun speakMeaning() {
        val item = _state.value.current ?: return
        if (item.meaning.isNotBlank()) {
            tts.speakChinese(item.meaning)
        } else {
            tts.speak(item.term)
        }
    }

    /** 题目旁的英文读音按钮：一次点击只触发一次英语 TTS。 */
    fun speakEnglish() {
        _state.value.current?.let { tts.speak(it.term) }
    }

    fun replaySlowly() {
        _state.value.current?.let { tts.speak(it.term, rate = 0.7f) }
    }

    fun submit() {
        val s = _state.value
        val item = s.current ?: return
        if (s.submitted) return
        if (DictationJudge.isBlank(s.input)) {
            _state.value = s.copy(notice = "还没输入内容")
            return
        }
        val correct = DictationJudge.isCorrect(s.input, item.term)
        val answers = s.answers + (s.index to DictationAnswer(s.input, correct))
        _state.value = s.copy(
            submitted = true,
            lastCorrect = correct,
            correctCount = answers.values.count { it.correct },
            wrongItems = s.items.filterIndexed { index, _ ->
                answers[index]?.correct == false
            },
            answers = answers,
            notice = null
        )
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                studyRepository.markDictation(item, s.input, correct)
            }
        }
    }

    fun previous() {
        val s = _state.value
        if (s.items.isEmpty()) return
        show((s.index - 1 + s.items.size) % s.items.size)
    }

    fun next() {
        val s = _state.value
        val nextIndex = s.index + 1
        if (nextIndex >= s.items.size) {
            _state.value = s.copy(finished = true, running = false)
        } else {
            show(nextIndex)
        }
    }

    fun retryWrong() {
        val s = _state.value
        if (s.wrongItems.isEmpty()) return
        _state.value = s.copy(
            running = true,
            items = s.wrongItems.shuffled(),
            index = 0,
            input = "",
            submitted = false,
            correctCount = 0,
            wrongItems = emptyList(),
            answers = emptyMap(),
            finished = false,
            notice = null
        )
        speakMeaning()
    }

    fun restart() {
        val s = _state.value
        _state.value = s.copy(
            running = false,
            items = emptyList(),
            index = 0,
            input = "",
            submitted = false,
            correctCount = 0,
            wrongItems = emptyList(),
            answers = emptyMap(),
            finished = false,
            notice = null
        )
    }
}

@Composable
fun DictationScreen(bookId: Long, onBack: () -> Unit) {
    val viewModel = rememberViewModel<DictationViewModel>(key = "dictation-$bookId") {
        DictationViewModel(bookId, it.studyRepository, it.bookRepository, it.ttsSpeaker)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "听写测试",
            onBack = onBack,
            trailing = {
                if (state.running) {
                    Text("${state.index + 1}/${state.items.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted)
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (state.notice != null) {
                Text(
                    text = state.notice.orEmpty(),
                    color = SemanticColors.wrong,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            when {
                state.finished -> ResultArea(
                    state = state,
                    onRetryWrong = viewModel::retryWrong,
                    onRestart = viewModel::restart
                )

                !state.running -> ConfigArea(
                    state = state,
                    onScope = viewModel::setScope,
                    onCount = viewModel::setCount,
                    onUnit = viewModel::selectUnit,
                    onStart = viewModel::start
                )

                else -> QuizArea(
                    state = state,
                    onChinese = viewModel::speakMeaning,
                    onEnglish = viewModel::speakEnglish,
                    onSlow = viewModel::replaySlowly,
                    onInput = viewModel::onInputChange,
                    onSubmit = viewModel::submit
                )
            }
        }

        if (state.running && !state.finished) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = viewModel::previous,
                    modifier = Modifier.weight(1f)
                ) { Text("上一个") }
                Button(
                    onClick = viewModel::next,
                    modifier = Modifier.weight(1f)
                ) { Text("下一个") }
            }
        }
    }
}

@Composable
private fun ConfigArea(
    state: DictationState,
    onScope: (DictationScope) -> Unit,
    onCount: (Int) -> Unit,
    onUnit: (String) -> Unit,
    onStart: () -> Unit
) {
    SectionCard(title = "测试范围") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DictationScope.entries.forEach { scope ->
                ChoiceChip(
                    text = scope.label,
                    selected = state.scope == scope,
                    onClick = { onScope(scope) }
                )
            }
        }
        if (state.scope == DictationScope.UNIT) {
            Spacer(Modifier.size(10.dp))
            if (state.units.isEmpty()) {
                Text(
                    text = "这本书没有单元信息，请改用「本词书」。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.units.chunked(4).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.forEach { unit ->
                                SelectChip(
                                    text = unit,
                                    selected = state.selectedUnit == unit
                                ) { onUnit(unit) }
                            }
                        }
                    }
                }
            }
        }
    }

    SectionCard(title = "题目数量") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 20).forEach { value ->
                ChoiceChip(
                    text = "$value 题",
                    selected = state.count == value,
                    onClick = { onCount(value) }
                )
            }
        }
    }

    SectionCard(title = "怎么测") {
        Text(
            "每题默认自动朗读中文释义，题干文字同时显示在屏幕上。听写时写出对应的英文单词，" +
                "点「英文读音」可听发音（每点一次播放一次），提交时忽略大小写与首尾空格。"
        )
        Spacer(Modifier.size(12.dp))
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("开始听写") }
    }
}

@Composable
private fun QuizArea(
    state: DictationState,
    onChinese: () -> Unit,
    onEnglish: () -> Unit,
    onSlow: () -> Unit,
    onInput: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val item = state.current
    if (item == null) {
        EmptyState(title = "没有题目", message = "回到上一步重新选择范围。")
        return
    }

    SectionCard(title = "第 ${state.index + 1} 题") {
        Text(
            text = "听中文释义，写出对应的英文单词",
            style = MaterialTheme.typography.bodyMedium,
            color = SemanticColors.muted
        )
        Spacer(Modifier.size(8.dp))
        Text(text = item.meaning, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onChinese) { Text("中文释义") }
            Button(onClick = onEnglish) { Text("英文读音") }
            OutlinedButton(onClick = onSlow) { Text("慢速") }
        }
        Spacer(Modifier.size(6.dp))
        Text(
            text = "「英文读音」每点一次播放一次；设备无中文语音时可直接看上面的释义文字作答。",
            style = MaterialTheme.typography.labelSmall,
            color = SemanticColors.muted
        )
        Spacer(Modifier.size(14.dp))
        LetterSlots(
            answer = item.term,
            input = state.input,
            enabled = !state.submitted,
            onInput = onInput
        )
        Spacer(Modifier.size(12.dp))
        if (!state.submitted) {
            Button(onClick = onSubmit, modifier = Modifier.fillMaxWidth()) { Text("提交") }
        } else {
            FeedbackBlock(state = state, item = item)
        }
    }

    Text(
        text = "已答对 ${state.correctCount} 题 · 错 ${state.wrongItems.size} 题",
        style = MaterialTheme.typography.bodyMedium,
        color = SemanticColors.muted
    )
}

/**
 * 逐字母填空：答案每个字符一个独立下划线空格。
 *
 * 用一个透明 BasicTextField 承接键盘事件（退格、粘贴、光标移动都交给系统处理），
 * decorationBox 里按答案长度画格子和已输入字符，避免出现几十个各自抢焦点的输入框。
 */
@Composable
private fun LetterSlots(
    answer: String,
    input: String,
    enabled: Boolean,
    onInput: (String) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    // drawBehind 的 lambda 不是 @Composable，颜色必须在进入绘制作用域前取好。
    val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
    val slotWidth = 30.dp
    val slotGap = 4.dp
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { focusRequester.requestFocus() },
        contentAlignment = Alignment.Center
    ) {
        val slotsWidth = slotWidth * answer.length.toFloat() +
            slotGap * maxOf(answer.length - 1, 0).toFloat()
        val fieldWidth = minOf(maxWidth, slotsWidth).coerceAtLeast(1.dp)
        BasicTextField(
            value = input,
            onValueChange = onInput,
            enabled = enabled,
            singleLine = true,
            textStyle = TextStyle(
                color = Color.Transparent,
                fontSize = 26.sp,
                fontFamily = FontFamily.Serif
            ),
            cursorBrush = SolidColor(Color.Transparent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            modifier = Modifier
                .width(fieldWidth)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier.horizontalScroll(scrollState),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(slotGap)
                ) {
                    for (i in answer.indices) {
                        val typed = input.getOrNull(i)
                        Box(
                            modifier = Modifier
                                .width(slotWidth)
                                .height(44.dp)
                                .drawBehind {
                                    val y = size.height - 2.dp.toPx()
                                    drawLine(
                                        color = lineColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width, y),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (typed != null) {
                                Text(
                                    text = typed.toString(),
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontFamily = FontFamily.Serif,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (focused && enabled && i == input.length) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(26.dp)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                    // 真实的输入框保持极窄且透明，键盘事件仍落在整个 BasicTextField 上。
                    Box(modifier = Modifier.size(1.dp)) { innerTextField() }
                }
            }
        )
    }
}

@Composable
private fun FeedbackBlock(state: DictationState, item: WordWithState) {
    val color = if (state.lastCorrect) SemanticColors.correct else SemanticColors.wrong
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Text(
            text = if (state.lastCorrect) "对了：${item.term}" else "写错了，正确拼写如下",
            style = MaterialTheme.typography.titleMedium,
            color = color
        )
        Spacer(Modifier.size(6.dp))
        DiffText(input = state.input, answer = item.term)
        if (!item.phonetic.isNullOrBlank()) {
            Text(text = item.phonetic.orEmpty(), color = SemanticColors.muted)
        }
        Spacer(Modifier.size(4.dp))
        Text(text = item.meaning, style = MaterialTheme.typography.bodyLarge)
        if (!state.lastCorrect) {
            Spacer(Modifier.size(4.dp))
            Text(
                text = "你的输入：${state.input.trim()}",
                style = MaterialTheme.typography.bodyMedium,
                color = SemanticColors.muted
            )
        }
    }
}

@Composable
private fun ResultArea(
    state: DictationState,
    onRetryWrong: () -> Unit,
    onRestart: () -> Unit
) {
    SectionCard(title = "本组结果") {
        Text(
            text = "正确率 ${(state.ratio * 100).toInt()}%",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "答对 ${state.correctCount} / ${state.items.size}",
            color = SemanticColors.muted
        )
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.wrongItems.isNotEmpty()) {
                Button(onClick = onRetryWrong) { Text("重练这 ${state.wrongItems.size} 个错词") }
            }
            TextButton(onClick = onRestart) { Text("再测一组") }
        }
    }

    if (state.wrongItems.isNotEmpty()) {
        SectionCard(title = "错词清单") {
            state.wrongItems.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = item.term, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = item.meaning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SemanticColors.muted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    val color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .background(background, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    )
}
