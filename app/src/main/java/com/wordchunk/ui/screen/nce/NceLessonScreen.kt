package com.wordchunk.ui.screen.nce

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.nce.NceExerciseBuilder
import com.wordchunk.core.nce.NceQuestion
import com.wordchunk.core.nce.NceQuestionKind
import com.wordchunk.core.nce.NceSentence
import com.wordchunk.core.nce.NceUnit
import com.wordchunk.core.nce.NceWord
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.repo.NceProgressRepository
import com.wordchunk.data.repo.NceRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SelectChip
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NceTab(val label: String) {
    WORDS("单词表"),
    TEXT("课文"),
    EXERCISE("练习")
}

data class NceLessonState(
    val loading: Boolean = true,
    val bookTitle: String = "",
    val unit: NceUnit? = null,
    val tab: NceTab = NceTab.WORDS,
    val showTranslation: Boolean = true,
    val slow: Boolean = false,
    val playingAll: Boolean = false,
    val activeSentence: Int? = null,
    val questions: List<NceQuestion> = emptyList(),
    val questionIndex: Int = 0,
    val selectedOption: Int? = null,
    val correctCount: Int = 0,
    val finished: Boolean = false,
    val bestScore: Int? = null,
    val completedBefore: Boolean = false
) {
    val currentQuestion: NceQuestion? get() = questions.getOrNull(questionIndex)
    val scorePercent: Int
        get() = if (questions.isEmpty()) 0 else correctCount * 100 / questions.size
}

class NceLessonViewModel(
    private val bookId: String,
    private val unitIndex: Int,
    private val nceRepository: NceRepository,
    private val progressRepository: NceProgressRepository,
    private val ttsSpeaker: TtsSpeaker,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val _state = MutableStateFlow(NceLessonState())
    val state: StateFlow<NceLessonState> = _state.asStateFlow()

    private var ttsRate = 1.0f
    private var bookWordPool: List<NceWord> = emptyList()
    private var playAllJob: Job? = null
    private var resumeIndex: Int = 0

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { ttsRate = it.ttsRate }
        }
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) { nceRepository.book(bookId) }
            val unit = book?.units?.firstOrNull { it.index == unitIndex }
            bookWordPool = book?.units?.flatMap { it.words }.orEmpty()
            _state.update {
                it.copy(
                    loading = false,
                    bookTitle = book?.meta?.title.orEmpty(),
                    unit = unit
                )
            }
            if (unit != null) progressRepository.setLastUnit(unit.id)
        }
        viewModelScope.launch {
            progressRepository.progress.collect { progress ->
                val unitId = _state.value.unit?.id ?: "$bookId-$unitIndex"
                _state.update {
                    it.copy(
                        bestScore = progress.scores[unitId],
                        completedBefore = unitId in progress.doneUnits
                    )
                }
            }
        }
    }

    fun selectTab(tab: NceTab) {
        if (tab != NceTab.TEXT) stopPlayAll()
        if (tab == NceTab.EXERCISE) ensureQuestions()
        _state.update { it.copy(tab = tab) }
    }

    private fun ensureQuestions() {
        val current = _state.value
        if (current.questions.isNotEmpty()) return
        val unit = current.unit ?: return
        val questions = NceExerciseBuilder.build(unit, bookWordPool)
        _state.update {
            it.copy(
                questions = questions,
                questionIndex = 0,
                selectedOption = null,
                correctCount = 0,
                finished = false
            )
        }
    }

    fun toggleTranslation() {
        _state.update { it.copy(showTranslation = !it.showTranslation) }
    }

    fun toggleSlow() {
        _state.update { it.copy(slow = !it.slow) }
    }

    fun speakSentence(index: Int) {
        val unit = _state.value.unit ?: return
        val sentence = unit.sentences.getOrNull(index) ?: return
        stopPlayAll()
        _state.update { it.copy(activeSentence = index) }
        ttsSpeaker.speak(sentence.en, rate = currentRate())
    }

    fun speakWord(term: String) {
        stopPlayAll()
        ttsSpeaker.speak(term, rate = currentRate())
    }

    /** 课文页「播放 / 暂停」：顺序播放整课；暂停后再按从当前句继续。 */
    fun togglePlayAll() {
        if (_state.value.playingAll) {
            pausePlayAll()
        } else {
            startPlayAll(resumeIndex)
        }
    }

    private fun startPlayAll(fromIndex: Int) {
        val unit = _state.value.unit ?: return
        if (unit.sentences.isEmpty()) return
        val start = fromIndex.coerceIn(0, unit.sentences.lastIndex)
        playAllJob?.cancel()
        ttsSpeaker.stop()
        resumeIndex = start
        _state.update { it.copy(playingAll = true, activeSentence = start) }
        playAllJob = viewModelScope.launch {
            for (index in start until unit.sentences.size) {
                if (!isActive) break
                resumeIndex = index
                _state.update { it.copy(activeSentence = index) }
                val spoken = ttsSpeaker.speakBlocking(unit.sentences[index].en, rate = currentRate())
                if (!isActive) break
                delay(if (spoken) SENTENCE_GAP_MS else NO_AUDIO_GAP_MS)
            }
            if (isActive) {
                resumeIndex = 0
                _state.update { it.copy(playingAll = false) }
            }
        }
    }

    private fun pausePlayAll() {
        val lastIndex = (_state.value.unit?.sentences?.size ?: 1) - 1
        resumeIndex = (_state.value.activeSentence ?: 0).coerceIn(0, maxOf(lastIndex, 0))
        playAllJob?.cancel()
        playAllJob = null
        ttsSpeaker.stop()
        _state.update { it.copy(playingAll = false) }
    }

    private fun stopPlayAll() {
        playAllJob?.cancel()
        playAllJob = null
        resumeIndex = 0
        if (_state.value.playingAll) {
            _state.update { it.copy(playingAll = false) }
        }
        ttsSpeaker.stop()
    }

    fun selectOption(optionIndex: Int) {
        val current = _state.value
        val question = current.currentQuestion ?: return
        if (current.selectedOption != null) return
        val correct = optionIndex == question.answerIndex
        _state.update {
            it.copy(
                selectedOption = optionIndex,
                correctCount = it.correctCount + if (correct) 1 else 0
            )
        }
    }

    fun nextQuestion() {
        val current = _state.value
        if (current.selectedOption == null) return
        if (current.questionIndex >= current.questions.lastIndex) {
            val score = current.correctCount
            _state.update { it.copy(finished = true) }
            val unitId = current.unit?.id ?: return
            viewModelScope.launch { progressRepository.markDone(unitId, score) }
        } else {
            _state.update { it.copy(questionIndex = it.questionIndex + 1, selectedOption = null) }
        }
    }

    fun retry() {
        val unit = _state.value.unit ?: return
        val questions = NceExerciseBuilder.build(unit, bookWordPool)
        _state.update {
            it.copy(
                questions = questions,
                questionIndex = 0,
                selectedOption = null,
                correctCount = 0,
                finished = false
            )
        }
    }

    private fun currentRate(): Float =
        if (_state.value.slow) (ttsRate * 0.6f).coerceAtLeast(0.5f) else ttsRate

    override fun onCleared() {
        playAllJob?.cancel()
        ttsSpeaker.stop()
        super.onCleared()
    }

    private companion object {
        const val SENTENCE_GAP_MS = 260L
        const val NO_AUDIO_GAP_MS = 600L
    }
}

@Composable
fun NceLessonScreen(
    bookId: String,
    unitIndex: Int,
    onBack: () -> Unit
) {
    val viewModel = rememberViewModel<NceLessonViewModel>(key = "nce-lesson-$bookId-$unitIndex") {
        NceLessonViewModel(
            bookId = bookId,
            unitIndex = unitIndex,
            nceRepository = it.nceRepository,
            progressRepository = it.nceProgressRepository,
            ttsSpeaker = it.ttsSpeaker,
            settingsRepository = it.settingsRepository
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit = state.unit

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = unit?.label ?: "课程",
            subtitle = unit?.title ?: state.bookTitle,
            onBack = onBack
        )

        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 96.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }

            unit == null -> EmptyState(
                title = "找不到这一课",
                message = "内置课程数据可能不完整，请重新安装应用或检查 assets/nce 文件。"
            )

            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NceTab.entries.forEach { tab ->
                        NceTabPill(
                            text = tab.label,
                            selected = state.tab == tab,
                            modifier = Modifier.weight(1f),
                            onClick = { viewModel.selectTab(tab) }
                        )
                    }
                }
                Spacer(Modifier.size(12.dp))

                when (state.tab) {
                    NceTab.WORDS -> WordsTab(
                        words = unit.words,
                        onSpeak = viewModel::speakWord
                    )

                    NceTab.TEXT -> TextTab(
                        unit = unit,
                        showTranslation = state.showTranslation,
                        slow = state.slow,
                        playingAll = state.playingAll,
                        activeSentence = state.activeSentence,
                        onToggleTranslation = viewModel::toggleTranslation,
                        onToggleSlow = viewModel::toggleSlow,
                        onTogglePlayAll = viewModel::togglePlayAll,
                        onSpeakSentence = viewModel::speakSentence
                    )

                    NceTab.EXERCISE -> ExerciseTab(
                        state = state,
                        onSelectOption = viewModel::selectOption,
                        onNext = viewModel::nextQuestion,
                        onRetry = viewModel::retry,
                        onBack = onBack
                    )
                }
            }
        }
    }
}

@Composable
private fun NceTabPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WordsTab(
    words: List<NceWord>,
    onSpeak: (String) -> Unit
) {
    if (words.isEmpty()) {
        EmptyState(
            title = "本课暂无单词",
            message = "可以切换到「课文」逐句点读。"
        )
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(words, key = { it.term.lowercase() }) { word ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSpeak(word.term) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = word.term,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (word.phonetic.isNotBlank()) {
                                Text(
                                    text = word.phonetic,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SemanticColors.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.size(3.dp))
                        Text(
                            text = word.meaning,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.size(8.dp))
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "朗读",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TextTab(
    unit: NceUnit,
    showTranslation: Boolean,
    slow: Boolean,
    playingAll: Boolean,
    activeSentence: Int?,
    onToggleTranslation: () -> Unit,
    onToggleSlow: () -> Unit,
    onTogglePlayAll: () -> Unit,
    onSpeakSentence: (Int) -> Unit
) {
    val listState = rememberLazyListState()
    val latestActive by rememberUpdatedState(activeSentence)

    // 连续播放时，当前句落到视口下半区后，用匀速缓动把该句缓慢移到上方约 1/4 处；
    // 用 collect 串行处理，滚动动画不会因下一句开始而被中途打断，避免画面抖动。
    LaunchedEffect(playingAll) {
        if (!playingAll) return@LaunchedEffect
        snapshotFlow { latestActive }.collect { index ->
            if (index == null) return@collect
            val layout = listState.layoutInfo
            val viewport = layout.viewportSize.height
            if (viewport <= 0) return@collect
            val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
            if (item == null) {
                listState.animateScrollToItem(index)
                return@collect
            }
            val lowerBound = viewport * FOLLOW_TRIGGER_RATIO
            val anchor = viewport * FOLLOW_ANCHOR_RATIO
            if (item.offset + item.size > lowerBound) {
                val delta = item.offset - anchor
                if (delta > 12f) {
                    val durationMs = (delta / FOLLOW_SPEED_PX_PER_MS).toInt()
                        .coerceIn(FOLLOW_MIN_MS, FOLLOW_MAX_MS)
                    val durationNs = durationMs * 1_000_000f
                    val startNanos = withFrameNanos { it }
                    var moved = 0f
                    while (moved < delta) {
                        val step = withFrameNanos { now ->
                            val progress = ((now - startNanos) / durationNs).coerceIn(0f, 1f)
                            val target = delta * FastOutSlowInEasing.transform(progress)
                            val diff = target - moved
                            moved = target
                            diff
                        }
                        if (step > 0f) listState.scrollBy(step)
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectChip(text = "显示中文", selected = showTranslation, onClick = onToggleTranslation)
            SelectChip(text = "慢速 0.6x", selected = slow, onClick = onToggleSlow)
            Spacer(Modifier.weight(1f))
            PlayAllButton(playing = playingAll, onClick = onTogglePlayAll)
        }
        Spacer(Modifier.size(8.dp))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(unit.sentences) { index, sentence ->
                SentenceCard(
                    sentence = sentence,
                    active = activeSentence == index,
                    showTranslation = showTranslation,
                    onClick = { onSpeakSentence(index) }
                )
            }
        }
    }
}

@Composable
private fun PlayAllButton(playing: Boolean, onClick: () -> Unit) {
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (playing) {
            // 两条暂停竖线，避免依赖可能缺失的扩展图标
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 12.dp)
                        .background(onPrimary, RoundedCornerShape(1.dp))
                )
                Box(
                    modifier = Modifier
                        .size(width = 3.dp, height = 12.dp)
                        .background(onPrimary, RoundedCornerShape(1.dp))
                )
            }
        } else {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = onPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = if (playing) "暂停" else "播放",
            style = MaterialTheme.typography.labelLarge,
            color = onPrimary
        )
    }
}

private const val FOLLOW_TRIGGER_RATIO = 0.62f
private const val FOLLOW_ANCHOR_RATIO = 0.26f

/** 自动上滑速度：约 520 像素/秒，配合 0.5~1.6 秒的缓动时长，跟随朗读缓慢移动。 */
private const val FOLLOW_SPEED_PX_PER_MS = 0.52f
private const val FOLLOW_MIN_MS = 500
private const val FOLLOW_MAX_MS = 1600

@Composable
private fun SentenceCard(
    sentence: NceSentence,
    active: Boolean,
    showTranslation: Boolean,
    onClick: () -> Unit
) {
    val contentColor = if (active) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (active) 0.dp else 1.dp),
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.10f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sentence.en,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = contentColor
                )
                if (showTranslation) {
                    Spacer(Modifier.size(5.dp))
                    Text(
                        text = sentence.zh,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (active) contentColor.copy(alpha = 0.78f) else SemanticColors.muted
                    )
                }
            }
            Spacer(Modifier.size(8.dp))
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = "点读",
                tint = if (active) MaterialTheme.colorScheme.primary else SemanticColors.muted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ExerciseTab(
    state: NceLessonState,
    onSelectOption: (Int) -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    if (state.questions.isEmpty()) {
        EmptyState(
            title = "本课暂无可用练习",
            message = "本课的单词或课文内容不足以生成题目，可以先学习单词表和课文。"
        )
        return
    }

    if (state.finished) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.size(12.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "练习完成",
                        style = MaterialTheme.typography.labelLarge,
                        color = SemanticColors.muted
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "${state.correctCount} / ${state.questions.size}",
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 40.sp),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "正确率 ${state.scorePercent}%",
                        style = MaterialTheme.typography.titleMedium
                    )
                    val best = state.bestScore
                    if (best != null && best > 0) {
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = "最高分 $best 分",
                            style = MaterialTheme.typography.bodySmall,
                            color = SemanticColors.muted
                        )
                    }
                    Spacer(Modifier.size(16.dp))
                    ThinProgressBar(ratio = state.scorePercent / 100f)
                }
            }
            Spacer(Modifier.size(16.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth()
            ) { Text("再练一次") }
            Spacer(Modifier.size(6.dp))
            TextButton(
                onClick = onBack,
                modifier = Modifier.fillMaxWidth()
            ) { Text("返回课程") }
        }
        return
    }

    val question = state.currentQuestion ?: return
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "第 ${state.questionIndex + 1} / ${state.questions.size} 题",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "答对 ${state.correctCount} 题",
                style = MaterialTheme.typography.bodySmall,
                color = SemanticColors.muted
            )
        }
        Spacer(Modifier.size(10.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = question.kind.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    text = question.prompt,
                    style = if (question.kind == NceQuestionKind.SENTENCE_BLANK) {
                        MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp)
                    } else {
                        MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 32.sp)
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val hint = question.hint
                if (!hint.isNullOrBlank()) {
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted
                    )
                }
            }
        }
        Spacer(Modifier.size(12.dp))

        val revealed = state.selectedOption != null
        question.options.forEachIndexed { index, option ->
            val isCorrect = index == question.answerIndex
            val isSelected = state.selectedOption == index
            val containerColor = when {
                revealed && isCorrect -> SemanticColors.correct.copy(alpha = 0.14f)
                revealed && isSelected -> SemanticColors.wrong.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surface
            }
            val borderColor = when {
                revealed && isCorrect -> SemanticColors.correct
                revealed && isSelected -> SemanticColors.wrong
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable(enabled = !revealed) { onSelectOption(index) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = containerColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ('A' + index).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Text(
                        text = option,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (revealed) {
            val correct = state.selectedOption == question.answerIndex
            Text(
                text = if (correct) "回答正确" else "正确答案：${question.answer}",
                style = MaterialTheme.typography.bodyMedium,
                color = if (correct) SemanticColors.correct else SemanticColors.wrong,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Spacer(Modifier.size(4.dp))
            Button(
                onClick = onNext,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.questionIndex == state.questions.lastIndex) "查看结果" else "下一题")
            }
        }
    }
}
