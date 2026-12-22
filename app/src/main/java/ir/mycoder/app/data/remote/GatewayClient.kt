package ir.mycoder.app.data.remote

import ir.mycoder.app.data.repo.SettingsRepository
import ir.mycoder.app.domain.model.ChatTurn
import ir.mycoder.app.domain.model.ToolCall
import ir.mycoder.app.domain.port.ChatSpec
import ir.mycoder.app.domain.port.ModelEvent
import ir.mycoder.app.domain.port.ModelGatewayPort
import ir.mycoder.app.domain.tools.ToolCallCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * HTTPS client for the MyCoder gateway (see gateway/worker.js).
 *
 * The APK holds no upstream provider key and no shared gateway password: it only sends
 * `Authorization: Bearer <token>` with the token the user pasted into Settings, which is
 * stored in the Keystore-backed SecretStore.
 *
 * Wire format (server sent events):
 *   data: {"delta":"text"}
 *   data: {"tool_calls":[{"id":"..","name":"..","arguments":{..}}]}
 *   data: [DONE]
 */
class GatewayClient(
    private val settings: SettingsRepository,
) : ModelGatewayPort {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    override suspend fun health(): Boolean {
        val base = settings.state.value.gatewayUrl
        if (!base.startsWith("https://")) return false
        return try {
            val req = Request.Builder().url("$base/v1/health").header("Authorization", bearer()).get().build()
            http.newCall(req).execute().use { it.isSuccessful }
        } catch (t: Throwable) {
            false
        }
    }

    override fun stream(spec: ChatSpec): Flow<ModelEvent> = flow {
        val base = settings.state.value.gatewayUrl
        if (!base.startsWith("https://")) {
            emit(ModelEvent.Failed("آدرس گیت‌وی تنظیم نشده است (تنظیمات ← گیت‌وی)."))
            return@flow
        }
        val body = chatBody(spec).toString()
        val request = Request.Builder()
            .url("$base/v1/chat")
            .header("Authorization", bearer())
            .header("Accept", "text/event-stream")
            .header("Content-Type", "application/json")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()

        var response: Response? = null
        try {
            response = http.newCall(request).execute()
            if (!response.isSuccessful) {
                val err = response.body?.string().orEmpty().take(300)
                emit(ModelEvent.Failed("HTTP ${response.code} از گیت‌وی: $err"))
                return@flow
            }
            val source = response.body?.source() ?: run {
                emit(ModelEvent.Failed("پاسخ خالی از گیت‌وی"))
                return@flow
            }
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (line.isBlank()) continue
                if (!line.startsWith("data:")) continue
                val payload = line.removePrefix("data:").trim()
                if (payload == "[DONE]") break
                emit(parseChunk(payload))
            }
            emit(ModelEvent.Done)
        } catch (e: IOException) {
            emit(ModelEvent.Failed("اتصال به گیت‌وی برقرار نشد: ${e.message}"))
        } catch (t: Throwable) {
            emit(ModelEvent.Failed(t.message ?: "خطای نامشخص در استریم"))
        } finally {
            runCatching { response?.close() }
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun image(prompt: String, referenceDataUris: List<String>): String? {
        val base = settings.state.value.gatewayUrl
        if (!base.startsWith("https://")) return null
        val body = buildJsonObject {
            put("prompt", prompt)
            putJsonArray("images") { referenceDataUris.take(2).forEach { add(JsonPrimitive(it)) } }
        }.toString()
        return try {
            val req = Request.Builder()
                .url("$base/v1/image")
                .header("Authorization", bearer())
                .post(body.toRequestBody(JSON_MEDIA))
                .build()
            http.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) null else extractImage(text)
            }
        } catch (t: Throwable) {
            null
        }
    }

    private fun parseChunk(payload: String): ModelEvent {
        val element = runCatching { json.parseToJsonElement(payload) }.getOrNull()
        val obj = element as? JsonObject ?: return ModelEvent.Delta(payload)
        (obj["tool_calls"] as? JsonArray)?.let { arr ->
            val calls = arr.mapNotNull { raw ->
                val o = raw as? JsonObject ?: return@mapNotNull null
                val name = (o["name"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                val args = o["arguments"] as? JsonObject ?: buildJsonObject { }
                val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: "call_${name}"
                ToolCall(id, name, args)
            }
            if (calls.isNotEmpty()) return ModelEvent.ToolCalls(calls)
        }
        val text = (obj["delta"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["content"] as? JsonPrimitive)?.contentOrNull
            ?: (obj["text"] as? JsonPrimitive)?.contentOrNull
            ?: ""
        (obj["error"] as? JsonPrimitive)?.contentOrNull?.let { if (it.isNotBlank()) return ModelEvent.Failed(it) }
        return ModelEvent.Delta(text)
    }

    private fun extractImage(body: String): String? {
        val element = runCatching { json.parseToJsonElement(body) }.getOrNull() ?: return null
        val obj = element as? JsonObject ?: return null
        (obj["image"] as? JsonPrimitive)?.contentOrNull?.let { if (it.isNotBlank()) return it }
        (obj["b64_json"] as? JsonPrimitive)?.contentOrNull?.let { return "data:image/png;base64,$it" }
        val data = obj["data"] as? JsonArray
        val first = data?.firstOrNull() as? JsonObject
        (first?.get("b64_json") as? JsonPrimitive)?.contentOrNull?.let { return "data:image/png;base64,$it" }
        (first?.get("url") as? JsonPrimitive)?.contentOrNull?.let { return it }
        return null
    }

    private fun chatBody(spec: ChatSpec): JsonObject = buildJsonObject {
        put("model", spec.model)
        put("stream", true)
        put("system", spec.system)
        putJsonArray("messages") {
            spec.turns.forEach { turn -> add(turn.toJson()) }
        }
        if (spec.tools.isNotEmpty()) {
            putJsonArray("tools") {
                spec.tools.forEach { t -> add(t.jsonSchema()) }
            }
            put("tool_choice", "auto")
        }
    }

    private fun ChatTurn.toJson(): JsonObject = buildJsonObject {
        put("role", role)
        if (imageDataUris.isEmpty()) {
            put("content", content)
        } else {
            putJsonArray("content") {
                add(buildJsonObject {
                    put("type", "text")
                    put("text", content)
                })
                imageDataUris.take(6).forEach { uri ->
                    add(buildJsonObject {
                        put("type", "image_url")
                        put("image_url", buildJsonObject { put("url", uri) })
                    })
                }
            }
        }
    }

    private fun bearer(): String = "Bearer ${settings.token()}"

    /** Exposed for the Settings screen: same contract, used for a quick self-test. */
    fun specsPreview(specs: List<ir.mycoder.app.domain.tools.ToolSpec>): String = ToolCallCodec.specsToJson(specs)

    private companion object {
        val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
