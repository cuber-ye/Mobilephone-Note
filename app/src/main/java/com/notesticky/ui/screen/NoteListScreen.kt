package com.notesticky.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Start
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.notesticky.data.Note
import com.notesticky.ui.NoteViewModel
import com.notesticky.ui.ViewMode
import com.notesticky.ui.theme.NoteColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RenderBlock(val text: AnnotatedString, val isTodo: Boolean = false, val todoDone: Boolean = false)

private fun renderContent(raw: String): List<RenderBlock> {
    val blocks = mutableListOf<RenderBlock>()
    val lines = raw.split("\n")
    val todoRegex = Regex("^\\s*[-*] \\[( |x|X)\\]\\s+")

    fun lineToAnnotated(line: String): AnnotatedString = buildAnnotatedString {
        data class M(val start: Int, val end: Int, val styleFactory: () -> SpanStyle)
        val matches = mutableListOf<M>()
        Regex("\\*\\*(.+?)\\*\\*").findAll(line).forEach {
            matches.add(M(it.range.first, it.range.last + 1) { SpanStyle(fontWeight = FontWeight.Bold) })
        }
        Regex("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)").findAll(line).forEach {
            matches.add(M(it.range.first, it.range.last + 1) { SpanStyle(fontStyle = FontStyle.Italic) })
        }
        matches.sortBy { it.start }

        var cursor = 0
        for (m in matches) {
            if (m.start > cursor) append(line.substring(cursor, m.start))
            val inner = line.substring(m.start, m.end)
            val innerContent = if (inner.startsWith("**")) inner.drop(2).dropLast(2) else inner.drop(1).dropLast(1)
            withStyle(m.styleFactory()) { append(innerContent) }
            cursor = m.end
        }
        if (cursor < line.length) append(line.substring(cursor))
    }

    lines.forEach { line ->
        val todoMatch = todoRegex.find(line)
        if (todoMatch != null) {
            val done = todoMatch.groupValues[1].lowercase() == "x"
            val content = line.substring(todoMatch.range.last + 1)
            val prefix = if (done) "✅  " else "⬜  "
            val styled = buildAnnotatedString {
                append(prefix)
                if (done) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = androidx.compose.ui.graphics.Color.Gray)) {
                        append(lineToAnnotated(content))
                    }
                } else {
                    append(lineToAnnotated(content))
                }
            }
            blocks.add(RenderBlock(styled, isTodo = true, todoDone = done))
        } else {
            val bulletRegex = Regex("^[-*]\\s+")
            val remaining = bulletRegex.replace(line, "")
            val styled = buildAnnotatedString {
                if (bulletRegex.containsMatchIn(line)) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append("• ") }
                }
                append(lineToAnnotated(remaining))
            }
            blocks.add(RenderBlock(styled))
        }
    }
    return blocks
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteListScreen(
    viewModel: NoteViewModel,
    onStartFloating: () -> Unit
) {
    val notes by viewModel.notes.collectAsState()
    val viewMode by viewModel.viewMode.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val allTags by viewModel.allTags.collectAsState()
    val selectedTag by viewModel.selectedTag.collectAsState()

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf<Note?>(null) }
    var showEmptyTrashConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        when (viewMode) {
                            ViewMode.NORMAL -> "便签"
                            ViewMode.TRASH -> "回收站"
                        }
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary
                ),
                actions = {
                    if (viewMode == ViewMode.NORMAL) {
                        IconButton(onClick = onStartFloating) {
                            Icon(Icons.Default.Start, contentDescription = "启动悬浮窗")
                        }
                        IconButton(onClick = { viewModel.switchToTrash() }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "回收站")
                        }
                    } else {
                        IconButton(onClick = { viewModel.switchToNormal() }) {
                            Icon(Icons.Default.Restore, contentDescription = "返回")
                        }
                        IconButton(onClick = { showEmptyTrashConfirm = true }) {
                            Icon(Icons.Default.DeleteForever, contentDescription = "清空回收站")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (viewMode == ViewMode.NORMAL) {
                FloatingActionButton(onClick = { showCreateDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = "新建便签")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                placeholder = { Text("搜索便签...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            if (viewMode == ViewMode.NORMAL && allTags.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allTags.forEach { tag ->
                        FilterChip(
                            selected = selectedTag == tag,
                            onClick = { viewModel.setSelectedTag(tag) },
                            label = { Text("#$tag") }
                        )
                    }
                    if (selectedTag.isNotEmpty()) {
                        TextButton(onClick = { viewModel.setSelectedTag("") }) {
                            Text("清除筛选")
                        }
                    }
                }
            }

            if (notes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = when (viewMode) {
                                ViewMode.NORMAL -> if (searchQuery.isNotEmpty()) "没找到相关便签" else "还没有便签"
                                ViewMode.TRASH -> "回收站是空的"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = when (viewMode) {
                                ViewMode.NORMAL -> "点击右下角 + 新建第一个便签"
                                ViewMode.TRASH -> "删除的便签会出现在这里"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(items = notes, key = { it.id }) { note ->
                        NoteItem(
                            note = note,
                            isTrash = viewMode == ViewMode.TRASH,
                            onPinClick = { viewModel.togglePin(note) },
                            onEditClick = { editingNote = note },
                            onDeleteClick = { viewModel.deleteNote(note) },
                            onRestoreClick = { viewModel.restoreNote(note) },
                            onPermanentlyDeleteClick = { viewModel.permanentlyDelete(note) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        NoteEditDialog(
            initialContent = "",
            initialColor = 0,
            initialTags = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { content, colorIndex, tags ->
                viewModel.createNote(content, colorIndex, tags)
                showCreateDialog = false
            }
        )
    }

    editingNote?.let { note ->
        NoteEditDialog(
            initialContent = note.content,
            initialColor = note.colorIndex,
            initialTags = note.tags,
            onDismiss = { editingNote = null },
            onConfirm = { content, colorIndex, tags ->
                viewModel.updateNote(note, newContent = content, newColor = colorIndex, newTags = tags)
                editingNote = null
            }
        )
    }

    if (showEmptyTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashConfirm = false },
            title = { Text("清空回收站") },
            text = { Text("确定要永久删除回收站里的所有便签吗？此操作不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.emptyTrash()
                    showEmptyTrashConfirm = false
                }) { Text("清空") }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashConfirm = false }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteItem(
    note: Note,
    isTrash: Boolean,
    onPinClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onPermanentlyDeleteClick: () -> Unit
) {
    val bgColor = NoteColors.getOrElse(note.colorIndex) { NoteColors[0] }
    val dateFormat = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    val blocks = renderContent(note.content)
                    val maxBlocks = if (blocks.size > 6) 6 else blocks.size
                    blocks.take(maxBlocks).forEachIndexed { i, block ->
                        if (i > 0 && block.isTodo && blocks.getOrNull(i - 1)?.isTodo == true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                    .padding(vertical = 2.dp)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                        } else if (i > 0 && block.isTodo) {
                            Spacer(modifier = Modifier.height(4.dp))
                        }
                        Text(
                            text = block.text,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (blocks.size > maxBlocks) {
                        Text(
                            text = "...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isTrash && note.isPinned) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = "已置顶",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (note.tagList().isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    note.tagList().forEach { tag ->
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateFormat.format(Date(if (isTrash) note.deletedAt ?: note.updatedAt else note.updatedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row {
                    if (!isTrash) {
                        IconButton(onClick = onPinClick) {
                            Icon(
                                Icons.Default.PushPin,
                                contentDescription = "置顶",
                                tint = if (note.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onEditClick) {
                            Icon(Icons.Default.Edit, contentDescription = "编辑")
                        }
                        IconButton(onClick = onDeleteClick) {
                            Icon(Icons.Default.Delete, contentDescription = "删除")
                        }
                    } else {
                        IconButton(onClick = onRestoreClick) {
                            Icon(Icons.Default.Restore, contentDescription = "恢复")
                        }
                        IconButton(onClick = onPermanentlyDeleteClick) {
                            Icon(Icons.Default.DeleteForever, contentDescription = "永久删除")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditDialog(
    initialContent: String,
    initialColor: Int = 0,
    initialTags: String = "",
    onDismiss: () -> Unit,
    onConfirm: (String, Int, String) -> Unit
) {
    var textFieldValue by remember { mutableStateOf(TextFieldValue(initialContent)) }
    var selectedColor by remember { mutableStateOf(initialColor) }
    var tagsInput by remember { mutableStateOf(initialTags) }
    var showTagInput by remember { mutableStateOf(initialTags.isNotEmpty()) }
    var showPreview by remember { mutableStateOf(true) }

    val currentText = textFieldValue.text
    val cursorPos = textFieldValue.selection.start
    val currentLineIndex = currentText.substring(0, cursorPos).count { it == '\n' }
    val lines = currentText.split("\n")

    fun modifyLine(patternToToggle: Regex, replacementIfMatch: (String) -> String, replacementIfNoMatch: (String) -> String) {
        if (lines.isEmpty()) return
        val targetIndex = currentLineIndex.coerceIn(0, lines.size - 1)
        val targetLine = lines[targetIndex]
        val newLine = if (patternToToggle.containsMatchIn(targetLine)) {
            replacementIfMatch(targetLine)
        } else {
            replacementIfNoMatch(targetLine)
        }
        val newLines = lines.toMutableList()
        newLines[targetIndex] = newLine
        textFieldValue = textFieldValue.copy(
            text = newLines.joinToString("\n")
        )
    }

    fun toggleTodo() {
        modifyLine(
            Regex("^\\s*[-*] \\[( |x|X)\\]\\s+"),
            replacementIfMatch = { it.replace(Regex("^\\s*[-*] \\[( |x|X)\\]\\s+"), "") },
            replacementIfNoMatch = { "- [ ] " + it.trimStart() }
        )
    }

    fun toggleTodoDone() {
        modifyLine(
            Regex("^\\s*[-*] \\[x\\]\\s+"),
            replacementIfMatch = { it.replace(Regex("^\\s*[-*] \\[x\\]\\s+"), "") },
            replacementIfNoMatch = {
                val alreadyTodo = Regex("^\\s*[-*] \\[( )\\]\\s+").find(it)
                if (alreadyTodo != null) {
                    it.replaceRange(alreadyTodo.range.first, alreadyTodo.range.last + 1, "- [x] ")
                } else {
                    "- [x] " + it.trimStart()
                }
            }
        )
    }

    fun toggleList() {
        modifyLine(
            Regex("^\\s*[-*]\\s+"),
            replacementIfMatch = { it.replace(Regex("^\\s*[-*]\\s+"), "") },
            replacementIfNoMatch = { "- " + it.trimStart() }
        )
    }

    fun wrapSelection(prefix: String, suffix: String = prefix) {
        val selStart = textFieldValue.selection.start
        val selEnd = textFieldValue.selection.end
        val before = currentText.substring(0, selStart)
        val selected = currentText.substring(selStart, selEnd)
        val after = currentText.substring(selEnd)
        val newText = before + prefix + (selected.ifBlank { "文字" }) + suffix + after
        textFieldValue = textFieldValue.copy(
            text = newText
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialContent.isBlank()) "新建便签" else "编辑便签") },
        text = {
            Column {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    item { FmtButton("B", bold = true) { wrapSelection("**") } }
                    item { FmtButton("I", italic = true) { wrapSelection("*") } }
                    item { FmtButton("•") { toggleList() } }
                    item { FmtButton("☐") { toggleTodo() } }
                    item { FmtButton("✅") { toggleTodoDone() } }
                }
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    placeholder = { Text("写下你的想法...") }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showPreview = !showPreview }) {
                        Text(if (showPreview) "隐藏预览 ▲" else "显示预览 ▼")
                    }
                }

                if (showPreview) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        val blocks = renderContent(currentText)
                        Column {
                            blocks.forEachIndexed { i, block ->
                                if (i > 0 && block.isTodo && blocks.getOrNull(i - 1)?.isTodo == true) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                            .padding(vertical = 2.dp)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                } else if (i > 0 && block.isTodo) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                Text(
                                    text = block.text,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("选择颜色：", style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = { showTagInput = !showTagInput }) {
                        Text(if (showTagInput) "隐藏标签" else "+ 标签")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoteColors.take(6).forEachIndexed { index, color ->
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(50))
                                .background(color)
                                .clickable { selectedColor = index }
                                .then(
                                    if (selectedColor == index) {
                                        Modifier.border(
                                            3.dp,
                                            MaterialTheme.colorScheme.primary,
                                            RoundedCornerShape(50)
                                        )
                                    } else Modifier
                                )
                        )
                    }
                }

                if (showTagInput) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = tagsInput,
                        onValueChange = { tagsInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("标签（用逗号分隔，如：工作, 学习）") },
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (currentText.isNotBlank()) onConfirm(currentText, selectedColor, tagsInput)
                }
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun FmtButton(label: String, bold: Boolean = false, italic: Boolean = false, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(
        onClick = onClick,
        modifier = Modifier.height(36.dp)
    ) {
        Text(
            text = label,
            fontWeight = if (bold) FontWeight.Bold else null,
            fontStyle = if (italic) FontStyle.Italic else null,
            style = MaterialTheme.typography.titleMedium
        )
    }
}