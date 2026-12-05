package com.notesticky.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notesticky.data.Note
import com.notesticky.data.NoteDatabase
import com.notesticky.data.NoteRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NoteViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = NoteRepository(NoteDatabase.getInstance(application).noteDao())

    val notes: StateFlow<List<Note>> = repository.observeAllNotes()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun createNote(content: String, colorIndex: Int = 0) {
        viewModelScope.launch {
            repository.insertNote(Note(content = content, colorIndex = colorIndex))
        }
    }

    fun updateNote(note: Note, newContent: String? = null, newColor: Int? = null, newPinned: Boolean? = null) {
        viewModelScope.launch {
            repository.updateNote(
                note.copy(
                    content = newContent ?: note.content,
                    colorIndex = newColor ?: note.colorIndex,
                    isPinned = newPinned ?: note.isPinned,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteNote(note: Note) {
        viewModelScope.launch {
            repository.deleteNote(note)
        }
    }

    fun togglePin(note: Note) {
        viewModelScope.launch {
            repository.updateNote(note.copy(isPinned = !note.isPinned, updatedAt = System.currentTimeMillis()))
        }
    }
}