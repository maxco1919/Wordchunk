package com.wordchunk.ui.screen.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.review.StudyGrade
import com.wordchunk.data.model.WordWithState
import com.wordchunk.data.repo.StudyRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ReviewBucket(val label: String) {
    DUE("待复习"),
    WRONG("错词"),
    STARRED("难词")
}

data class ReviewState(
    val loading: Boolean = true,
    val bucket: ReviewBucket = ReviewBucket.DUE,
    val due: List<WordWithState> = emptyList(),
    val wrong: List<WordWithState> = emptyList(),
    val starred: List<WordWithState> = emptyList(),
    val practicing: Boolean = false,
    val queue: List<WordWithState> = emptyList(),
    val index: Int = 0,
    val revealed: Boolean = false
) {
    val items: List<WordWithState>
        get() = when (bucket) {
            ReviewBucket.DUE -> due
            ReviewBucket.WRONG -> wrong
            ReviewBucket.STARRED -> starred
        }

    val practiceCard: WordWithState? get() = queue.getOrNull(index)
    val practiceFinished: Boolean get() = practicing && index >= queue.size
}

class ReviewViewModel(
    private val bookId: Long,
    private val studyRepository: StudyRepository,
    private val tts: TtsSpeaker
) : ViewModel() {

    private val _state = MutableStateFlow(ReviewState())
    val state: StateFlow<ReviewState> = _state.asStateFlow()

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch {
            val (due, wrong, starred) = withContext(Dispatchers.IO) {
                Triple(
                    studyRepository.dueWords(bookId),
                    studyRepository.wrongWords(bookId),
                    studyRepository.starredWords(bookId)
                )
            }
            _state.value = _state.value.copy(
                loading = false,
                due = due,
                wrong = wrong,
                starred = starred
            )
        }
    }

    fun select(bucket: ReviewBucket) {
        _state.value = _state.value.copy(bucket = bucket, practicing = false)
    }

    fun startPractice() {
        val items = _state.value.items
        if (items.isEmpty()) return
        _state.value = _state.value.copy(
            practicing = true,
            queue = items.shuffled(),
            index = 0,
            revealed = false
        )
    }

    fun stopPractice() {
        _state.value = _state.value.copy(practicing = false, queue = emptyList(), index = 0)
        reload()
    }

    fun reveal() {
        _state.value = _state.value.copy(revealed = true)
    }

    fun speak() {
        val card = _state.value.queue.getOrNull(_state.value.index)
            ?: _state.value.items.firstOrNull()
        card?.let { tts.speak(it.term) }
    }

    fun speakWord(term: String) = tts.speak(term)

    fun mark(grade: StudyGrade) {
        val s = _state.value
        val card = s.queue.getOrNull(s.index) ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { studyRepository.markStudy(card.id, grade) }
            _state.value = _state.value.copy(
                index = _state.value.index + 1,
                revealed = false
            )
            if (_state.value.index >= _state.value.queue.size) {
                reload()
            }
        }
    }
}

@Composable
fun ReviewScreen(bookId: Long, onBack: () -> Unit) {
    val viewModel = rememberViewModel<ReviewViewModel>(key = "review-$bookId") {
        ReviewViewModel(bookId, it.studyRepository, it.ttsSpeaker)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(title = "复习", onBack = onBack)

        if (state.practicing) {
            PracticeArea(state = state, viewModel = viewModel)
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReviewBucket.entries.forEach { bucket ->
                    val count = when (bucket) {
                        ReviewBucket.DUE -> state.due.size
                        ReviewBucket.WRONG -> state.wrong.size
                        ReviewBucket.STARRED -> state.starred.size
                    }
                    Text(
                        text = "${bucket.label} $count",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.bucket == bucket) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .background(
                                if (state.bucket == bucket) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { viewModel.select(bucket) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.size(10.dp))

            if (state.items.isEmpty()) {
                EmptyState(
                    title = "这一栏是空的",
                    message = when (state.bucket) {
                        ReviewBucket.DUE -> "当前没有到期的词。答对的词会按 1/2/4/7/15/30 天排期回来，标「模糊」的词会在 6 小时到 1 天内回访。"
                        ReviewBucket.WRONG -> "还没有错词。听写写错或在卡片上点「不认识」的词会进来。"
                        ReviewBucket.STARRED -> "还没有标星的难词。学习时点「☆ 标为难词」即可加入。"
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(onClick = viewModel::startPractice) {
                        Text("重练这 ${state.items.size} 个词")
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.items, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                            if (item.wrongCount > 0) {
                                Text(
                                    text = "错 ${item.wrongCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SemanticColors.wrong
                                )
                            }
                            TextButton(onClick = { viewModel.speakWord(item.term) }) { Text("读") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PracticeArea(state: ReviewState, viewModel: ReviewViewModel) {
    val card = state.practiceCard
    if (card == null) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("这一轮练完了", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.size(12.dp))
            Button(onClick = viewModel::stopPractice) { Text("返回列表") }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "${state.index + 1} / ${state.queue.size}",
            style = MaterialTheme.typography.labelSmall,
            color = SemanticColors.muted
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { viewModel.reveal() },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = card.term,
                    style = MaterialTheme.typography.displayLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.size(8.dp))
                TextButton(onClick = { viewModel.speakWord(card.term) }) { Text("朗读") }
                Spacer(Modifier.size(8.dp))
                if (state.revealed) {
                    Text(
                        text = card.meaning,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text("点一下看释义", color = SemanticColors.muted)
                }
            }
        }

        if (!state.revealed) {
            Button(onClick = viewModel::reveal, modifier = Modifier.fillMaxWidth()) {
                Text("显示释义")
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val compactPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                OutlinedButton(
                    onClick = { viewModel.mark(StudyGrade.FORGOT) },
                    modifier = Modifier.weight(1f),
                    contentPadding = compactPadding
                ) { Text("不认识", color = SemanticColors.wrong) }
                OutlinedButton(
                    onClick = { viewModel.mark(StudyGrade.FUZZY) },
                    modifier = Modifier.weight(1f),
                    contentPadding = compactPadding
                ) { Text("模糊", color = SemanticColors.star) }
                Button(
                    onClick = { viewModel.mark(StudyGrade.KNOWN) },
                    modifier = Modifier.weight(1f),
                    contentPadding = compactPadding
                ) { Text("认识") }
            }
        }

        TextButton(onClick = viewModel::stopPractice) { Text("结束这轮") }
    }
}
