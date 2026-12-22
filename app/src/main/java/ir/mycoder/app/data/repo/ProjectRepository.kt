package ir.mycoder.app.data.repo

import ir.mycoder.app.data.local.ArchiveDao
import ir.mycoder.app.data.local.ArchiveEntity
import ir.mycoder.app.data.local.MessageDao
import ir.mycoder.app.data.local.MessageEntity
import ir.mycoder.app.data.local.ProjectDao
import ir.mycoder.app.data.local.ProjectEntity
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.ChatMessage
import ir.mycoder.app.domain.model.Project
import ir.mycoder.app.domain.model.Role
import ir.mycoder.app.domain.port.ClockPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ProjectRepository(
    private val projects: ProjectDao,
    private val messages: MessageDao,
    private val archives: ArchiveDao,
    private val clock: ClockPort,
) {

    fun observeProjects(): Flow<List<Project>> = projects.observe().map { list -> list.map { it.toDomain() } }

    suspend fun all(): List<Project> = projects.all().map { it.toDomain() }

    suspend fun ensure(projectId: String, name: String): Project {
        val existing = projects.byId(projectId)
        if (existing != null) return existing.toDomain()
        val now = clock.now()
        val fresh = ProjectEntity(projectId, name, now, now)
        projects.upsert(fresh)
        return fresh.toDomain()
    }

    fun observeMessages(projectId: String): Flow<List<ChatMessage>> =
        messages.observe(projectId).map { rows -> rows.map { it.toDomain() } }

    suspend fun messages(projectId: String): List<ChatMessage> = messages.all(projectId).map { it.toDomain() }

    suspend fun lastMessages(projectId: String, limit: Int): List<ChatMessage> =
        messages.last(projectId, limit).sortedBy { it.id }.map { it.toDomain() }

    suspend fun addMessage(message: ChatMessage): Long {
        val id = messages.insert(message.toEntity(clock.now()))
        projects.touch(message.projectId, clock.now())
        return id
    }

    suspend fun clearMessages(projectId: String) = messages.clear(projectId)

    suspend fun snapshot(projectId: String, title: String) {
        val payload = messages.all(projectId).joinToString(separator = "\u0001") {
            "${it.role}\u0002${it.content}"
        }
        archives.insert(ArchiveEntity(projectId = projectId, title = title, payload = payload, createdAt = clock.now()))
    }

    suspend fun archives(projectId: String): List<ArchiveEntity> = archives.list(projectId)

    suspend fun restore(archiveId: Long) {
        val row = archives.byId(archiveId) ?: return
        messages.clear(row.projectId)
        row.payload.split("\u0001").forEach { chunk ->
            val parts = chunk.split("\u0002", limit = 2)
            if (parts.size < 2) return@forEach
            messages.insert(
                MessageEntity(
                    projectId = row.projectId,
                    role = parts[0],
                    content = parts[1],
                    createdAt = clock.now(),
                ),
            )
        }
    }

    suspend fun deleteProject(id: String) {
        messages.clear(id)
        projects.delete(id)
    }

    private fun ProjectEntity.toDomain() = Project(id, name, createdAt, updatedAt)
    private fun MessageEntity.toDomain() = ChatMessage(
        id = id,
        projectId = projectId,
        role = runCatching { Role.valueOf(role) }.getOrDefault(Role.ASSISTANT),
        content = content,
        images = images.split('\n').filter { it.isNotBlank() },
        toolName = toolName,
        mode = runCatching { AgentMode.valueOf(mode) }.getOrDefault(AgentMode.BUILD),
        createdAt = createdAt,
    )

    private fun ChatMessage.toEntity(at: Long) = MessageEntity(
        id = id,
        projectId = projectId,
        role = role.name,
        content = content,
        images = images.joinToString("\n"),
        toolName = toolName,
        mode = mode.name,
        createdAt = if (createdAt == 0L) at else createdAt,
    )
}
