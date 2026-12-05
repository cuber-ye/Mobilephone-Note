package com.notesticky.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notesticky.data.Note
import com.notesticky.data.NoteDatabase
import com.notesticky.data.NoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class NoteViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NoteRepository(NoteDatabase.getInstance(application).noteDao())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedTag = MutableStateFlow("")
    val selectedTag: StateFlow<String> = _selectedTag.asStateFlow()

    private val _viewMode = MutableStateFlow(ViewMode.NORMAL)
    val viewMode: StateFlow<ViewMode> = _viewMode.asStateFlow()

    val notes: StateFlow<List<Note>> = kotlinx.coroutines.flow.combine(
        _searchQuery, _selectedTag, _viewMode
    ) { query, tag, mode -> Triple(query, tag, mode) }
        .flatMapLatest { (query, tag, mode) ->
            when (mode) {
                ViewMode.NORMAL -> {
                    when {
                        query.isNotBlank() -> repository.searchActive(query)
                        tag.isNotBlank() -> repository.observeByTag(tag)
                        else -> repository.observeActiveNotes()
                    }
                }
                ViewMode.TRASH -> {
                    if (query.isNotBlank()) repository.searchTrash(query)
                    else repository.observeTrash()
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _allTags = MutableStateFlow<List<String>>(emptyList())
    val allTags: StateFlow<List<String>> = _allTags.asStateFlow()

    init {
        refreshTags()
    }

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setSelectedTag(tag: String) {
        _selectedTag.value = if (_selectedTag.value == tag) "" else tag
    }

    fun switchToNormal() {
        _viewMode.value = ViewMode.NORMAL
        _searchQuery.value = ""
        refreshTags()
    }

    fun switchToTrash() {
        _viewMode.value = ViewMode.TRASH
        _searchQuery.value = ""
    }

    fun refreshTags() {
        viewModelScope.launch {
            _allTags.value = repository.getAllTags()
        }
    }

    fun createNote(content: String, colorIndex: Int = 0, tags: String = "") {
        viewModelScope.launch {
            repository.insertNote(Note(content = content, colorIndex = colorIndex, tags = tags))
            refreshTags()
        }
    }

    fun updateNote(
        note: Note,
        newContent: String? = null,
        newColor: Int? = null,
        newPinned: Boolean? = null,
        newTags: String? = null
    ) {
        viewModelScope.launch {
            repository.updateNote(
                note.copy(
                    content = newContent ?: note.content,
                    colorIndex = newColor ?: note.colorIndex,
                    isPinned = newPinned ?: note.isPinned,
                    tags = newTags ?: note.tags,
                    updatedAt = System.currentTimeMillis()
                )
            )
            refreshTags()
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            repository.softDelete(note.id)
        }
    }

    fun restoreNote(note: Note) {
        viewModelScope.launch {
            repository.restore(note.id)
            refreshTags()
        }
    }

    fun permanentlyDelete(note: Note) {
        viewModelScope.launch {
            repository.hardDelete(note.id)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
        }
    }

    fun togglePin(note: Note) {
        viewModelScope.launch {
            repository.updateNote(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()))
        }
    }
}

enum class ViewMode { NORMAL, TRASH }