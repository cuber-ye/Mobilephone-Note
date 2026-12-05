package com.notesticky.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY isPinned DESC, updatedAt DESC")
    fun observeActive(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND (content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%') ORDER BY isPinned DESC, updatedAt DESC")
    fun searchActive(query: String): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND (:tag = '' OR tags LIKE '%' || :tag || '%') ORDER BY isPinned DESC, updatedAt DESC")
    fun observeByTag(tag: String): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND (content LIKE '%' || :query || '%' OR tags LIKE '%' || :query || '%') ORDER BY deletedAt DESC")
    fun searchTrash(query: String): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): Note?

    @Query("SELECT * FROM notes WHERE isPinned = 1 AND deletedAt IS NULL LIMIT 1")
    suspend fun getPinned(): Note?

    @Query("SELECT DISTINCT tags FROM notes WHERE deletedAt IS NULL AND tags != ''")
    suspend fun getAllTagsRaw(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: Note): Long

    @Update
    suspend fun update(note: Note)

    @Query("UPDATE notes SET deletedAt = :time WHERE id = :id")
    suspend fun softDelete(id: Long, time: Long = System.currentTimeMillis())

    @Query("UPDATE notes SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun hardDeleteById(id: Long)

    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrash()

    @Query("DELETE FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeOldTrash(before: Long)
}