package ir.mycoder.app.data.repo

import ir.mycoder.app.data.local.PrefDao
import ir.mycoder.app.data.local.PrefEntity
import ir.mycoder.app.data.security.SecretStore
import ir.mycoder.app.domain.model.AgentMode
import ir.mycoder.app.domain.model.ModelCatalog
import ir.mycoder.app.domain.model.ReplyLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val gatewayUrl: String,
    val hasToken: Boolean,
    val model: String,
    val mode: AgentMode,
    val language: ReplyLanguage,
    val useTools: Boolean,
    val workspaceUri: String?,
    val shellEnabled: Boolean,
    val browserEnabled: Boolean,
) {
    val configured: Boolean get() = gatewayUrl.startsWith("https://") && hasToken
}

class SettingsRepository(
    private val prefs: PrefDao,
    private val secrets: SecretStore,
    private val defaultGateway: String,
) {

    private val _state = MutableStateFlow(
        AppSettings(
            gatewayUrl = secrets.gatewayUrl.ifBlank { defaultGateway },
            hasToken = secrets.token.isNotBlank(),
            model = ModelCatalog.default,
            mode = AgentMode.BUILD,
            language = ReplyLanguage.FA,
            useTools = true,
            workspaceUri = null,
            shellEnabled = true,
            browserEnabled = true,
        ),
    )
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    suspend fun load() {
        val stored = prefs.all().associate { it.key to it.value }
        val gateway = secrets.gatewayUrl.ifBlank { stored[K_GATEWAY] ?: defaultGateway }
        _state.value = AppSettings(
            gatewayUrl = gateway,
            hasToken = secrets.token.isNotBlank(),
            model = stored[K_MODEL] ?: ModelCatalog.default,
            mode = runCatching { AgentMode.valueOf(stored[K_MODE] ?: "BUILD") }.getOrDefault(AgentMode.BUILD),
            language = ReplyLanguage.of(stored[K_LANG]),
            useTools = (stored[K_TOOLS] ?: "true").toBooleanStrictOrNull() ?: true,
            workspaceUri = stored[K_WORKSPACE]?.takeIf { it.isNotBlank() },
            shellEnabled = (stored[K_SHELL] ?: "true").toBooleanStrictOrNull() ?: true,
            browserEnabled = (stored[K_BROWSER] ?: "true").toBooleanStrictOrNull() ?: true,
        )
    }

    private suspend fun put(key: String, value: String) = prefs.put(PrefEntity(key, value))

    suspend fun setGateway(url: String) {
        secrets.gatewayUrl = url
        put(K_GATEWAY, secrets.gatewayUrl)
        _state.value = _state.value.copy(gatewayUrl = secrets.gatewayUrl)
    }

    suspend fun setToken(token: String) {
        secrets.token = token
        _state.value = _state.value.copy(hasToken = token.isNotBlank())
    }

    suspend fun setModel(id: String) {
        put(K_MODEL, id)
        _state.value = _state.value.copy(model = id)
    }

    suspend fun setMode(mode: AgentMode) {
        put(K_MODE, mode.name)
        _state.value = _state.value.copy(mode = mode)
    }

    suspend fun setLanguage(language: ReplyLanguage) {
        put(K_LANG, language.code)
        _state.value = _state.value.copy(language = language)
    }

    suspend fun setUseTools(on: Boolean) {
        put(K_TOOLS, on.toString())
        _state.value = _state.value.copy(useTools = on)
    }

    suspend fun setWorkspace(uri: String?) {
        put(K_WORKSPACE, uri ?: "")
        _state.value = _state.value.copy(workspaceUri = uri)
    }

    suspend fun setShellEnabled(on: Boolean) {
        put(K_SHELL, on.toString())
        _state.value = _state.value.copy(shellEnabled = on)
    }

    suspend fun setBrowserEnabled(on: Boolean) {
        put(K_BROWSER, on.toString())
        _state.value = _state.value.copy(browserEnabled = on)
    }

    fun token(): String = secrets.token

    private companion object {
        const val K_GATEWAY = "gateway"
        const val K_MODEL = "model"
        const val K_MODE = "cl_mode"
        const val K_LANG = "lang"
        const val K_TOOLS = "use_tools"
        const val K_WORKSPACE = "workspace_uri"
        const val K_SHELL = "shell_enabled"
        const val K_BROWSER = "browser_enabled"
    }
}
