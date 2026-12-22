package ir.mycoder.app.di

import android.content.Context
import ir.mycoder.app.data.fs.CommandShell
import ir.mycoder.app.data.fs.LocalWorkspace
import ir.mycoder.app.data.fs.SafBridge
import ir.mycoder.app.data.local.MyCoderDatabase
import ir.mycoder.app.data.remote.GatewayClient
import ir.mycoder.app.data.repo.FileRepository
import ir.mycoder.app.data.repo.MemoryRepository
import ir.mycoder.app.data.repo.ProjectRepository
import ir.mycoder.app.data.repo.SettingsRepository
import ir.mycoder.app.data.security.SecretStore
import ir.mycoder.app.data.web.BrowserController
import ir.mycoder.app.data.web.WebSearchRepository
import ir.mycoder.app.domain.agent.AgentEngine
import ir.mycoder.app.domain.port.ClockPort
import ir.mycoder.app.domain.tools.TodoSink
import ir.mycoder.app.domain.tools.ToolRuntime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Tiny manual DI container: the only place that wires the graph, so the UI never builds
 * network/file/agent objects itself.
 *
 * `GATEWAY_PLACEHOLDER` is intentionally a placeholder. The old build hard-coded
 * `LOCKED_WORKER="https://mycoder-api.polgj595.workers.dev"` plus a gateway password inside
 * the shipped HTML. Here the URL is user input (Settings) and the token lives in the
 * Keystore-backed SecretStore.
 */
object ServiceLocator : TodoSink {

    const val GATEWAY_PLACEHOLDER = "https://your-worker-name.your-subdomain.workers.dev"

    private var appContext: Context? = null

    private val _todos = MutableStateFlow<List<String>>(emptyList())
    val todos: StateFlow<List<String>> = _todos.asStateFlow()

    val clock: ClockPort = object : ClockPort {
        override fun now(): Long = System.currentTimeMillis()
    }

    private var settingsRepo: SettingsRepository? = null
    private var projectRepo: ProjectRepository? = null
    private var fileRepo: FileRepository? = null
    private var memoryRepo: MemoryRepository? = null
    private var workspaceStore: LocalWorkspace? = null
    private var shellStore: CommandShell? = null
    private var gatewayStore: GatewayClient? = null
    private var webStore: WebSearchRepository? = null
    private var browserStore: BrowserController? = null
    private var safStore: SafBridge? = null
    private var runtimeStore: ToolRuntime? = null
    private var engineStore: AgentEngine? = null

    @Synchronized
    fun init(context: Context) {
        if (settingsRepo != null) return
        val app = context.applicationContext
        appContext = app
        val db = MyCoderDatabase.open(app)
        val secrets = SecretStore(app)

        val settings = SettingsRepository(db.prefs(), secrets, GATEWAY_PLACEHOLDER)
        val workspace = LocalWorkspace(File(app.filesDir, "workspace"))
        val shell = CommandShell(File(workspace.rootPath)) { settings.state.value.shellEnabled }
        val gateway = GatewayClient(settings)
        val browser = BrowserController(app) { settings.state.value.browserEnabled }
        val memory = MemoryRepository(db.memories(), db.debug(), clock)
        val runtime = ToolRuntime(
            files = workspace,
            shell = shell,
            web = WebSearchRepository(),
            browser = browser,
            memory = memory,
            todoSink = this,
        )
        val engine = AgentEngine(
            gateway = gateway,
            files = workspace,
            runtime = runtime,
            memory = memory,
            clock = clock,
            todos = this,
        )

        settingsRepo = settings
        projectRepo = ProjectRepository(db.projects(), db.messages(), db.archives(), clock)
        fileRepo = FileRepository(db.files(), clock)
        memoryRepo = memory
        workspaceStore = workspace
        shellStore = shell
        gatewayStore = gateway
        webStore = WebSearchRepository()
        browserStore = browser
        safStore = SafBridge(app, workspace)
        runtimeStore = runtime
        engineStore = engine
    }

    override fun update(items: List<String>) {
        _todos.value = items
    }

    fun context(): Context = appContext ?: error("ServiceLocator.init not called")
    fun settings(): SettingsRepository = settingsRepo ?: error("ServiceLocator.init not called")
    fun projects(): ProjectRepository = projectRepo ?: error("ServiceLocator.init not called")
    fun fileRepo(): FileRepository = fileRepo ?: error("ServiceLocator.init not called")
    fun memory(): MemoryRepository = memoryRepo ?: error("ServiceLocator.init not called")
    fun workspace(): LocalWorkspace = workspaceStore ?: error("ServiceLocator.init not called")
    fun shell(): CommandShell = shellStore ?: error("ServiceLocator.init not called")
    fun gateway(): GatewayClient = gatewayStore ?: error("ServiceLocator.init not called")
    fun web(): WebSearchRepository = webStore ?: error("ServiceLocator.init not called")
    fun browser(): BrowserController = browserStore ?: error("ServiceLocator.init not called")
    fun saf(): SafBridge = safStore ?: error("ServiceLocator.init not called")
    fun runtime(): ToolRuntime = runtimeStore ?: error("ServiceLocator.init not called")
    fun engine(): AgentEngine = engineStore ?: error("ServiceLocator.init not called")

    fun gatewayIsPlaceholder(): Boolean =
        settings().state.value.gatewayUrl.contains("your-worker-name")
}
