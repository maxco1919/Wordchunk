package com.wordchunk.ui.screen.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.repo.BuiltInLibrarySeeder
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.StatPill
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import androidx.lifecycle.ViewModel

data class HomeState(
    val loading: Boolean = true,
    val hasBooks: Boolean = false,
    val bookId: Long = 0L,
    val bookName: String = "",
    val total: Int = 0,
    val studied: Int = 0,
    val due: Int = 0,
    val wrong: Int = 0,
    val starred: Int = 0,
    val dailyTarget: Int = 20
) {
    val progressRatio: Float
        get() = if (total <= 0) 0f else studied.toFloat() / total.toFloat()
}

class HomeViewModel(
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository,
    private val seeder: BuiltInLibrarySeeder
) : ViewModel() {

    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            seeder.seedIfEmpty()
            seeder.upgradeExamplesIfNeeded()
        }

        viewModelScope.launch {
            combine(
                bookRepository.observeBooks(),
                bookRepository.observeProgress(),
                settingsRepository.settings
            ) { books, progress, settings ->
                val current = books.firstOrNull { it.id == settings.currentBookId } ?: books.firstOrNull()
                val bookProgress = current?.let { progress[it.id] }
                HomeState(
                    loading = false,
                    hasBooks = books.isNotEmpty(),
                    bookId = current?.id ?: 0L,
                    bookName = current?.name.orEmpty(),
                    total = bookProgress?.total ?: 0,
                    studied = bookProgress?.studied ?: 0,
                    due = bookProgress?.due ?: 0,
                    wrong = bookProgress?.wrong ?: 0,
                    starred = bookProgress?.starred ?: 0,
                    dailyTarget = settings.dailyNewTarget
                )
            }.collect { _state.value = it }
        }
    }
}

@Composable
fun HomeScreen(
    onOpenLibrary: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStudy: (Long) -> Unit,
    onOpenDictation: (Long) -> Unit,
    onOpenReview: (Long) -> Unit
) {
    val viewModel = rememberViewModel<HomeViewModel> {
        HomeViewModel(it.bookRepository, it.settingsRepository, it.builtInSeeder)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "词块",
            trailing = {
                TextButton(onClick = onOpenSettings) { Text("设置") }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!state.hasBooks && !state.loading) {
                EmptyState(
                    title = "还没有词库",
                    message = "导入一个 CSV 或 TXT 词表就能开始。文件里只要包含「单词」和「释义」两列即可。",
                    actionLabel = "导入词库",
                    onAction = onOpenImport
                )
            } else {
                SectionCard(title = "当前词书") {
                    Text(text = state.bookName, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.size(10.dp))
                    ThinProgressBar(ratio = state.progressRatio)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        text = "已学 ${state.studied} / ${state.total} 词 · 每次新词上限 ${state.dailyTarget}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SemanticColors.muted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatPill("待复习", state.due.toString(), Modifier.weight(1f))
                    StatPill("错词", state.wrong.toString(), Modifier.weight(1f), SemanticColors.wrong)
                    StatPill("难词", state.starred.toString(), Modifier.weight(1f), SemanticColors.star)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        title = "背单词",
                        subtitle = "音节切分 + 例句 · 一屏学习",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenStudy(state.bookId) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ActionCard(
                        title = "听写测试",
                        subtitle = "听音拼写判定",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenDictation(state.bookId) }
                    )
                    ActionCard(
                        title = "复习",
                        subtitle = "难词 · 错词",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenReview(state.bookId) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenLibrary) { Text("词库管理") }
                    TextButton(onClick = onOpenImport) { Text("导入词库") }
                }
            }

            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun ActionCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.size(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}
