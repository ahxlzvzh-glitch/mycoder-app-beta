package ir.mycoder.app.data.repo

import ir.mycoder.app.data.local.FileDao
import ir.mycoder.app.data.local.FileEntity
import ir.mycoder.app.domain.model.WorkspaceFile
import ir.mycoder.app.domain.port.ClockPort
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class FileRepository(
    private val files: FileDao,
    private val clock: ClockPort,
) {

    fun observe(projectId: String): Flow<List<WorkspaceFile>> =
        files.observe(projectId).map { rows -> rows.map { WorkspaceFile(it.path, it.content, it.updatedAt) } }

    suspend fun all(projectId: String): List<WorkspaceFile> =
        files.all(projectId).map { WorkspaceFile(it.path, it.content, it.updatedAt) }

    suspend fun read(projectId: String, path: String): String? = files.byPath(projectId, path)?.content

    suspend fun write(projectId: String, path: String, content: String) =
        files.upsert(FileEntity(projectId = projectId, path = path, content = content, updatedAt = clock.now()))

    suspend fun writeAll(projectId: String, entries: Map<String, String>) =
        entries.forEach { (path, content) -> write(projectId, path, content) }

    suspend fun delete(projectId: String, path: String) = files.delete(projectId, path)
}
