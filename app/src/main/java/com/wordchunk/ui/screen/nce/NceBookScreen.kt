package com.wordchunk.ui.screen.nce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.nce.NceBook
import com.wordchunk.core.nce.NceUnit
import com.wordchunk.data.repo.NceProgressRepository
import com.wordchunk.data.repo.NceRepository
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.TagChip
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NceBookState(
    val loading: Boolean = true,
    val book: NceBook? = null,
    val doneUnits: Set<String> = emptySet(),
    val scores: Map<String, Int> = emptyMap(),
    val nextUnitIndex: Int? = null
)

class NceBookViewModel(
    private val bookId: String,
    private val nceRepository: NceRepository,
    private val progressRepository: NceProgressRepository
) : ViewModel() {

    private val _state = MutableStateFlow(NceBookState())
    val state: StateFlow<NceBookState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val book = withContext(Dispatchers.IO) { nceRepository.book(bookId) }
            progressRepository.progress.collect { progress ->
                val units = book?.units.orEmpty()
                _state.value = NceBookState(
                    loading = false,
                    book = book,
                    doneUnits = progress.doneUnits,
                    scores = progress.scores,
                    nextUnitIndex = units.firstOrNull { it.id !in progress.doneUnits }?.index
                )
            }
        }
    }
}

@Composable
fun NceBookScreen(
    bookId: String,
    onBack: () -> Unit,
    onOpenLesson: (String, Int) -> Unit
) {
    val viewModel = rememberViewModel<NceBookViewModel>(key = "nce-book-$bookId") {
        NceBookViewModel(bookId, it.nceRepository, it.nceProgressRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val book = state.book

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = book?.meta?.title ?: "新概念英语",
            subtitle = book?.let { "${it.meta.englishTitle} · ${it.meta.chineseTitle}" },
            onBack = onBack
        )

        when {
            state.loading || book == null -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 96.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }

            else -> {
                val doneCount = book.units.count { it.id in state.doneUnits }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "header") {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "共 ${book.units.size} 课",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "已完成 $doneCount 课",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SemanticColors.muted
                                    )
                                }
                                Spacer(Modifier.size(10.dp))
                                ThinProgressBar(
                                    ratio = if (book.units.isEmpty()) 0f else doneCount.toFloat() / book.units.size
                                )
                                Spacer(Modifier.size(10.dp))
                                Text(
                                    text = "点开一课可按「单词表 → 课文点读 → 练习」学习，顺序与参考站点一致。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SemanticColors.muted
                                )
                            }
                        }
                    }

                    items(book.units, key = { it.id }) { unit ->
                        NceUnitCard(
                            unit = unit,
                            done = unit.id in state.doneUnits,
                            score = state.scores[unit.id],
                            isNext = unit.index == state.nextUnitIndex,
                            onClick = { onOpenLesson(bookId, unit.index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NceUnitCard(
    unit: NceUnit,
    done: Boolean,
    score: Int?,
    isNext: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(
            1.dp,
            if (isNext) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TagChip(text = unit.label, color = MaterialTheme.colorScheme.primary)
                    if (done) {
                        TagChip(text = "已完成", color = SemanticColors.correct)
                    }
                    if (isNext) {
                        TagChip(text = "继续", color = SemanticColors.star)
                    }
                }
                Spacer(Modifier.size(6.dp))
                Text(
                    text = unit.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(2.dp))
                Text(
                    text = buildString {
                        append("${unit.sentences.size} 句课文 · ${unit.words.size} 个单词")
                        if (score != null && score > 0) append(" · 练习最高 $score 分")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.size(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = SemanticColors.muted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
