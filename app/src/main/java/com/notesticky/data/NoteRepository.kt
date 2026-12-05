package com.notesticky.data

import kotlinx.coroutines.flow.Flow

class NoteRepository(private val noteDao: NoteDao) {

    fun observeActiveNotes(): Flow<List<Note>> = noteDao.observeActive()

    fun observeTrash(): Flow<List<Note>> = noteDao.observeTrash()

    fun searchActive(query: String): Flow<List<Note>> = noteDao.searchActive(query)

    fun searchTrash(query: String): Flow<List<Note>> = noteDao.searchTrash(query)

    fun observeByTag(tag: String): Flow<List<Note>> = noteDao.observeByTag(tag)

    suspend fun getAllTags(): List<String> {
        val raw = noteDao.getAllTagsRaw()
        return raw.flatMap { it.split(",").map { t -> t.trim() } }.filter { it.isNotEmpty() }.distinct()
    }

    suspend fun getNoteById(id: Long): Note? = noteDao.getById(id)

    suspend fun getPinnedNote(): Note? = noteDao.getPinned()

    suspend fun insertNote(note: Note): Long = noteDao.insert(note)

    suspend fun updateNote(note: Note) = noteDao.update(note)

    suspend fun softDelete(id: Long) = noteDao.softDelete(id)

    suspend fun restore(id: Long) = noteDao.restore(id)

    suspend fun hardDelete(id: Long) = noteDao.hardDeleteById(id)

    suspend fun emptyTrash() = noteDao.emptyTrash()

    suspend fun purgeOldTrash(days: Int = 30) {
        val before = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        noteDao.purgeOldTrash(before)
    }
}