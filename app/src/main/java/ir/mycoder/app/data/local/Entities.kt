package ir.mycoder.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    indices = [Index("projectId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val role: String,
    val content: String,
    val images: String = "",
    val toolName: String? = null,
    val mode: String = "BUILD",
    val createdAt: Long,
)

@Entity(
    tableName = "files",
    indices = [Index(value = ["projectId", "path"], unique = true)],
)
data class FileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val path: String,
    val content: String,
    val updatedAt: Long,
)

@Entity(tableName = "memories", indices = [Index("projectId")])
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val text: String,
    val createdAt: Long,
)

@Entity(tableName = "prefs")
data class PrefEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(tableName = "archives", indices = [Index("projectId")])
data class ArchiveEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: String,
    val title: String,
    val payload: String,
    val createdAt: Long,
)

@Entity(tableName = "debug_log")
data class DebugEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tag: String,
    val body: String,
    val createdAt: Long,
)
