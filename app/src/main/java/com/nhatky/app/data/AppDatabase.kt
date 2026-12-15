package com.nhatky.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN deletedAt INTEGER")
    }
}

@Dao
interface DiaryDao {
    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DiaryEntry>>

    /** Phân trang: chỉ đọc [limit] bài mới nhất; tăng limit để tải thêm. */
    @Query("SELECT * FROM entries WHERE deletedAt IS NULL ORDER BY createdAt DESC LIMIT :limit")
    fun observePage(limit: Int): Flow<List<DiaryEntry>>

    @Query("SELECT COUNT(*) FROM entries WHERE deletedAt IS NULL")
    fun observeCount(): Flow<Int>

    // ---------- Thùng rác ----------
    @Query("SELECT * FROM entries WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<DiaryEntry>>

    @Query("SELECT COUNT(*) FROM entries WHERE deletedAt IS NOT NULL")
    fun observeTrashCount(): Flow<Int>

    @Query("UPDATE entries SET deletedAt = :time WHERE id = :id")
    suspend fun moveToTrash(id: String, time: Long)

    @Query("UPDATE entries SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: String)

    @Query("SELECT * FROM entries WHERE deletedAt IS NOT NULL")
    suspend fun getTrashed(): List<DiaryEntry>

    @Query("SELECT * FROM entries WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun getExpired(cutoff: Long): List<DiaryEntry>

    @Query("DELETE FROM entries WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    suspend fun getAll(): List<DiaryEntry>

    @Upsert
    suspend fun upsert(entry: DiaryEntry)

    @Upsert
    suspend fun upsertAll(entries: List<DiaryEntry>)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [DiaryEntry::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DiaryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "nhatky.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
    }
}
