package com.wordchunk.ui.screen.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.audio.TtsSpeaker
import com.wordchunk.core.settings.SettingsRepository
import com.wordchunk.data.db.entity.WordEntity
import com.wordchunk.data.repo.WordBookRepository
import com.wordchunk.ui.components.EmptyState
import com.wordchunk.ui.components.SelectChip
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.components.StatPill
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BookDetailViewModel(
    private val bookId: Long,
    private val bookRepository: WordBookRepository,
    private val settingsRepository: SettingsRepository,
    private val tts: TtsSpeaker
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selectedUnit = MutableStateFlow<String?>(null)

    private val allWords: StateFlow<List<WordEntity>> =
        bookRepository.observeWords(bookId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 单元清单直接从已加载的词条推导，顺序即词书内首次出现顺序。 */
    val units: StateFlow<List<String>> = allWords
        .map { list -> list.mapNotNull { it.unit }.distinct() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val words: StateFlow<List<WordEntity>> = combine(allWords, query, selectedUnit) { list, q, unit ->
        list.filter { word ->
            (unit == null || word.unit == unit) &&
                (q.isBlank() || word.term.contains(q, ignoreCase = true) ||
                    word.meaning.contains(q, ignoreCase = true))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectUnit(unit: String?) {
        selectedUnit.value = unit
    }

    private val _bookName = MutableStateFlow("")
    val bookName: StateFlow<String> = _bookName.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            _bookName.value = bookRepository.findBook(bookId)?.name.orEmpty()
        }
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun speak(term: String) = tts.speak(term)

    fun setAsCurrent() {
        viewModelScope.launch {
            settingsRepository.setCurrentBook(bookId)
            _message.value = "已设为当前词书"
        }
    }

    /** 删除整本词书；完成后由界面返回词库列表。 */
    fun deleteBook(onDeleted: () -> Unit) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { bookRepository.deleteBook(bookId) }
            onDeleted()
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}

@Composable
fun BookDetailScreen(bookId: Long, onBack: () -> Unit) {
    val viewModel = rememberViewModel<BookDetailViewModel>(key = "book-$bookId") {
        BookDetailViewModel(bookId, it.bookRepository, it.settingsRepository, it.ttsSpeaker)
    }
    val words by viewModel.words.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    val name by viewModel.bookName.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val queryState = androidx.compose.runtime.remember { mutableStateOf("") }
    val selectedUnit = androidx.compose.runtime.remember { mutableStateOf<String?>(null) }
    var pendingDelete by androidx.compose.runtime.remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(title = name.ifEmpty { "词库详情" }, onBack = onBack)

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = queryState.value,
                onValueChange = {
                    queryState.value = it
                    viewModel.onQueryChange(it)
                },
                label = { Text("搜索单词或释义") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.size(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatPill("词条数", words.size.toString())
                Button(onClick = { viewModel.setAsCurrent() }) { Text("设为当前词书") }
                TextButton(onClick = { pendingDelete = true }) {
                    Text("删除词库", color = SemanticColors.wrong)
                }
            }
            if (message != null) {
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.correct,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clickable { viewModel.consumeMessage() }
                )
            }
            Spacer(Modifier.size(8.dp))

            if (units.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SelectChip(
                        text = "全部 ${units.size} 单元",
                        selected = selectedUnit.value == null
                    ) {
                        selectedUnit.value = null
                        viewModel.selectUnit(null)
                    }
                    units.forEach { unit ->
                        SelectChip(text = unit, selected = selectedUnit.value == unit) {
                            selectedUnit.value = unit
                            viewModel.selectUnit(unit)
                        }
                    }
                }
                Spacer(Modifier.size(8.dp))
            }
        }

        if (words.isEmpty()) {
            EmptyState(title = "没有匹配的词条", message = "换个关键词，或回到词库导入更多词表。")
        } else {
            val detailItems = androidx.compose.runtime.remember(words) {
                buildDetailItems(words)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    items = detailItems,
                    key = { item ->
                        when (item) {
                            is DetailItem.Header -> "header-" + item.title
                            is DetailItem.Entry -> item.word.id
                        }
                    }
                ) { item ->
                    when (item) {
                        is DetailItem.Header -> Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp)
                        )

                        is DetailItem.Entry -> {
                            val word = item.word
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = word.term,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (!word.phonetic.isNullOrBlank()) {
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                text = word.phonetic.orEmpty(),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SemanticColors.muted
                                            )
                                        }
                                    }
                                    Text(
                                        text = word.meaning,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SemanticColors.muted
                                    )
                                }
                                TextButton(onClick = { viewModel.speak(word.term) }) { Text("读") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pendingDelete) {
        AlertDialog(
            onDismissRequest = { pendingDelete = false },
            title = { Text("删除词库？") },
            text = { Text("「$name」及其全部词条、学习记录会一起删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = false
                    viewModel.deleteBook(onDeleted = onBack)
                }) { Text("删除", color = SemanticColors.wrong) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = false }) { Text("取消") }
            }
        )
    }
}

private sealed interface DetailItem {
    data class Header(val title: String) : DetailItem
    data class Entry(val word: WordEntity) : DetailItem
}

/** 有单元信息时按单元插标题；没有单元（自建词库）时保持平铺。 */
private fun buildDetailItems(words: List<WordEntity>): List<DetailItem> {
    val hasUnit = words.any { !it.unit.isNullOrBlank() }
    if (!hasUnit) return words.map { DetailItem.Entry(it) }

    val out = ArrayList<DetailItem>(words.size + 8)
    var current: String? = null
    words.forEach { word ->
        val unit = word.unit
        if (!unit.isNullOrBlank() && unit != current) {
            out.add(DetailItem.Header(unit))
            current = unit
        }
        out.add(DetailItem.Entry(word))
    }
    return out
}
