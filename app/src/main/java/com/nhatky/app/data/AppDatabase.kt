package com.nhatky.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DiaryDao {
    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DiaryEntry>>

    /** Phân trang: chỉ đọc [limit] bài mới nhất; tăng limit để tải thêm. */
    @Query("SELECT * FROM entries ORDER BY createdAt DESC LIMIT :limit")
    fun observePage(limit: Int): Flow<List<DiaryEntry>>

    @Query("SELECT COUNT(*) FROM entries")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    suspend fun getAll(): List<DiaryEntry>

    @Upsert
    suspend fun upsert(entry: DiaryEntry)

    @Upsert
    suspend fun upsertAll(entries: List<DiaryEntry>)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [DiaryEntry::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DiaryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "nhatky.db"
            ).build().also { instance = it }
        }
    }
}
