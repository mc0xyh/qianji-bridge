package com.mc0xy.qianjibridge.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * models.dev 数据模型（只取需要的字段，未知字段忽略）。
 * 数据源：https://models.dev/api.json
 */
@Serializable
data class ModelsDevModel(
    val id: String,
    val name: String? = null,
    val attachment: Boolean? = null,
    val modalities: ModelsDevModalities? = null,
)

@Serializable
data class ModelsDevModalities(
    val input: List<String> = emptyList(),
    val output: List<String> = emptyList(),
)

@Serializable
data class ModelsDevProvider(
    val id: String? = null,
    val name: String? = null,
    val doc: String? = null,
    val models: Map<String, ModelsDevModel> = emptyMap(),
)

@Serializable
private data class FallbackSnapshot(
    val fetched: String? = null,
    val providers: Map<String, ModelsDevProvider> = emptyMap(),
)

object ModelsDevRepository {

    const val API_URL = "https://models.dev/api.json"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun cacheFile(context: Context) = File(context.filesDir, "models_dev_cache.json")

    /** 内存级解析缓存：避免每次进入选择页都重复读盘 + 解析大 JSON */
    @Volatile
    private var memoryCache: List<ModelsDevProvider>? = null

    /**
     * 获取提供商快照。优先读内存缓存；无内存缓存时读磁盘缓存；
     * force 或无缓存时从 models.dev 拉取；网络失败时回退到 assets 内置快照（离线兜底）。
     */
    suspend fun snapshot(context: Context, force: Boolean = false): Result<List<ModelsDevProvider>> =
        withContext(Dispatchers.IO) {
            val mem = memoryCache
            if (!force && mem != null) return@withContext Result.success(mem)

            val cache = cacheFile(context)
            val fromCache = runCatching {
                if (cache.exists()) decodeAny(cache.readText()) else null
            }.getOrNull()

            val result = if (!force && fromCache != null) {
                Result.success(fromCache)
            } else {
                runCatching {
                    val text = client.newCall(
                        okhttp3.Request.Builder().url(API_URL).build()
                    ).execute().use { resp ->
                        check(resp.isSuccessful) { "HTTP ${resp.code}" }
                        resp.body?.string().orEmpty()
                    }
                    val providers = decodeAny(text)
                    cache.writeText(text)
                    providers
                }.recoverCatching { e ->
                    // 网络失败：回退到内置快照
                    val asset = context.assets.open("models_dev_fallback.json").use { it.readBytes().decodeToString() }
                    json.decodeFromString<FallbackSnapshot>(asset).providers
                        .map { (id, p) -> p.copy(id = p.id ?: id) }
                }
            }

            result.mapCatching { providers ->
                providers
                    .filter { it.models.isNotEmpty() }
                    .sortedBy { it.name?.lowercase() ?: it.id?.lowercase().orEmpty() }
                    .also { memoryCache = it }
            }
        }

    private fun decodeAny(text: String): List<ModelsDevProvider> {
        val root = json.parseToJsonElement(text)
        return if (root is kotlinx.serialization.json.JsonObject) {
            json.decodeFromString<Map<String, ModelsDevProvider>>(text)
                .map { (id, p) -> p.copy(id = p.id ?: id) }
        } else {
            json.decodeFromString<FallbackSnapshot>(text).providers
                .map { (id, p) -> p.copy(id = p.id ?: id) }
        }
    }

    /** 支持图片输入的模型（保留供调用方按需过滤） */
    fun supportsImage(model: ModelsDevModel): Boolean =
        model.modalities?.input?.contains("image") == true || model.attachment == true

    /**
     * 批量判定模型列表的视觉能力（modelId -> true=支持图片 / false=确认不支持 / null=models.dev 未收录）。
     * 先精确匹配，再尝试去掉网关前缀（'/' 后段）匹配，最后退化为包含匹配。
     */
    fun resolveVisionSupport(
        providers: List<ModelsDevProvider>,
        modelIds: List<String>,
    ): Map<String, Boolean?> {
        if (providers.isEmpty() || modelIds.isEmpty()) return emptyMap()
        val exactIndex = HashMap<String, Boolean>()
        val entries = ArrayList<Pair<String, Boolean>>()
        providers.forEach { p ->
            p.models.forEach { (key, m) ->
                val v = supportsImage(m)
                val lower = key.lowercase()
                exactIndex[lower] = (exactIndex[lower] == true) || v
                entries.add(lower to v)
            }
        }
        return modelIds.associateWith { rawId ->
            val id = rawId.trim().lowercase()
            if (id.isEmpty()) return@associateWith null
            exactIndex[id]?.let { return@associateWith it }
            val afterSlash = id.substringAfterLast('/', "")
            if (afterSlash.isNotEmpty() && afterSlash != id) {
                exactIndex[afterSlash]?.let { return@associateWith it }
            }
            val fuzzy = entries.filter { (k, _) ->
                k.contains(id) || (afterSlash.length >= 4 && k.contains(afterSlash))
            }
            if (fuzzy.isEmpty()) null else fuzzy.any { it.second }
        }
    }

    /**
     * 视觉能力预检：在 models.dev 全量数据中查找该模型 ID，
     * 若能找到且所有匹配项都不支持图片输入，返回阻断原因（含模型名）；
     * 找不到（自定义网关模型）或数据不可用时返回 null，不阻断。
     */
    suspend fun nonVisionReason(context: Context, modelId: String): String? =
        withContext(Dispatchers.IO) {
            val providers = runCatching { snapshot(context).getOrNull() }.getOrNull() ?: return@withContext null
            val id = modelId.trim()
            if (id.isEmpty()) return@withContext null
            val supported = resolveVisionSupport(providers, listOf(id))[id]
            if (supported == false) {
                "所选模型「$modelId」不支持图片输入（据 models.dev 数据），请更换视觉模型后再分享识别"
            } else {
                null
            }
        }

    /** lobehub 图标地址（优先彩色版 -color.svg，未提供彩色版时回退单色 .svg） */
    fun iconUrl(providerId: String): String = lobeHubColorIcon(providerId)

    /** 单色版回退地址 */
    fun iconFallbackUrl(providerId: String): String = lobeHubIcon(providerId)

    /** 模型图标：按模型 ID 关键词匹配 lobehub 彩色图标，未命中回退到服务商图标 */
    fun modelIconUrl(modelId: String, providerId: String): String {
        val id = resolveModelIconId(modelId, providerId)
        return lobeHubColorIcon(id)
    }

    /** 模型图标单色版回退地址 */
    fun modelIconFallbackUrl(modelId: String, providerId: String): String {
        val id = resolveModelIconId(modelId, providerId)
        return lobeHubIcon(id)
    }

    private fun resolveModelIconId(modelId: String, providerId: String): String {
        val lower = modelId.lowercase()
        val keywordHit = MODEL_ICON_KEYWORDS.firstOrNull { lower.contains(it.first) }?.second
        return keywordHit ?: LOBEHUB_ID_MAP[providerId] ?: providerId
    }

    private fun lobeHubColorIcon(lobehubId: String): String =
        "https://unpkg.com/@lobehub/icons-static-svg@latest/icons/$lobehubId-color.svg"

    private fun lobeHubIcon(lobehubId: String): String =
        "https://unpkg.com/@lobehub/icons-static-svg@latest/icons/$lobehubId.svg"

    /** 常见提供商的 OpenAI 兼容 API 地址建议 */
    fun suggestBaseUrl(providerId: String): String? = BASE_URL_SUGGESTIONS[providerId]

    private val LOBEHUB_ID_MAP = mapOf(
        "anthropic" to "claude",
        "google" to "gemini",
        "google-vertex" to "gemini",
        "zhipuai" to "zhipu",
        "zhipuai-coding-plan" to "zhipu",
        "moonshotai" to "moonshot",
        "moonshotai-cn" to "moonshot",
        "siliconflow" to "siliconcloud",
        "siliconflow-cn" to "siliconcloud",
        "alibaba" to "qwen",
        "alibaba-cn" to "qwen",
        "alibaba-coding-plan" to "qwen",
        "xai" to "grok",
        "mistral" to "mistral-ai",
        "togetherai" to "together",
        "fireworks-ai" to "fireworks",
        "openai" to "openai",
        "deepseek" to "deepseek",
    )

    /** 模型 ID 关键词 → lobehub 图标 id（顺序即优先级，特异性高的在前） */
    private val MODEL_ICON_KEYWORDS = listOf(
        "chatglm" to "zhipu",
        "glm" to "zhipu",
        "deepseek" to "deepseek",
        "claude" to "claude",
        "gemini" to "gemini",
        "gemma" to "gemma",
        "kimi" to "moonshot",
        "moonshot" to "moonshot",
        "qwq" to "qwen",
        "qvq" to "qwen",
        "qwen" to "qwen",
        "doubao" to "doubao",
        "ernie" to "wenxin",
        "hunyuan" to "hunyuan",
        "grok" to "grok",
        "mistral" to "mistral",
        "mixtral" to "mistral",
        "minimax" to "minimax",
        "abab" to "minimax",
        "baichuan" to "baichuan",
        "command" to "cohere",
        "llama" to "llama",
        "chatgpt" to "openai",
        "gpt" to "openai",
        "o1" to "openai",
        "o3" to "openai",
        "o4" to "openai",
        "step" to "step",
        "yi-" to "yi",
    )

    private val BASE_URL_SUGGESTIONS = mapOf(
        "openai" to "https://api.openai.com/v1",
        "anthropic" to "https://api.anthropic.com/v1",
        "google" to "https://generativelanguage.googleapis.com/v1beta/openai",
        "deepseek" to "https://api.deepseek.com/v1",
        "zhipuai" to "https://open.bigmodel.cn/api/paas/v4",
        "moonshotai" to "https://api.moonshot.cn/v1",
        "siliconflow" to "https://api.siliconflow.cn/v1",
        "siliconflow-cn" to "https://api.siliconflow.cn/v1",
        "alibaba" to "https://dashscope.aliyuncs.com/compatible-mode/v1",
        "alibaba-cn" to "https://dashscope.aliyuncs.com/compatible-mode/v1",
        "openrouter" to "https://openrouter.ai/api/v1",
        "xai" to "https://api.x.ai/v1",
        "mistral" to "https://api.mistral.ai/v1",
        "groq" to "https://api.groq.com/openai/v1",
        "minimax" to "https://api.minimax.chat/v1",
        "minimax-cn" to "https://api.minimax.chat/v1",
        "togetherai" to "https://api.together.xyz/v1",
        "fireworks-ai" to "https://api.fireworks.ai/inference/v1",
        "ollama" to "http://127.0.0.1:11434/v1",
        "modelscope" to "https://api-inference.modelscope.cn/v1",
    )
}
