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

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN locked INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN media TEXT")
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN editCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE entries ADD COLUMN pinnedAt INTEGER")
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE entries ADD COLUMN tags TEXT")
        // Điền hashtag cho các bài đã có (nếu nội dung đã chứa #...)
        db.query("SELECT id, content FROM entries").use { c ->
            while (c.moveToNext()) {
                val t = Hashtags.encode(Hashtags.extract(c.getString(1)))
                if (t != null) db.execSQL("UPDATE entries SET tags = ? WHERE id = ?", arrayOf<Any>(t, c.getString(0)))
            }
        }
    }
}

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
    /**
     * sort: 0 = mới nhất, 1 = cũ nhất, 2 = ngẫu nhiên.
     * Ngẫu nhiên dùng hàm băm theo [seed] nên thứ tự ổn định giữa các trang khi "load more";
     * đổi seed là xáo trộn lại.
     */
    @Query(
        "SELECT * FROM entries " +
        "WHERE deletedAt IS NULL AND (:tag IS NULL OR instr(tags, ',' || :tag || ',') > 0) " +
        "ORDER BY (pinnedAt IS NULL) ASC, " +
        "CASE WHEN pinnedAt IS NOT NULL THEN pinnedAt END DESC, " +
        "CASE WHEN :sort = 0 THEN createdAt END DESC, " +
        "CASE WHEN :sort = 1 THEN createdAt END ASC, " +
        "CASE WHEN :sort = 2 THEN ((createdAt % 2147483647) * :seed) % 2147483647 END ASC, " +
        "id ASC LIMIT :limit"
    )
    fun observePage(tag: String?, sort: Int, seed: Long, limit: Int): Flow<List<DiaryEntry>>

    /** Cột tags của mọi bài chưa xoá, để thống kê số bài theo hashtag. */
    @Query("SELECT tags FROM entries WHERE deletedAt IS NULL AND tags IS NOT NULL")
    fun observeTagColumns(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM entries WHERE deletedAt IS NULL AND (:tag IS NULL OR instr(tags, ',' || :tag || ',') > 0)")
    fun observeCount(tag: String?): Flow<Int>

    // ---------- Thùng rác ----------
    @Query("SELECT * FROM entries WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrash(): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM entries WHERE id = :id")
    suspend fun getById(id: String): DiaryEntry?

    @Query("SELECT * FROM entries WHERE id = :id")
    fun observeById(id: String): Flow<DiaryEntry?>

    @Query("UPDATE entries SET pinnedAt = :time WHERE id = :id")
    suspend fun setPinnedAt(id: String, time: Long?)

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

@Database(entities = [DiaryEntry::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DiaryDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "nhatky.db"
            ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { instance = it }
        }
    }
}
