package ir.mycoder.app.ui.code

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.mycoder.app.data.fs.WorkspaceSync
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.domain.model.AgentEvent
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.AgentRunRequest
import ir.mycoder.app.domain.model.ChatMessage
import ir.mycoder.app.domain.model.Role
import ir.mycoder.app.domain.model.Scaffolds
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CodeUiState(
    val mode: AgentMode = AgentMode.BUILD,
    val tree: String = "",
    val output: String = "",
    val plan: String = "",
    val running: Boolean = false,
    val phase: String = "",
    val toolFeed: List<String> = emptyList(),
    val todos: List<String> = emptyList(),
    val error: String? = null,
    val notice: String? = null,
    val gatewayReady: Boolean = false,
    val fileCount: Int = 0,
)

/** Backs MyCoder Code: plan/build/debug over the real sandbox workspace. */
class CodeViewModel : ViewModel() {

    private val settings = ServiceLocator.settings()
    private val projects = ServiceLocator.projects()
    private val engine = ServiceLocator.engine()

    private val _state = MutableStateFlow(CodeUiState())
    val state: StateFlow<CodeUiState> = _state.asStateFlow()

    private var runJob: Job? = null

    init {
        viewModelScope.launch {
            settings.state.collect { s ->
                _state.value = _state.value.copy(
                    mode = s.mode,
                    gatewayReady = s.configured,
                    error = if (s.workspaceUri == null) null else _state.value.error,
                )
            }
        }
        viewModelScope.launch { ServiceLocator.todos.collect { _state.value = _state.value.copy(todos = it) } }
        viewModelScope.launch {
            projects.ensure(CODE_PROJECT, "MyCoder Code")
            refreshTree()
            seedIfEmpty()
        }
    }

    fun setMode(mode: AgentMode) = viewModelScope.launch { settings.setMode(mode) }

    fun refreshTree() = viewModelScope.launch {
        val tree = runCatching { ServiceLocator.workspace().tree(300) }.getOrDefault("")
        val count = runCatching { ServiceLocator.fileRepo().all(CODE_PROJECT).size }.getOrDefault(0)
        _state.value = _state.value.copy(tree = tree, fileCount = count)
    }

    fun syncFromDisk() = viewModelScope.launch {
        WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), CODE_PROJECT)
        refreshTree()
        _state.value = _state.value.copy(notice = "ورک‌اسپیس از دیسک همگام شد.")
    }

    private suspend fun seedIfEmpty() {
        val existing = runCatching { ServiceLocator.workspace().ls("") }.getOrDefault(emptyList())
        if (existing.isNotEmpty()) {
            WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), CODE_PROJECT)
            refreshTree()
            return
        }
        applyScaffold("agent")
        _state.value = _state.value.copy(notice = "ورک‌اسپیس خالی بود؛ اسکافولد «Agent» ساخته شد.")
    }

    fun applyScaffold(key: String) = viewModelScope.launch {
        val scaffold = Scaffolds.byKey(key) ?: return@launch
        scaffold.files.forEach { (path, content) ->
            ServiceLocator.workspace().write(path, content)
        }
        WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), CODE_PROJECT)
        refreshTree()
        _state.value = _state.value.copy(notice = "اسکافولد «${scaffold.title}» ساخته شد.")
    }

    fun run(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || runJob?.isActive == true) return
        if (!settings.state.value.configured) {
            _state.value = _state.value.copy(error = "گیت‌وی تنظیم نشده است؛ ابتدا در تنظیمات آدرس و توکن را بگذار.")
            return
        }
        runJob = viewModelScope.launch {
            projects.addMessage(ChatMessage(projectId = CODE_PROJECT, role = Role.USER, content = text, mode = settings.state.value.mode))
            _state.value = _state.value.copy(
                running = true, output = "", toolFeed = emptyList(), error = null, notice = null,
                plan = if (settings.state.value.mode == AgentMode.PLAN) "" else _state.value.plan,
            )
            var collected = ""
            engine.run(
                AgentRunRequest(
                    projectId = CODE_PROJECT,
                    prompt = text,
                    model = settings.state.value.model,
                    mode = settings.state.value.mode,
                    language = settings.state.value.language,
                    history = projects.lastMessages(CODE_PROJECT, 12).dropLast(1),
                    memory = ServiceLocator.memory().read(),
                ),
            ).collect { event ->
                when (event) {
                    is AgentEvent.Delta -> {
                        collected += event.text
                        _state.value = _state.value.copy(output = collected)
                    }
                    is AgentEvent.Phase -> _state.value = _state.value.copy(phase = event.detail.ifBlank { event.phase })
                    is AgentEvent.ToolStarted -> _state.value = _state.value.copy(
                        toolFeed = _state.value.toolFeed + "▸ ${event.call.name}",
                    )
                    is AgentEvent.ToolFinished -> _state.value = _state.value.copy(
                        toolFeed = _state.value.toolFeed +
                            (if (event.result.ok) "  ✔ ${event.result.name}" else "  ✖ ${event.result.name}: ${event.result.output.take(120)}"),
                    )
                    is AgentEvent.Todos -> _state.value = _state.value.copy(todos = event.items)
                    is AgentEvent.Notice -> _state.value = _state.value.copy(notice = event.text)
                    is AgentEvent.Failure -> _state.value = _state.value.copy(
                        error = listOfNotNull(event.message, event.hint).joinToString("\n"),
                    )
                    is AgentEvent.Finished -> {
                        val final = event.text.ifBlank { collected }
                        if (final.isNotBlank()) {
                            projects.addMessage(
                                ChatMessage(
                                    projectId = CODE_PROJECT,
                                    role = Role.ASSISTANT,
                                    content = final,
                                    mode = settings.state.value.mode,
                                ),
                            )
                        }
                        if (settings.state.value.mode == AgentMode.PLAN) {
                            _state.value = _state.value.copy(plan = final)
                        }
                    }
                }
            }
            WorkspaceSync.sync(ServiceLocator.workspace(), ServiceLocator.fileRepo(), CODE_PROJECT)
            refreshTree()
            _state.value = _state.value.copy(running = false, output = "")
        }
    }

    fun stop() {
        runJob?.cancel()
        _state.value = _state.value.copy(running = false, output = "", notice = "متوقف شد.")
    }

    fun dismiss() {
        _state.value = _state.value.copy(error = null, notice = null)
    }

    companion object {
        const val CODE_PROJECT = "code-main"
    }
}
