package com.example.data.index

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "indexed_files",
    indices = [
        Index(value = ["path"], unique = true),
        Index(value = ["parent_path"]),
        Index(value = ["extension"]),
        Index(value = ["category"]),
        Index(value = ["size_bytes"]),
        Index(value = ["last_modified"])
    ]
)
data class IndexedFileEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "rowid")
    val rowId: Long = 0L,
    @ColumnInfo(name = "path")
    val path: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "parent_path")
    val parentPath: String,
    @ColumnInfo(name = "normalized_path")
    val normalizedPath: String,
    @ColumnInfo(name = "is_directory")
    val isDirectory: Boolean,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long,
    @ColumnInfo(name = "extension")
    val extension: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "category")
    val category: String,
    @ColumnInfo(name = "is_hidden")
    val isHidden: Boolean,
    @ColumnInfo(name = "storage_id")
    val storageId: String
)

/**
 * External-content FTS4 virtual table kept in sync with indexed_files by Room triggers.
 * Uses FTS4 + unicode61 for guaranteed compatibility across Android API 24-37+.
 */
@Fts4(
    contentEntity = IndexedFileEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61
)
@Entity(tableName = "indexed_files_fts")
data class IndexedFileFts(
    @ColumnInfo(name = "normalized_name")
    val normalizedName: String,
    @ColumnInfo(name = "extension")
    val extension: String,
    @ColumnInfo(name = "normalized_path")
    val normalizedPath: String
)

data class IndexedFileStamp(
    @ColumnInfo(name = "path")
    val path: String,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "last_modified")
    val lastModified: Long
)

@Entity(tableName = "indexed_roots")
data class IndexedRootEntity(
    @PrimaryKey
    @ColumnInfo(name = "root_path")
    val rootPath: String,
    @ColumnInfo(name = "is_complete")
    val isComplete: Boolean,
    @ColumnInfo(name = "completed_at_ms")
    val completedAtMs: Long,
    @ColumnInfo(name = "root_last_modified_ms")
    val rootLastModifiedMs: Long
)

@Dao
interface FileIndexDao {

    // Keyset pagination: no increasingly expensive OFFSET for large directories.
    @Query("SELECT * FROM indexed_files WHERE parent_path = :parent AND (:showHidden OR is_hidden = 0) AND rowid > :afterId ORDER BY rowid LIMIT :limit")
    suspend fun directoryPage(parent: String, showHidden: Boolean, afterId: Long, limit: Int): List<IndexedFileEntity>


    @Query("SELECT COUNT(*) FROM indexed_files")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM indexed_files WHERE path = :rootPath OR substr(path, 1, length(:rootPrefix) - 1) = substr(:rootPrefix, 1, length(:rootPrefix) - 1)")
    suspend fun countUnderRoot(rootPath: String, rootPrefix: String): Int

    @Query("SELECT path, size_bytes, last_modified FROM indexed_files WHERE parent_path = :parentPath")
    suspend fun getStampsForParent(parentPath: String): List<IndexedFileStamp>

    @Query("SELECT last_modified FROM indexed_files WHERE path = :path LIMIT 1")
    suspend fun getLastModifiedForPath(path: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRootState(state: IndexedRootEntity)

    @Query("SELECT * FROM indexed_roots WHERE root_path = :rootPath LIMIT 1")
    suspend fun getRootState(rootPath: String): IndexedRootEntity?

    @Query(
        """
        SELECT * FROM indexed_roots
        WHERE is_complete = 1
          AND (root_path = :targetPath OR substr(:targetPath, 1, length(root_path || :sep)) = root_path || :sep)
        ORDER BY LENGTH(root_path) DESC
        LIMIT 1
        """
    )
    suspend fun findCoveringCompleteRoot(targetPath: String, sep: String): IndexedRootEntity?

    @Query("DELETE FROM indexed_roots WHERE root_path = :rootPath")
    suspend fun deleteRootState(rootPath: String)

    @Query(
        """
        UPDATE indexed_roots
        SET is_complete = 0, completed_at_ms = 0, root_last_modified_ms = 0
        WHERE root_path = :targetPath
           OR substr(:targetPath, 1, length(root_path || :sep)) = root_path || :sep
           OR substr(root_path, 1, length(:targetPath || :sep)) = :targetPath || :sep
        """
    )
    suspend fun markAffectedRootsIncomplete(targetPath: String, sep: String)

    @Query(
        """
        UPDATE indexed_roots
        SET root_last_modified_ms = :lastModifiedMs
        WHERE root_path = :rootPath AND is_complete = 1
        """
    )
    suspend fun updateRootLastModified(rootPath: String, lastModifiedMs: Long)

    @Query("UPDATE indexed_files SET last_modified = :lastModifiedMs WHERE path = :path")
    suspend fun updatePathLastModified(path: String, lastModifiedMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<IndexedFileEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOne(entry: IndexedFileEntity)

    @Query("DELETE FROM indexed_files WHERE path = :path")
    suspend fun deleteByPath(path: String)

    @Query("DELETE FROM indexed_files WHERE path = :path OR substr(path, 1, length(:subtreePrefix) - 1) = substr(:subtreePrefix, 1, length(:subtreePrefix) - 1)")
    suspend fun deleteSubtree(path: String, subtreePrefix: String)

    // Binary lexical range matches a literal slash-delimited subtree and can use the path index.
    @Query("DELETE FROM indexed_files WHERE path = :path OR (path >= :lower AND path < :upper)")
    suspend fun deleteMutationSubtree(path: String, lower: String, upper: String)

    // Avoid rewriting roots already marked incomplete by earlier items in a delete batch.
    @Query("""
        UPDATE indexed_roots SET is_complete = 0, completed_at_ms = 0, root_last_modified_ms = 0
        WHERE (is_complete != 0 OR completed_at_ms != 0 OR root_last_modified_ms != 0)
          AND (root_path = :targetPath
            OR substr(:targetPath, 1, length(root_path || :sep)) = root_path || :sep
            OR substr(root_path, 1, length(:targetPath || :sep)) = :targetPath || :sep)
        """)
    suspend fun markDeletedParentsIncomplete(targetPath: String, sep: String)

    @Query("DELETE FROM indexed_files WHERE path IN (:paths)")
    suspend fun deleteByPaths(paths: List<String>)

    @Query("DELETE FROM indexed_files WHERE parent_path = :parentPath AND path NOT IN (:keepPaths)")
    suspend fun deleteMissingInParent(parentPath: String, keepPaths: List<String>)

    @Query("DELETE FROM indexed_files WHERE parent_path = :parentPath")
    suspend fun deleteAllInParent(parentPath: String)

    @Query("DELETE FROM indexed_files")
    suspend fun clearAll()

    @Query(
        """
        SELECT f.* FROM indexed_files AS f
        INNER JOIN indexed_files_fts ON f.rowid = indexed_files_fts.rowid
        WHERE indexed_files_fts MATCH :ftsQuery
          AND (substr(f.path, 1, length(:rootPrefix) - 1) = substr(:rootPrefix, 1, length(:rootPrefix) - 1))
          AND (:showHidden = 1 OR f.is_hidden = 0)
          AND (:category IS NULL OR CASE WHEN f.is_directory = 0 AND f.extension IN ('apk','aab','apks','xapk','apkm') THEN 'APK' ELSE f.category END = :category)
          AND (:minSize IS NULL OR (f.is_directory = 0 AND f.size_bytes >= :minSize))
          AND (:maxSize IS NULL OR (f.is_directory = 0 AND f.size_bytes <= :maxSize))
          AND (:minModified IS NULL OR f.last_modified >= :minModified)
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun searchByFts(
        ftsQuery: String,
        rootPrefix: String,
        showHidden: Boolean,
        category: String?,
        minSize: Long?,
        maxSize: Long?,
        minModified: Long?,
        limit: Int,
        offset: Int = 0
    ): List<IndexedFileEntity>

    @Query(
        """
        SELECT * FROM indexed_files
        WHERE (substr(path, 1, length(:rootPrefix) - 1) = substr(:rootPrefix, 1, length(:rootPrefix) - 1))
          AND (:showHidden = 1 OR is_hidden = 0)
          AND (:normalizedQuery = '' OR normalized_name LIKE :likeQuery OR extension = :normalizedQuery)
          AND (:category IS NULL OR CASE WHEN is_directory = 0 AND extension IN ('apk','aab','apks','xapk','apkm') THEN 'APK' ELSE category END = :category)
          AND (:minSize IS NULL OR (is_directory = 0 AND size_bytes >= :minSize))
          AND (:maxSize IS NULL OR (is_directory = 0 AND size_bytes <= :maxSize))
          AND (:minModified IS NULL OR last_modified >= :minModified)
        ORDER BY is_directory DESC, last_modified DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun searchBySubstring(
        rootPrefix: String,
        normalizedQuery: String,
        likeQuery: String,
        showHidden: Boolean,
        category: String?,
        minSize: Long?,
        maxSize: Long?,
        minModified: Long?,
        limit: Int,
        offset: Int = 0
    ): List<IndexedFileEntity>
}

@Database(
    entities = [IndexedFileEntity::class, IndexedFileFts::class, IndexedRootEntity::class],
    version = 2,
    exportSchema = false
)
abstract class FileIndexDatabase : RoomDatabase() {
    abstract fun fileIndexDao(): FileIndexDao

    companion object {
        private const val DB_NAME = "profiles_file_index.db"

        @Volatile
        private var instance: FileIndexDatabase? = null

        fun getInstance(context: Context): FileIndexDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    FileIndexDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
