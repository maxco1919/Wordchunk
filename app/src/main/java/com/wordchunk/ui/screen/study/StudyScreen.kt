package com.wordchunk.ui.screen.study

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.audio.TtsStatus
import com.wordchunk.core.importer.ExampleCodec
import com.wordchunk.core.importer.ExampleSentence
import com.wordchunk.core.phonics.SplitResult
import com.wordchunk.core.phonics.SyllableChunk
import com.wordchunk.core.phonics.SyllableSplitter
import com.wordchunk.core.review.StatsCalculator
import com.wordchunk.core.review.StudyGrade
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.core.text.TargetFinder
import com.wordchunk.data.model.WordWithState
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SelectChip
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.SyllableHeadline
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StudyState(
    val loading: Boolean = true,
    val cards: List<WordWithState> = emptyList(),
    val index: Int = 0,
    val units: List<String> = emptyList(),
    val selectedUnit: String? = null,
    val pendingOnly: Boolean = false,
    val split: SplitResult? = null,
    val exampleVariant: Int = 0,
    val highlightedRange: IntRange? = null,
    val highlightedChunkIndex: Int? = null,
    val ttsRate: Float = 1f,
    val ttsStatus: TtsStatus = TtsStatus.INITIALIZING,
    val lastGrade: StudyGrade? = null,
    val autoSpeak: Boolean = true,
    val todayCount: Int = 0
) {
    val current: WordWithState? get() = cards.getOrNull(index)
    val progress: Float get() = if (cards.isEmpty()) 0f else (index + 1f) / cards.size
    val examples: List<ExampleSentence> get() = current?.let { ExampleCodec.decode(it.example) } ?: emptyList()
}

class StudyViewModel(
    private val bookId: Long,
    private val studyRepository: StudyRepository,
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository,
    private val tts: TtsSpeaker
) : ViewModel() {

    private val _state = MutableStateFlow(StudyState())
    val state: StateFlow<StudyState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val units = withContext(Dispatchers.IO) {
                bookRepository.units(bookId).map { it.unit }
            }
            _state.value = _state.value.copy(units = units)
        }
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                _state.value = _state.value.copy(
                    ttsRate = settings.ttsRate,
                    autoSpeak = settings.autoSpeak
                )
            }
        }
        viewModelScope.launch {
            tts.status.collect { status ->
                val wasReady = _state.value.ttsStatus == TtsStatus.READY
                _state.value = _state.value.copy(ttsStatus = status)
                // 语音引擎首次就绪时补播当前词：首次进入页面时 TTS 初始化通常比取词慢。
                if (!wasReady && status == TtsStatus.READY && _state.value.autoSpeak) speakWord()
            }
        }
        viewModelScope.launch {
            val todayKey = StatsCalculator.dayKey(System.currentTimeMillis())
            studyRepository.observeDaily().collect { list ->
                val count = list.firstOrNull { it.dayKey == todayKey }?.reviewedCount ?: 0
                _state.value = _state.value.copy(todayCount = count)
            }
        }
        load()
    }

    /** 默认按词表顺序；打开「只看待学」后改用每日新词/到期词批次。 */
    fun load(
        unit: String? = _state.value.selectedUnit,
        pendingOnly: Boolean = _state.value.pendingOnly
    ) {
        viewModelScope.launch {
            val settings = settingsRepository.settings.first()
            val cards = withContext(Dispatchers.IO) {
                if (pendingOnly) {
                    studyRepository.loadStudyBatch(
                        bookId,
                        settings.dailyNewTarget.coerceIn(5, 60),
                        dueFirst = true,
                        unit = unit
                    )
                } else {
                    studyRepository.orderedPool(bookId, unit = unit)
                }
            }
            _state.value = StudyState(
                loading = false,
                cards = cards,
                selectedUnit = unit,
                pendingOnly = pendingOnly,
                split = cards.firstOrNull()?.let { SyllableSplitter.split(it.term) },
                ttsRate = settings.ttsRate,
                ttsStatus = tts.status.value,
                autoSpeak = settings.autoSpeak,
                todayCount = _state.value.todayCount,
                units = _state.value.units
            )
            // 切到新单元/新批次时自动朗读第一个词（设置里可关）。
            if (settings.autoSpeak && cards.isNotEmpty()) speakWord()
        }
    }

    fun selectUnit(unit: String?) = load(unit = unit)

    fun togglePendingOnly() = load(pendingOnly = !_state.value.pendingOnly)

    private fun show(index: Int) {
        val state = _state.value
        val card = state.cards.getOrNull(index) ?: return
        _state.value = state.copy(
            index = index,
            split = SyllableSplitter.split(card.term),
            exampleVariant = 0,
            highlightedRange = null,
            highlightedChunkIndex = null,
            lastGrade = null
        )
        // 换词后自动朗读，省去每次手动点「朗读」。
        if (state.autoSpeak) speakWord()
    }

    fun next() {
        val state = _state.value
        if (state.cards.isEmpty()) return
        show((state.index + 1) % state.cards.size)
    }

    fun previous() {
        val state = _state.value
        if (state.cards.isEmpty()) return
        show((state.index - 1 + state.cards.size) % state.cards.size)
    }

    fun speakWord() {
        val state = _state.value
        state.current?.let { tts.speak(it.term, rate = state.ttsRate) }
    }

    /** 慢速朗读单词：在当前语速基础上放慢，便于听清每个音节。 */
    fun speakWordSlow() {
        val state = _state.value
        val slowRate = (state.ttsRate * SLOW_RATE_FACTOR).coerceIn(0.5f, 2f)
        state.current?.let { tts.speak(it.term, rate = slowRate) }
    }

    /**
     * 点音节块时朗读整词并稍放慢，同时高亮被点的音节。
     *
     * 系统 TTS 会把 re/ber/mem 这类非单词音节读成字母拼读，
     * 因此这里不读音节文本，而是读整词，用视觉高亮指出用户点的是哪一段。
     */
    fun speakChunk(chunk: SyllableChunk) {
        val state = _state.value
        val item = state.current ?: return
        tts.speak(item.term, rate = (state.ttsRate * 0.85f).coerceIn(0.5f, 2f))
        val example = currentExample()
        val range = if (example != null) {
            TargetFinder.mapChunkRange(example.en, item.term, chunk.start, chunk.end)
        } else {
            null
        }
        val chunkIndex = state.split?.chunks?.indexOfFirst {
            it.start == chunk.start && it.end == chunk.end
        }?.takeIf { it >= 0 }
        _state.value = state.copy(
            highlightedRange = range,
            highlightedChunkIndex = chunkIndex
        )
    }

    fun speakExample(text: String) {
        tts.speak(text, rate = _state.value.ttsRate)
    }

    /** 慢速朗读例句：在当前语速基础上放慢。 */
    fun speakExampleSlow(text: String) {
        val slowRate = (_state.value.ttsRate * SLOW_RATE_FACTOR).coerceIn(0.5f, 2f)
        tts.speak(text, rate = slowRate)
    }

    fun refreshTts() = tts.refresh()

    fun openTtsSettings() = tts.openTtsSettings()

    fun cycleExample() {
        val state = _state.value
        if (state.examples.size <= 1) return
        _state.value = state.copy(
            exampleVariant = (state.exampleVariant + 1) % state.examples.size,
            highlightedRange = null,
            highlightedChunkIndex = null
        )
    }

    fun toggleStar() {
        val state = _state.value
        val current = state.current ?: return
        val newValue = !current.isStarred
        _state.value = state.copy(
            cards = state.cards.map {
                if (it.id == current.id) it.copy(isStarred = newValue) else it
            }
        )
        viewModelScope.launch { studyRepository.toggleStar(current.id) }
    }

    /** 三档反馈只记录掌握程度，不自动切词——上下切换完全由底部按钮控制。 */
    fun mark(grade: StudyGrade) {
        val state = _state.value
        val current = state.current ?: return
        _state.value = state.copy(lastGrade = grade)
        viewModelScope.launch {
            withContext(Dispatchers.IO) { studyRepository.markStudy(current.id, grade) }
            delay(1200)
            if (_state.value.lastGrade == grade) {
                _state.value = _state.value.copy(lastGrade = null)
            }
        }
    }

    private fun currentExample(): ExampleSentence? {
        val state = _state.value
        val examples = state.examples
        return examples.getOrNull(state.exampleVariant.coerceAtMost(maxOf(examples.size - 1, 0)))
    }

    companion object {
        /** 慢速朗读相对当前语速的倍率。 */
        private const val SLOW_RATE_FACTOR = 0.6f
    }
}

@Composable
fun StudyScreen(bookId: Long, onBack: () -> Unit) {
    val viewModel = rememberViewModel<StudyViewModel>(key = "study-$bookId") {
        StudyViewModel(
            bookId,
            it.studyRepository,
            it.bookRepository,
            it.settingsRepository,
            it.ttsSpeaker
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    val awaitingTtsSettings = remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    // 从系统语音设置回来时重新扫描引擎，缺语音包的提示会自动刷新。
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingTtsSettings.value) {
                awaitingTtsSettings.value = false
                viewModel.refreshTts()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "背单词",
            onBack = onBack,
            trailing = {
                TextButton(onClick = viewModel::speakWord) {
                    Text("朗读", style = MaterialTheme.typography.titleSmall)
                }
            }
        )

        // 单元列表横向滚动；「只看待学」固定在右侧，不用翻完整排单元才能点到。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SelectChip(text = "整册", selected = state.selectedUnit == null) {
                    viewModel.selectUnit(null)
                }
                state.units.forEach { unit ->
                    SelectChip(text = unit, selected = state.selectedUnit == unit) {
                        viewModel.selectUnit(unit)
                    }
                }
            }
            SelectChip(text = "只看待学", selected = state.pendingOnly) {
                viewModel.togglePendingOnly()
            }
        }
        Spacer(Modifier.size(8.dp))

        when {
            state.loading -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) { Text("加载中…") }

            state.cards.isEmpty() -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    title = if (state.pendingOnly) "这一组学完了" else "没有可学的词",
                    message = if (state.pendingOnly) {
                        "待学词已经过完一遍。可以切回整册按词表顺序继续，或去复习页重练。"
                    } else {
                        "这个词书里还没有词条，先去导入或内置词库。"
                    },
                    actionLabel = "重新取词",
                    onAction = { viewModel.load() }
                )
            }

            else -> {
                val current = state.current
                val split = state.split
                if (current == null || split == null) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) { EmptyState(title = "没有可学的词", message = "这个词书里还没有词条。") }
                } else {
                    StudyCardArea(
                        modifier = Modifier.weight(1f),
                        state = state,
                        current = current,
                        split = split,
                        onSpeakWord = viewModel::speakWord,
                        onSpeakWordSlow = viewModel::speakWordSlow,
                        onSpeakChunk = viewModel::speakChunk,
                        onSpeakExample = viewModel::speakExample,
                        onSpeakExampleSlow = viewModel::speakExampleSlow,
                        onToggleStar = viewModel::toggleStar,
                        onCycleExample = viewModel::cycleExample,
                        onMark = viewModel::mark,
                        onPrevious = viewModel::previous,
                        onNext = viewModel::next,
                        onOpenTtsSettings = {
                            awaitingTtsSettings.value = true
                            viewModel.openTtsSettings()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudyCardArea(
    modifier: Modifier = Modifier,
    state: StudyState,
    current: WordWithState,
    split: SplitResult,
    onSpeakWord: () -> Unit,
    onSpeakWordSlow: () -> Unit,
    onSpeakChunk: (SyllableChunk) -> Unit,
    onSpeakExample: (String) -> Unit,
    onSpeakExampleSlow: (String) -> Unit,
    onToggleStar: () -> Unit,
    onCycleExample: () -> Unit,
    onMark: (StudyGrade) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenTtsSettings: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudyProgressBlock(state = state, onOpenTtsSettings = onOpenTtsSettings)

        // 单词卡：单词居中展示，底部左右分别放「上一个 / 下一个」，贴近拇指操作区。
        Card(
            modifier = Modifier
                .weight(1.12f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SyllableHeadline(
                    word = split.word,
                    chunks = split.chunks,
                    fallback = split.fallback,
                    phonetic = current.phonetic,
                    isStarred = current.isStarred,
                    onSpeak = onSpeakWord,
                    onSpeakSlow = onSpeakWordSlow,
                    onChunkSpeak = onSpeakChunk,
                    onToggleStar = onToggleStar,
                    compact = true,
                    highlightedChunkIndex = state.highlightedChunkIndex,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPrevious,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("上一个", style = MaterialTheme.typography.labelLarge)
                    }
                    Button(
                        onClick = onNext,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("下一个", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.size(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 中文释义放在例句上方：先看词义，再看例句巩固用法。
        CompactStudyCard(
            title = "中文释义",
            modifier = Modifier
                .weight(0.56f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = current.meaning.ifBlank { "暂无释义" },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 20.sp,
                        lineHeight = 27.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val examples = state.examples
        val example = examples.getOrNull(state.exampleVariant.coerceAtMost(maxOf(examples.size - 1, 0)))
        // 例句卡：标题与朗读/换句同一行，正文更大并在剩余空间内垂直居中。
        Card(
            modifier = Modifier
                .weight(1.0f)
                .fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "例句",
                        style = MaterialTheme.typography.labelLarge,
                        color = SemanticColors.muted
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (example != null && example.en.isNotBlank()) {
                            TextButton(
                                onClick = { onSpeakExample(example.en) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("朗读", style = MaterialTheme.typography.labelLarge) }
                            TextButton(
                                onClick = { onSpeakExampleSlow(example.en) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("慢速", style = MaterialTheme.typography.labelLarge) }
                        }
                        if (examples.size > 1) {
                            TextButton(
                                onClick = onCycleExample,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) { Text("换一句", style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.Center
                ) {
                    if (example != null && example.en.isNotBlank()) {
                        ExampleText(
                            sentence = example.en,
                            term = current.term,
                            highlight = state.highlightedRange,
                            maxLines = 2
                        )
                        if (example.zh.isNotBlank()) {
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = example.zh,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp
                                ),
                                color = SemanticColors.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "这一词暂无例句，可直接看释义记忆。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SemanticColors.muted
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val gradePadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp)
            val gradeStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
            OutlinedButton(
                onClick = { onMark(StudyGrade.FORGOT) },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, SemanticColors.wrong.copy(alpha = 0.45f)),
                contentPadding = gradePadding
            ) {
                Text("不认识", style = gradeStyle, color = SemanticColors.wrong)
            }
            OutlinedButton(
                onClick = { onMark(StudyGrade.FUZZY) },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, SemanticColors.star.copy(alpha = 0.5f)),
                contentPadding = gradePadding
            ) {
                Text("模糊", style = gradeStyle, color = SemanticColors.star)
            }
            Button(
                onClick = { onMark(StudyGrade.KNOWN) },
                modifier = Modifier.weight(1f),
                contentPadding = gradePadding
            ) {
                Text("认识", style = gradeStyle)
            }
        }
    }
}

@Composable
private fun StudyProgressBlock(state: StudyState, onOpenTtsSettings: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        ThinProgressBar(ratio = state.progress)
        Spacer(Modifier.size(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val metaStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp)
            Text(
                text = "${state.index + 1} / ${state.cards.size}",
                style = metaStyle,
                color = SemanticColors.muted
            )
            val feedback = when (state.lastGrade) {
                StudyGrade.KNOWN -> "已记录：认识"
                StudyGrade.FUZZY -> "已记录：模糊"
                StudyGrade.FORGOT -> "已记录：不认识"
                null -> null
            }
            when {
                feedback != null -> Text(
                    text = feedback,
                    style = metaStyle,
                    color = when (state.lastGrade) {
                        StudyGrade.KNOWN -> SemanticColors.correct
                        StudyGrade.FUZZY -> SemanticColors.star
                        else -> SemanticColors.wrong
                    }
                )

                state.ttsStatus == TtsStatus.MISSING_VOICE || state.ttsStatus == TtsStatus.FAILED -> Text(
                    text = "缺少英语语音包 · 点此设置",
                    style = metaStyle,
                    color = SemanticColors.wrong,
                    modifier = Modifier.clickable(onClick = onOpenTtsSettings)
                )

                state.todayCount > 0 -> Text(
                    text = "今日已学 ${state.todayCount} 次",
                    style = metaStyle,
                    color = SemanticColors.muted
                )
            }
        }
    }
}

@Composable
private fun CompactStudyCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = SemanticColors.muted
            )
            content()
        }
    }
}

/** 例句中目标词加粗；点了音节块时改为高亮对应片段。 */
@Composable
private fun ExampleText(
    sentence: String,
    term: String,
    highlight: IntRange?,
    maxLines: Int = 2
) {
    val range = highlight ?: TargetFinder.findTargetRange(sentence, term)
    val text = buildAnnotatedString {
        if (range == null || range.first !in sentence.indices || range.last !in sentence.indices) {
            append(sentence)
        } else {
            append(sentence.substring(0, range.first))
            withStyle(
                SpanStyle(
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            ) {
                append(sentence.substring(range))
            }
            append(sentence.substring(range.last + 1))
        }
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 25.sp),
        fontFamily = FontFamily.Serif,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}
