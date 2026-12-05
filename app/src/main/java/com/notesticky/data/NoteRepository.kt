package com.notesticky.data

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {

    fun observeAllNotes(): Flow<List<Note>> = noteDao.observeAll()

    suspend fun getNoteById(id: Long): Note? = noteDao.getById(id)

    suspend fun getPinnedNote(): Note? = noteDao.getPinned()

    suspend fun insertNote(note: Note): Long = noteDao.insert(note)

    suspend fun updateNote(note: Note) = noteDao.update(note)

    suspend fun deleteNote(note: Note) = noteDao.delete(note)

    suspend fun deleteNoteById(id: Long) = noteDao.deleteById(id)

    fun searchNotes(query: String): Flow<List<Note>> = noteDao.search(query)
}