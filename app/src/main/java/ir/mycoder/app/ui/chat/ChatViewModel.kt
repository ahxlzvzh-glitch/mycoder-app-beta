package ir.mycoder.app.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ir.mycoder.app.di.ServiceLocator
import ir.mycoder.app.domain.agent.SlashCommand
import ir.mycoder.app.domain.agent.SlashCommands
import ir.mycoder.app.domain.model.AgentEvent
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.AgentRunRequest
import ir.mycoder.app.domain.model.ChatMessage
import ir.mycoder.app.domain.model.ModelCatalog
import ir.mycoder.app.domain.model.ReplyLanguage
import ir.mycoder.app.domain.model.Role
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val streaming: String = "",
    val running: Boolean = false,
    val phase: String = "",
    val toolFeed: List<String> = emptyList(),
    val todos: List<String> = emptyList(),
    val error: String? = null,
    val notice: String? = null,
    val attachments: List<String> = emptyList(),
    val model: String = ModelCatalog.default,
    val mode: AgentMode = AgentMode.BUILD,
    val language: ReplyLanguage = ReplyLanguage.FA,
    val gatewayReady: Boolean = false,
    val help: String? = null,
)

class ChatViewModel : ViewModel() {

    private val settings = ServiceLocator.settings()
    private val projects = ServiceLocator.projects()
    private val engine = ServiceLocator.engine()

    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var runJob: Job? = null

    init {
        ServiceLocator.init(ServiceLocator.context())
        viewModelScope.launch {
            runCatching { projects.ensure(PROJECT_ID, "چت اصلی") }
            projects.observeMessages(PROJECT_ID).collect { list ->
                _state.value = _state.value.copy(messages = list)
            }
        }
        viewModelScope.launch {
            settings.state.collect { s ->
                _state.value = _state.value.copy(
                    model = s.model,
                    mode = s.mode,
                    language = s.language,
                    gatewayReady = s.configured,
                )
            }
        }
        viewModelScope.launch {
            ServiceLocator.todos.collect { list -> _state.value = _state.value.copy(todos = list) }
        }
    }

    fun attachImage(dataUri: String) {
        _state.value = _state.value.copy(attachments = (_state.value.attachments + dataUri).take(4))
    }

    fun clearAttachments() {
        _state.value = _state.value.copy(attachments = emptyList())
    }

    fun dismissError() {
        _state.value = _state.value.copy(error = null, notice = null, help = null)
    }

    fun setModel(id: String) = viewModelScope.launch { settings.setModel(id) }
    fun setMode(mode: AgentMode) = viewModelScope.launch { settings.setMode(mode) }
    fun setLanguage(language: ReplyLanguage) = viewModelScope.launch { settings.setLanguage(language) }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty()) return

        if (text.startsWith("/")) {
            handleSlash(text)
            return
        }

        if (!settings.state.value.configured) {
            _state.value = _state.value.copy(
                error = "گیت‌وی تنظیم نشده است. در «تنظیمات» آدرس Worker و توکن را وارد کن (راهنمای گیت‌وی در gateway/README-FA.md).",
            )
            return
        }
        if (runJob?.isActive == true) {
            _state.value = _state.value.copy(notice = "یک درخواست در حال اجراست؛ اول «توقف» را بزن.")
            return
        }

        val attachments = _state.value.attachments
        val prompt = text
        runJob = viewModelScope.launch {
            projects.ensure(PROJECT_ID, "چت اصلی")
            projects.addMessage(
                ChatMessage(
                    projectId = PROJECT_ID, role = Role.USER, content = prompt,
                    images = attachments, mode = settings.state.value.mode,
                ),
            )
            _state.value = _state.value.copy(
                running = true, streaming = "", toolFeed = emptyList(), error = null,
                notice = null, attachments = emptyList(),
            )
            var collected = ""
            var images = emptyList<String>()
            engine.run(
                AgentRunRequest(
                    projectId = PROJECT_ID,
                    prompt = prompt,
                    model = settings.state.value.model,
                    mode = settings.state.value.mode,
                    language = settings.state.value.language,
                    history = projects.lastMessages(PROJECT_ID, 16).dropLast(1),
                    memory = ServiceLocator.memory().read(),
                    attachedImages = attachments,
                    planOnly = settings.state.value.mode == AgentMode.PLAN,
                    useTools = settings.state.value.useTools,
                ),
            ).collect { event ->
                when (event) {
                    is AgentEvent.Delta -> {
                        collected += event.text
                        _state.value = _state.value.copy(streaming = collected)
                    }
                    is AgentEvent.Phase -> _state.value = _state.value.copy(phase = event.detail.ifBlank { event.phase })
                    is AgentEvent.ToolStarted -> _state.value = _state.value.copy(
                        toolFeed = _state.value.toolFeed + "▸ ${event.call.name} ${summarize(event.call.arguments)}",
                    )
                    is AgentEvent.ToolFinished -> {
                        if (event.result.images.isNotEmpty()) images = images + event.result.images
                        _state.value = _state.value.copy(
                            toolFeed = _state.value.toolFeed +
                                (if (event.result.ok) "  ✔ ${event.result.name}" else "  ✖ ${event.result.name}: ${event.result.output.take(120)}"),
                        )
                    }
                    is AgentEvent.Todos -> _state.value = _state.value.copy(todos = event.items)
                    is AgentEvent.Notice -> _state.value = _state.value.copy(notice = event.text)
                    is AgentEvent.Failure -> _state.value = _state.value.copy(
                        error = listOfNotNull(event.message, event.hint).joinToString("\n"),
                    )
                    is AgentEvent.Finished -> {
                        val body = event.text.ifBlank { collected }
                        if (body.isNotBlank()) {
                            projects.addMessage(
                                ChatMessage(
                                    projectId = PROJECT_ID, role = Role.ASSISTANT, content = body,
                                    images = images, mode = settings.state.value.mode,
                                ),
                            )
                        }
                        _state.value = _state.value.copy(streaming = "", running = false)
                    }
                }
            }
            _state.value = _state.value.copy(running = false, streaming = "")
        }
    }

    fun stop() {
        runJob?.cancel()
        val partial = _state.value.streaming
        if (partial.isNotBlank()) {
            viewModelScope.launch {
                projects.addMessage(
                    ChatMessage(projectId = PROJECT_ID, role = Role.ASSISTANT, content = partial + "\n\n(متوقف شد)"),
                )
            }
        }
        _state.value = _state.value.copy(running = false, streaming = "", notice = "متوقف شد.")
    }

    fun newChat() = viewModelScope.launch {
        projects.clearMessages(PROJECT_ID)
        _state.value = _state.value.copy(streaming = "", toolFeed = emptyList(), notice = "چت تازه شد.")
    }

    fun exportJson(): String {
        val list = _state.value.messages
        val sb = StringBuilder("[\n")
        list.forEachIndexed { i, m ->
            sb.append("  {\"role\": \"").append(m.role.name.lowercase()).append("\", \"content\": ")
                .append(kotlinx.serialization.json.JsonPrimitive(m.content)).append("}")
            if (i != list.lastIndex) sb.append(',')
            sb.append('\n')
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun handleSlash(text: String) {
        when (val cmd = SlashCommands.parse(text)) {
            is SlashCommand.Help -> _state.value = _state.value.copy(help = SlashCommands.helpText())
            is SlashCommand.NewChat -> newChat()
            is SlashCommand.Mode -> viewModelScope.launch { settings.setMode(cmd.mode) }
            is SlashCommand.Model -> {
                if (ModelCatalog.models.any { it.id == cmd.id }) setModel(cmd.id)
                else _state.value = _state.value.copy(error = "مدل ناشناخته: ${cmd.id}")
            }
            is SlashCommand.Shell -> {
                val command = cmd.command
                viewModelScope.launch {
                    val result = ServiceLocator.shell().run(command, 20_000)
                    _state.value = _state.value.copy(
                        notice = (if (result.blocked) "مسدود: " else "خروجی ${result.exitCode}: ") +
                            (result.stdout.ifBlank { result.stderr }).take(1500),
                    )
                }
            }
            is SlashCommand.Export -> {
                val json = exportJson()
                _state.value = _state.value.copy(notice = "JSON آماده است (${json.length} کاراکتر). از آزمایشگاه ذخیره کن.")
            }
            is SlashCommand.CodeTab -> _state.value = _state.value.copy(notice = "تب «کد» را باز کن.")
            is SlashCommand.Unknown -> _state.value = _state.value.copy(error = "دستور ناشناخته: $text\n\n${SlashCommands.helpText()}")
            null -> Unit
        }
    }

    private fun summarize(args: kotlinx.serialization.json.JsonObject): String = args.entries
        .joinToString(", ") { (k, v) -> "$k=${v.toString().take(60)}" }
        .take(160)

    companion object {
        const val PROJECT_ID = "chat-main"
    }
}
