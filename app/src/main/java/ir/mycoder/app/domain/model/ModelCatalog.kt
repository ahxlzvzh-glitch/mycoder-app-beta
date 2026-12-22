package ir.mycoder.app.domain.model

/**
 * Model catalogue. Ids are the ones the gateway understands; the app never holds an
 * upstream API key. "vision" mirrors the old VISION_MODELS set so we only attach
 * screenshots when the selected model can actually read them.
 */
object ModelCatalog {

    val models: List<ModelInfo> = listOf(
        ModelInfo("claude-opus-4.5", "Claude Opus 4.5", vision = true),
        ModelInfo("claude-sonnet-4.5", "Claude Sonnet 4.5", vision = true),
        ModelInfo("claude-haiku-5.5", "Claude Haiku 5.5", vision = true),
        ModelInfo("gpt-6.2-astra", "GPT 6.2 Astra", vision = true),
        ModelInfo("gpt-6-luna", "GPT 6 Luna", vision = true),
        ModelInfo("gpt-6.2-sol", "GPT 6.2 Sol", vision = true),
        ModelInfo("grok-4.7", "Grok 4.7", vision = true),
        ModelInfo("grok-4.6", "Grok 4.6", vision = true),
        ModelInfo("gemini-3.0-pro", "Gemini 3.0 Pro", vision = true),
        ModelInfo("deepseek-v4-flash-vision-exp", "DeepSeek V4 Flash Vision", vision = true),
        ModelInfo("qwen3.8-max", "Qwen 3.8 Max", vision = true),
        ModelInfo("kimi-k3", "Kimi K3", vision = true),
        ModelInfo("glm-5.3", "GLM 5.3", vision = true),
        ModelInfo("glm-5.3-flash", "GLM 5.3 Flash"),
        ModelInfo("mimo-v2.6-pro", "MiMo v2.6 Pro", vision = true),
        ModelInfo("mimo-v2.6-flash", "MiMo v2.6 Flash", vision = true),
        ModelInfo("@cf/meta/llama-3.1-8b-instruct", "Llama 3.1 8B (CF)"),
        ModelInfo("@cf/google/gemma-3-12b-it", "Gemma 3 12B (CF)"),
    )

    val default: String = "claude-sonnet-4.5"

    private val visionIds = models.filter { it.vision }.map { it.id }.toSet()

    fun sees(id: String?): Boolean = visionIds.contains(id ?: "")

    fun label(id: String?): String = models.firstOrNull { it.id == id }?.label ?: (id ?: "?")
}
