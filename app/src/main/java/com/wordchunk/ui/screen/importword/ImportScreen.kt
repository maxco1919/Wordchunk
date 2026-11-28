package com.wordchunk.ui.screen.importword

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wordchunk.core.importer.ColumnMapping
import com.wordchunk.core.importer.ParseOutcome
import com.wordchunk.core.importer.WordBankParser
import com.wordchunk.data.repo.ImportRepository
import com.wordchunk.data.repo.ImportSummary
import com.wordchunk.ui.components.SectionCard
import com.wordchunk.ui.components.SimpleTopBar
import com.wordchunk.ui.rememberViewModel
import com.wordchunk.ui.theme.SemanticColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportStage {
    data object Pick : ImportStage
    data class Review(
        val fileName: String,
        val outcome: ParseOutcome,
        val mapping: ColumnMapping,
        val bookName: String,
        val overwrite: Boolean
    ) : ImportStage

    data class Done(val summary: ImportSummary) : ImportStage
}

class ImportViewModel(
    private val context: Context,
    private val importRepository: ImportRepository
) : ViewModel() {

    private val _stage = MutableStateFlow<ImportStage>(ImportStage.Pick)
    val stage: StateFlow<ImportStage> = _stage.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun onFilePicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                val parsed = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取该文件")
                    val name = queryDisplayName(context, uri)
                    name to WordBankParser.parse(bytes, name)
                }
                val (name, outcome) = parsed
                if (outcome.rows.isEmpty()) {
                    _error.value = "文件里没有可解析的数据行，请检查是否为空或全是说明文字。"
                } else {
                    _stage.value = ImportStage.Review(
                        fileName = name,
                        outcome = outcome,
                        mapping = outcome.mapping,
                        bookName = name.substringBeforeLast('.', name),
                        overwrite = false
                    )
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "解析失败"
            } finally {
                _busy.value = false
            }
        }
    }

    fun updateBookName(name: String) {
        val current = _stage.value
        if (current is ImportStage.Review) {
            _stage.value = current.copy(bookName = name)
        }
    }

    fun updateMapping(mapping: ColumnMapping) {
        val current = _stage.value
        if (current is ImportStage.Review) {
            _stage.value = current.copy(mapping = mapping)
        }
    }

    fun toggleOverwrite(value: Boolean) {
        val current = _stage.value
        if (current is ImportStage.Review) {
            _stage.value = current.copy(overwrite = value)
        }
    }

    fun confirm() {
        val current = _stage.value as? ImportStage.Review ?: return
        viewModelScope.launch {
            _busy.value = true
            try {
                val summary = withContext(Dispatchers.IO) {
                    importRepository.importBook(
                        bookName = current.bookName,
                        fileName = current.fileName,
                        outcome = current.outcome,
                        mapping = current.mapping,
                        overwriteExisting = current.overwrite
                    )
                }
                _stage.value = ImportStage.Done(summary)
            } catch (e: Exception) {
                _error.value = e.message ?: "导入失败"
            } finally {
                _busy.value = false
            }
        }
    }

    fun reset() {
        _stage.value = ImportStage.Pick
    }

    fun clearError() {
        _error.value = null
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        var name = "imported.csv"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(index) ?: name
                }
            }
        }
        return name
    }
}

@Composable
fun ImportScreen(onBack: () -> Unit, onImported: (Long) -> Unit) {
    val viewModel = rememberViewModel<ImportViewModel> { ImportViewModel(it.context, it.importRepository) }
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        viewModel.onFilePicked(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SimpleTopBar(title = "导入词库", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (error != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SemanticColors.wrong.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                        .clickable { viewModel.clearError() }
                        .padding(12.dp)
                ) {
                    Text(
                        text = error.orEmpty(),
                        color = SemanticColors.wrong,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            when (val current = stage) {
                is ImportStage.Pick -> PickStep(
                    busy = busy,
                    onPick = { picker.launch(arrayOf("*/*")) }
                )

                is ImportStage.Review -> ReviewStep(
                    stage = current,
                    busy = busy,
                    onBookNameChange = viewModel::updateBookName,
                    onMappingChange = viewModel::updateMapping,
                    onOverwriteChange = viewModel::toggleOverwrite,
                    onConfirm = viewModel::confirm,
                    onRepick = { viewModel.reset() }
                )

                is ImportStage.Done -> DoneStep(
                    summary = current.summary,
                    onFinish = { onImported(current.summary.bookId) },
                    onAgain = { viewModel.reset() }
                )
            }

            Spacer(Modifier.size(24.dp))
        }
    }
}

@Composable
private fun PickStep(busy: Boolean, onPick: () -> Unit) {
    SectionCard(title = "支持的文件") {
        Text("CSV：逗号 / 分号 / 制表符分隔，首行可以是表头。")
        Text("TXT：每行「单词 释义」，用空格或制表符隔开，行首 # 视为注释。")
        Spacer(Modifier.size(8.dp))
        Text(
            text = "编码会自动识别 UTF-8 与 GBK；文件读取走系统文件选择器，应用不需要任何存储权限。",
            style = MaterialTheme.typography.bodyMedium,
            color = SemanticColors.muted
        )
        Spacer(Modifier.size(12.dp))
        Button(onClick = onPick, enabled = !busy) {
            Text(if (busy) "读取中…" else "选择文件")
        }
    }
}

@Composable
private fun ReviewStep(
    stage: ImportStage.Review,
    busy: Boolean,
    onBookNameChange: (String) -> Unit,
    onMappingChange: (ColumnMapping) -> Unit,
    onOverwriteChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onRepick: () -> Unit
) {
    val mapping = stage.mapping
    val columns = stage.outcome.columnCount

    SectionCard(title = "词库名称") {
        OutlinedTextField(
            value = stage.bookName,
            onValueChange = onBookNameChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = "文件 ${stage.fileName} · 编码 ${stage.outcome.charset} · 有效 ${stage.outcome.validCount} 行 / 跳过 ${stage.outcome.invalidCount} 行",
            style = MaterialTheme.typography.bodyMedium,
            color = SemanticColors.muted
        )
    }

    SectionCard(title = "列对应关系") {
        ColumnSelector(
            label = "单词（必填）",
            columns = columns,
            selected = mapping.term,
            allowNone = false,
            onSelect = { onMappingChange(mapping.copy(term = it ?: 0)) }
        )
        ColumnSelector(
            label = "释义（必填）",
            columns = columns,
            selected = mapping.meaning,
            allowNone = false,
            onSelect = { onMappingChange(mapping.copy(meaning = it ?: 1)) }
        )
        ColumnSelector(
            label = "音标（可选）",
            columns = columns,
            selected = mapping.phonetic,
            allowNone = true,
            onSelect = { onMappingChange(mapping.copy(phonetic = it)) }
        )
        ColumnSelector(
            label = "例句（可选）",
            columns = columns,
            selected = mapping.example,
            allowNone = true,
            onSelect = { onMappingChange(mapping.copy(example = it)) }
        )
        ColumnSelector(
            label = "单元（可选）",
            columns = columns,
            selected = mapping.unit,
            allowNone = true,
            onSelect = { onMappingChange(mapping.copy(unit = it)) }
        )
    }

    SectionCard(title = "预览（前 6 行）") {
        val preview = stage.outcome.rows.take(6)
        preview.forEach { row ->
            val mapped = if (row.valid) mapping.wordOf(row.cells) else null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = mapped?.term ?: "—",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = mapped?.meaning ?: (row.skipReason ?: "无法解析"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (mapped != null) SemanticColors.muted else SemanticColors.wrong,
                    modifier = Modifier.weight(1.4f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (preview.isEmpty()) {
            Text("没有可预览的行", color = SemanticColors.muted)
        }
    }

    SectionCard(title = "重复单词的处理") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("覆盖已有释义（关闭则跳过）", style = MaterialTheme.typography.bodyLarge)
            Switch(checked = stage.overwrite, onCheckedChange = onOverwriteChange)
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onConfirm, enabled = !busy) {
            Text(if (busy) "导入中…" else "开始导入")
        }
        TextButton(onClick = onRepick) { Text("换个文件") }
    }
}

@Composable
private fun DoneStep(summary: ImportSummary, onFinish: () -> Unit, onAgain: () -> Unit) {
    SectionCard(title = "导入结果") {
        Text("新增 ${summary.inserted} 词", style = MaterialTheme.typography.titleMedium)
        Text("已存在 ${summary.merged} 词（覆盖释义 ${summary.updated} 条）")
        Text("跳过 ${summary.skipped} 行")
        if (summary.skipReasons.isNotEmpty()) {
            Spacer(Modifier.size(8.dp))
            summary.skipReasons.forEach { reason ->
                Text(
                    text = "· $reason",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SemanticColors.wrong
                )
            }
        }
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onFinish) { Text("查看词库") }
            TextButton(onClick = onAgain) { Text("再导入一个") }
        }
    }
}

@Composable
private fun ColumnSelector(
    label: String,
    columns: Int,
    selected: Int?,
    allowNone: Boolean,
    onSelect: (Int?) -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = SemanticColors.muted)
        Spacer(Modifier.size(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (allowNone) {
                ColumnChip(text = "不使用", selected = selected == null) { onSelect(null) }
            }
            for (index in 0 until columns) {
                ColumnChip(
                    text = "第 ${index + 1} 列",
                    selected = selected == index
                ) { onSelect(index) }
            }
        }
    }
}

@Composable
private fun ColumnChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val background = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val color = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier
            .background(background, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}
