package com.wordchunk.ui.screen.nce

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.nce.NceBookMeta
import com.wordchunk.data.repo.NceProgressRepository
import com.wordchunk.data.repo.NceRepository
import com.wordchunk.ui.components.ModuleSwitcher
import com.wordchunk.ui.components.SettingsPill
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NceBookCardState(
    val meta: NceBookMeta,
    val doneCount: Int,
    val totalCount: Int
)

data class NceContinueState(
    val bookId: String,
    val unitIndex: Int,
    val label: String,
    val title: String,
    val bookTitle: String
)

data class NceHomeState(
    val loading: Boolean = true,
    val books: List<NceBookCardState> = emptyList(),
    val continueLesson: NceContinueState? = null,
    val totalDone: Int = 0,
    val totalUnits: Int = 0
) {
    val totalRatio: Float
        get() = if (totalUnits <= 0) 0f else totalDone.toFloat() / totalUnits.toFloat()
}

class NceHomeViewModel(
    private val nceRepository: NceRepository,
    private val progressRepository: NceProgressRepository
) : ViewModel() {

    private val _state = MutableStateFlow(NceHomeState())
    val state: StateFlow<NceHomeState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val catalog = withContext(Dispatchers.IO) { nceRepository.catalog() }
            progressRepository.progress.collect { progress ->
                val books = withContext(Dispatchers.IO) {
                    catalog.map { meta ->
                        val book = nceRepository.book(meta.id)
                        val units = book?.units.orEmpty()
                        NceBookCardState(
                            meta = meta,
                            doneCount = units.count { it.id in progress.doneUnits },
                            totalCount = units.size
                        )
                    }
                }
                val continueLesson = progress.lastUnitId?.let { unitId ->
                    withContext(Dispatchers.IO) { nceRepository.unitById(unitId) }?.let { unit ->
                        NceContinueState(
                            bookId = unit.bookId,
                            unitIndex = unit.index,
                            label = unit.label,
                            title = unit.title,
                            bookTitle = catalog.firstOrNull { it.id == unit.bookId }?.title.orEmpty()
                        )
                    }
                }
                _state.value = NceHomeState(
                    loading = false,
                    books = books,
                    continueLesson = continueLesson,
                    totalDone = books.sumOf { it.doneCount },
                    totalUnits = books.sumOf { it.totalCount }
                )
            }
        }
    }
}

@Composable
fun NceHomeScreen(
    onBackToWordChunk: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBook: (String) -> Unit,
    onOpenLesson: (String, Int) -> Unit
) {
    val viewModel = rememberViewModel<NceHomeViewModel> {
        NceHomeViewModel(it.nceRepository, it.nceProgressRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "新概念英语",
            subtitle = "分册课程 · 逐句点读 · 单词表 · 练习",
            trailing = { SettingsPill(onClick = onOpenSettings) }
        )

        ModuleSwitcher(
            selectedNce = true,
            onSelectWordChunk = onBackToWordChunk,
            onSelectNce = {}
        )

        Spacer(Modifier.size(12.dp))

        if (state.loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 96.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NceHeroCard(
                    state = state,
                    onOpenLesson = onOpenLesson
                )

                state.books.forEachIndexed { index, card ->
                    NceBookCard(
                        order = index + 1,
                        card = card,
                        onClick = { onOpenBook(card.meta.id) }
                    )
                }

                Text(
                    text = "英语朗读使用内置 Piper lessac-low 美音模型（sherpa-onnx 离线合成）",
                    style = MaterialTheme.typography.labelSmall,
                    color = SemanticColors.muted.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun NceHeroCard(
    state: NceHomeState,
    onOpenLesson: (String, Int) -> Unit
) {
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Text(
                text = "新概念英语 1–4 册",
                style = MaterialTheme.typography.titleLarge,
                color = onPrimary
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = "逐句点读 · 中英对照 · 单词表 · 课后练习",
                style = MaterialTheme.typography.bodySmall,
                color = onPrimary.copy(alpha = 0.78f)
            )
            Spacer(Modifier.size(12.dp))
            ThinProgressBar(ratio = state.totalRatio, tint = onPrimary)
            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "共 ${state.totalUnits} 课",
                    style = MaterialTheme.typography.labelSmall,
                    color = onPrimary.copy(alpha = 0.82f)
                )
                Text(
                    text = "已完成 ${state.totalDone} 课",
                    style = MaterialTheme.typography.labelSmall,
                    color = onPrimary.copy(alpha = 0.82f)
                )
            }

            val continueLesson = state.continueLesson
            if (continueLesson != null) {
                Spacer(Modifier.size(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(onPrimary.copy(alpha = 0.16f))
                        .clickable { onOpenLesson(continueLesson.bookId, continueLesson.unitIndex) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = onPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "继续学习",
                            style = MaterialTheme.typography.labelSmall,
                            color = onPrimary.copy(alpha = 0.75f)
                        )
                        Text(
                            text = "${continueLesson.bookTitle} · ${continueLesson.label}  ${continueLesson.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NceBookCard(
    order: Int,
    card: NceBookCardState,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.10f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = order.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = card.meta.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${card.meta.englishTitle} · ${card.meta.chineseTitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SemanticColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(8.dp))
                ThinProgressBar(
                    ratio = if (card.totalCount <= 0) 0f else card.doneCount.toFloat() / card.totalCount
                )
                Spacer(Modifier.size(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "共 ${card.totalCount} 课",
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticColors.muted
                    )
                    Text(
                        text = "已完成 ${card.doneCount} 课",
                        style = MaterialTheme.typography.labelSmall,
                        color = SemanticColors.muted
                    )
                }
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
