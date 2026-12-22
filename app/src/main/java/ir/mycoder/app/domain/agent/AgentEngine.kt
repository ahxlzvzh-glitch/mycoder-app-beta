package ir.mycoder.app.domain.agent

import ir.mycoder.app.domain.model.AgentEvent
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.AgentRunRequest
import ir.mycoder.app.domain.model.ChatMessage
import ir.mycoder.app.domain.model.ChatTurn
import ir.mycoder.app.domain.model.MemoryItem
import ir.mycoder.app.domain.model.ModelCatalog
import ir.mycoder.app.domain.model.Role
import ir.mycoder.app.domain.model.ToolCall
import ir.mycoder.app.domain.port.ClockPort
import ir.mycoder.app.domain.port.FileSystemPort
import ir.mycoder.app.domain.port.MemoryStorePort
import ir.mycoder.app.domain.port.ModelEvent
import ir.mycoder.app.domain.port.ModelGatewayPort
import ir.mycoder.app.domain.tools.TodoSink
import ir.mycoder.app.domain.tools.ToolCallCodec
import ir.mycoder.app.domain.tools.ToolCallStreamFilter
import ir.mycoder.app.domain.tools.ToolRuntime
import ir.mycoder.app.domain.tools.ToolSpecs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * The whole agent loop, UI independent: stream an answer, read JSON tool calls, run
 * them through the ports, feed results back, repeat until `finish` or maxSteps.
 */
class AgentEngine(
    private val gateway: ModelGatewayPort,
    private val files: FileSystemPort,
    private val runtime: ToolRuntime,
    private val memory: MemoryStorePort,
    private val clock: ClockPort,
    private val todos: TodoSink,
) {

    fun run(req: AgentRunRequest): Flow<AgentEvent> = flow {
        val specs = if (req.useTools) ToolSpecs.forMode(req.mode) else emptyList()
        val memoryItems = memory.read()
        val system = buildSystem(req, memoryItems, specs)
        val turns = buildTurns(req)

        var step = 0
        var lastText = ""
        var finished = false

        emit(AgentEvent.Phase("start", "مدل ${ModelCatalog.label(req.model)} · ${req.mode.name}"))
        if (req.attachedImages.isNotEmpty() && !ModelCatalog.sees(req.model)) {
            emit(AgentEvent.Notice("این مدل تصویر نمی‌بیند؛ پیوست‌ها نادیده گرفته شدند."))
        }

        while (step < req.maxSteps && !finished) {
            step++
            emit(AgentEvent.Phase("step", "مرحلهٔ $step"))

            val filter = ToolCallStreamFilter()
            val raw = StringBuilder()
            val native = mutableListOf<ToolCall>()
            var failed: String? = null

            try {
                gateway.stream(ir.mycoder.app.domain.port.ChatSpec(req.model, system, turns, specs))
                    .collect { ev ->
                        when (ev) {
                            is ModelEvent.Delta -> {
                                raw.append(ev.text)
                                val visible = filter.feed(ev.text)
                                if (visible.isNotEmpty()) emit(AgentEvent.Delta(visible))
                            }
                            is ModelEvent.ToolCalls -> native += ev.calls
                            is ModelEvent.Failed -> failed = ev.message
                            ModelEvent.Done -> Unit
                        }
                    }
            } catch (t: Throwable) {
                failed = t.message ?: t::class.simpleName ?: "خطای نامشخص"
            }

            if (failed != null) {
                val info = RefusalClassifier.classify(failed!!)
                emit(AgentEvent.Failure(failed!!, info.hint))
                return@flow
            }

            val tail = filter.flushVisible()
            if (tail.isNotEmpty()) emit(AgentEvent.Delta(tail))

            val parsed = ToolCallCodec.parse(raw.toString())
            val calls = native.ifEmpty { parsed.calls }
            lastText = parsed.cleanText

            if (calls.isEmpty()) {
                persistExchange(req, lastText)
                emit(AgentEvent.Finished(lastText))
                return@flow
            }

            turns += ChatTurn(role = "assistant", content = lastText.ifBlank { "(tool call)" })
            var stop = false
            for (call in calls) {
                emit(AgentEvent.ToolStarted(call))
                val result = runtime.run(call)
                emit(AgentEvent.ToolFinished(result))
                turns += ChatTurn(
                    role = "tool",
                    content = "TOOL ${call.name} → ${result.output}",
                    imageDataUris = result.images,
                )
                if (call.name == "finish") {
                    val final = result.output.ifBlank { lastText }
                    persistExchange(req, final)
                    emit(AgentEvent.Finished(final))
                    stop = true
                    break
                }
            }
            if (stop) finished = true
        }

        if (!finished) {
            emit(AgentEvent.Notice("به سقف مراحل رسیدیم (${req.maxSteps}). برای ادامه دوباره بفرست."))
            emit(AgentEvent.Finished(lastText))
        }
    }

    private suspend fun persistExchange(req: AgentRunRequest, reply: String) {
        if (reply.isBlank()) return
        val items = ChatMemory.fromUser(req.prompt) + ChatMemory.fromReply(reply)
        if (items.isNotEmpty()) memory.add(items)
    }

    private suspend fun buildSystem(req: AgentRunRequest, memoryItems: List<String>, specs: List<ir.mycoder.app.domain.tools.ToolSpec>): String {
        val codeLike = req.projectId.startsWith("code") || req.mode == AgentMode.PLAN || req.mode == AgentMode.DEBUG
        val merged = (req.memory + memoryItems).distinct().takeLast(40)
        return if (codeLike) {
            val agents = runCatching { files.read("AGENTS.md") }.getOrNull()
            PromptBuilder.codeSystem(
                req = req.copy(memory = merged),
                workspaceName = runCatching { files.workspaceRootName() }.getOrDefault("workspace"),
                tree = runCatching { files.tree() }.getOrDefault(""),
                agentsFile = agents,
                tools = specs,
            )
        } else {
            PromptBuilder.chatSystem(req.language, merged, specs)
        }
    }

    private fun buildTurns(req: AgentRunRequest): MutableList<ChatTurn> {
        val out = mutableListOf<ChatTurn>()
        req.history
            .filter { it.role == Role.USER || it.role == Role.ASSISTANT }
            .takeLast(16)
            .forEach { m ->
                out += ChatTurn(
                    role = if (m.role == Role.USER) "user" else "assistant",
                    content = if (m.role == Role.ASSISTANT) ToolCallCodec.parse(m.content).cleanText else m.content,
                    imageDataUris = if (m.role == Role.USER) m.images else emptyList(),
                )
            }
        out += ChatTurn(
            role = "user",
            content = req.prompt,
            imageDataUris = if (ModelCatalog.sees(req.model)) req.attachedImages.take(6) else emptyList(),
        )
        return out
    }

    @Suppress("unused")
    private fun memoryItem(projectId: String, text: String) =
        MemoryItem(projectId = projectId, text = text, createdAt = clock.now())

    @Suppress("unused")
    private fun asMessage(projectId: String, role: Role, text: String) =
        ChatMessage(projectId = projectId, role = role, content = text, createdAt = clock.now())
}
