package ir.mycoder.app.data.repo

import ir.mycoder.app.data.local.DebugDao
import ir.mycoder.app.data.local.DebugEntity
import ir.mycoder.app.data.local.MemoryDao
import ir.mycoder.app.data.local.MemoryEntity
import ir.mycoder.app.domain.port.ClockPort
import ir.mycoder.app.domain.port.MemoryStorePort
import kotlinx.coroutines.flow.Flow

class MemoryRepository(
    private val memories: MemoryDao,
    private val debug: DebugDao,
    private val clock: ClockPort,
) : MemoryStorePort {

    override suspend fun read(): List<String> = memories.recent(LIMIT).reversed()

    override suspend fun add(items: List<String>) {
        val clean = items.map { it.trim() }.filter { it.length in 4..400 }.distinct()
        if (clean.isEmpty()) return
        val existing = memories.recent(LIMIT)
        val fresh = clean.filterNot { existing.contains(it) }
        if (fresh.isEmpty()) return
        memories.insert(fresh.map { MemoryEntity(projectId = "global", text = it, createdAt = clock.now()) })
    }

    override suspend fun clear() = memories.clear()

    fun observeDebug(): Flow<List<DebugEntity>> = debug.observe()

    suspend fun log(tag: String, body: String) {
        debug.insert(DebugEntity(tag = tag, body = body.take(4000), createdAt = clock.now()))
        debug.trim()
    }

    suspend fun clearDebug() = debug.clear()

    private companion object {
        const val LIMIT = 60
    }
}
