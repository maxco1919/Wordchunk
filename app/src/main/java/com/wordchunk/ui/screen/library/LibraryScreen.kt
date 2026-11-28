package com.wordchunk.ui.screen.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.data.repo.BuiltInLibrarySeeder
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.TagChip
import com.wordchunk.ui.components.ThinProgressBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryRow(
    val id: Long,
    val name: String,
    val total: Int,
    val studied: Int,
    val due: Int,
    val sourceName: String?
) {
    val ratio: Float get() = if (total <= 0) 0f else studied.toFloat() / total
}

class LibraryViewModel(
    private val bookRepository: WordBookRepository,
    private val seeder: BuiltInLibrarySeeder
) : ViewModel() {

    val rows: StateFlow<List<LibraryRow>> = combine(
        bookRepository.observeBooks(),
        bookRepository.observeProgress()
    ) { books, progress ->
        books.map { book ->
            val p = progress[book.id]
            LibraryRow(
                id = book.id,
                name = book.name,
                total = p?.total ?: 0,
                studied = p?.studied ?: 0,
                due = p?.due ?: 0,
                sourceName = book.sourceName
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _seeding = MutableStateFlow(false)
    val seeding: StateFlow<Boolean> = _seeding.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun delete(bookId: Long) {
        viewModelScope.launch { bookRepository.deleteBook(bookId) }
    }

    fun seedBuiltIn() {
        viewModelScope.launch {
            _seeding.value = true
            try {
                val added = withContext(Dispatchers.IO) { seeder.seedMissing() }
                _notice.value = if (added == 0) {
                    "内置词库已全部存在"
                } else {
                    "已导入 $added 册人教版词库"
                }
            } finally {
                _seeding.value = false
            }
        }
    }

    fun clearNotice() {
        _notice.value = null
    }
}

@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onOpenImport: () -> Unit
) {
    val viewModel = rememberViewModel<LibraryViewModel> {
        LibraryViewModel(it.bookRepository, it.builtInSeeder)
    }
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val seeding by viewModel.seeding.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    var pendingDelete by remember { mutableStateOf<LibraryRow?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "词库",
            onBack = onBack,
            trailing = { TextButton(onClick = onOpenImport) { Text("导入文件") } }
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            SectionCard(title = "内置词库") {
                Text(
                    text = "人教版初中英语五册（七上 / 七下 / 八上 / 八下 / 九年级），" +
                        "按教材单元切分，共 2263 词。已存在的册不会被重复导入。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.muted
                )
                Spacer(Modifier.size(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = viewModel::seedBuiltIn, enabled = !seeding) {
                        Text(if (seeding) "导入中…" else "导入人教版词库")
                    }
                    if (notice != null) {
                        Spacer(Modifier.size(10.dp))
                        Text(
                            text = notice.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SemanticColors.correct,
                            modifier = Modifier.clickable { viewModel.clearNotice() }
                        )
                    }
                }
            }
            Spacer(Modifier.size(10.dp))
        }

        if (rows.isEmpty()) {
            EmptyState(
                title = "暂无词库",
                message = "支持 CSV / TXT，含「单词」「释义」两列即可导入。",
                actionLabel = "去导入",
                onAction = onOpenImport
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(rows, key = { it.id }) { row ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenBook(row.id) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = row.name, style = MaterialTheme.typography.titleMedium)
                                if (row.due > 0) {
                                    TagChip("待复习 ${row.due}", SemanticColors.wrong)
                                }
                            }
                            Spacer(Modifier.size(10.dp))
                            ThinProgressBar(ratio = row.ratio)
                            Spacer(Modifier.size(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${row.studied} / ${row.total} 词",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SemanticColors.muted
                                )
                                Text(
                                    text = "删除",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SemanticColors.wrong,
                                    modifier = Modifier.clickable { pendingDelete = row }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除词库？") },
            text = { Text("「${target.name}」及其学习记录会一起删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(target.id)
                    pendingDelete = null
                }) { Text("删除", color = SemanticColors.wrong) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}
