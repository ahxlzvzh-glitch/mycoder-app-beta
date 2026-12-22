package ir.mycoder.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observe(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    suspend fun all(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE id = :id")
    suspend fun byId(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET updatedAt = :at WHERE id = :id")
    suspend fun touch(id: String, at: Long)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE projectId = :projectId ORDER BY createdAt ASC, id ASC")
    fun observe(projectId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE projectId = :projectId ORDER BY createdAt ASC, id ASC")
    suspend fun all(projectId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE projectId = :projectId ORDER BY id DESC LIMIT :limit")
    suspend fun last(projectId: String, limit: Int): List<MessageEntity>

    @Insert
    suspend fun insert(message: MessageEntity): Long

    @Query("DELETE FROM messages WHERE projectId = :projectId")
    suspend fun clear(projectId: String)

    @Query("DELETE FROM messages")
    suspend fun clearAll()
}

@Dao
interface FileDao {
    @Query("SELECT * FROM files WHERE projectId = :projectId ORDER BY path ASC")
    fun observe(projectId: String): Flow<List<FileEntity>>

    @Query("SELECT * FROM files WHERE projectId = :projectId ORDER BY path ASC")
    suspend fun all(projectId: String): List<FileEntity>

    @Query("SELECT * FROM files WHERE projectId = :projectId AND path = :path")
    suspend fun byPath(projectId: String, path: String): FileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(file: FileEntity)

    @Query("DELETE FROM files WHERE projectId = :projectId AND path = :path")
    suspend fun delete(projectId: String, path: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT text FROM memories ORDER BY id DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<String>

    @Insert
    suspend fun insert(items: List<MemoryEntity>)

    @Query("DELETE FROM memories")
    suspend fun clear()
}

@Dao
interface PrefDao {
    @Query("SELECT value FROM prefs WHERE key = :key")
    suspend fun get(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(pref: PrefEntity)

    @Query("SELECT * FROM prefs")
    suspend fun all(): List<PrefEntity>
}

@Dao
interface ArchiveDao {
    @Query("SELECT * FROM archives WHERE projectId = :projectId ORDER BY createdAt DESC LIMIT 20")
    suspend fun list(projectId: String): List<ArchiveEntity>

    @Insert
    suspend fun insert(archive: ArchiveEntity)

    @Query("SELECT * FROM archives WHERE id = :id")
    suspend fun byId(id: Long): ArchiveEntity?

    @Query("DELETE FROM archives WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface DebugDao {
    @Query("SELECT * FROM debug_log ORDER BY id DESC LIMIT 200")
    fun observe(): Flow<List<DebugEntity>>

    @Insert
    suspend fun insert(entry: DebugEntity)

    @Query("DELETE FROM debug_log")
    suspend fun clear()

    @Query("DELETE FROM debug_log WHERE id NOT IN (SELECT id FROM debug_log ORDER BY id DESC LIMIT 200)")
    suspend fun trim()
}
