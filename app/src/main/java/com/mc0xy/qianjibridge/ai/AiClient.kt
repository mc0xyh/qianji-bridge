package com.mc0xy.qianjibridge.ai

import com.mc0xy.qianjibridge.data.AppSettings
import com.mc0xy.qianjibridge.data.TokenUsage
import com.mc0xy.qianjibridge.qianji.Bill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.TimeUnit

/** AI 提取结果 */
@Serializable
data class AiExtraction(
    val type: String? = null,
    val money: JsonElement? = null,
    val time: String? = null,
    val remark: String? = null,
    val catename: String? = null,
    val accountname: String? = null,
    @SerialName("accountname2") val accountName2: String? = null,
    val fee: JsonElement? = null,
    val coupon: JsonElement? = null,
    val tags: List<String> = emptyList(),
    /** 模型判定图片不是账单时输出的错误标记 */
    val error: String? = null,
)

/** AI 分析完整结果：账单 + 原始返回 + token 用量 */
data class AiAnalysis(
    val bill: Bill,
    val rawContent: String,
    val usage: com.mc0xy.qianjibridge.data.TokenUsage?,
    /**
     * 图片疑似未被模型接收：prompt tokens 远小于一张真实图片的计费量级
     * （服务端静默剥掉图片内容的典型特征），此时模型输出必然是编造。
     */
    val imageSuspect: Boolean = false,
)

object AiClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /** 内置基础提示词（不含清单与优惠券规则注入），「编辑完整提示词」恢复默认时使用 */
    internal val PROMPT = """
        你是记账信息提取助手。请仔细查看这张图片（可能是支付/收款截图、账单明细、购物小票或转账记录），提取账单信息。
        只输出一个 JSON 对象，不要输出任何其他文字、解释或 markdown 代码块标记。格式：
        {"type":"expense|income|transfer|repayment|reimburse","money":金额数字,"time":"yyyy-MM-dd HH:mm:ss 或 null","remark":"简短备注","catename":"分类","accountname":"支付账户","accountname2":"转入账户（仅转账）","fee":手续费或 null,"coupon":优惠抵扣金额或 null,"tags":["标签"]}
        规则：
        0. 防编造（最重要）：只提取图片中【真实可见】的信息。图中不存在或看不清的字段一律输出 null，严禁根据常识猜测或编造金额、商户、时间、分类。宁可留空，不可编造。
        0.1 若图片不是支付/收款/账单/转账/小票类截图，输出 {"error":"not_bill"}，其余字段全为 null。
        1. type：普通消费=expense，收入/收款=income，转账=transfer，信用卡还款=repayment，报销=reimburse。
        2. money 必须是图片中实际显示的金额数字（去掉货币符号、负号和千分位逗号），这是最重要的字段；图片中完全没有金额时输出 null。
        3. time 为图片中显示的交易时间，原图没有时间时输出 null，不要用当前时间代替。
        4. catename 按图片中的消费内容给出分类建议（如：餐饮、交通、购物、咖啡、话费、房租、工资、红包、日用）。转账/还款不需要分类，输出 null。catename 支持一二级分类，一二级之间用 /::/ 分隔（如 三餐/::/午餐）；若下方给出了分类清单，必须从清单中原样选择。
        5. accountname 为图片中显示的支付渠道（如：微信支付、支付宝、某银行），图片没显示时为 null。转账/还款时 accountname 为转出账户，accountname2 为转入账户；若带手续费，money 必须为【含手续费】的总转出金额，fee 为手续费数字（无手续费则为 null）。
        6. tags 恒为空数组。
    """.trimIndent()

    /**
     * 组装 system prompt。
     * 用户自定义的完整提示词（customPrompt 非空）整体生效、不再追加注入——
     * 编辑器预填的是当前完整生效文本，用户保存什么就发什么；
     * 留空则使用内置默认 + 优惠券规则与分类/账户清单自动注入。
     */
    fun buildSystemPrompt(settings: com.mc0xy.qianjibridge.data.AppSettings): String {
        settings.customPrompt.trim().takeIf { it.isNotEmpty() }?.let { return it }
        return defaultFullSystemPrompt(settings)
    }

    /** 默认完整提示词 = 内置基础提示词 + 优惠券规则 + 清单注入（编辑器预填与「恢复默认」的基准） */
    fun defaultFullSystemPrompt(settings: com.mc0xy.qianjibridge.data.AppSettings): String =
        PROMPT + buildExtras(settings)

    private fun buildExtras(settings: com.mc0xy.qianjibridge.data.AppSettings): String = buildString {
        var nextNum = 7
        if (settings.recognizeCoupon) {
            append("\n${nextNum++}. coupon 为优惠抵扣金额（红包/满减/折扣实际抵掉的金额），必须是纯数字，无优惠时为 null。注意：钱迹规定 money 必须【包含】coupon（如原价 25、红包抵扣 5、实付 20，应输出 money:25, coupon:5），且 coupon 必须 <= money；若存在 fee 则 coupon 输出 null。")
        } else {
            append("\n${nextNum++}. 不要提取优惠券/满减信息：coupon 恒为 null，money 直接取实付金额。")
        }
        if (settings.customCategories.isNotEmpty()) {
            append("\n${nextNum++}. catename 必须从以下钱迹分类中选择（原样输出其中一个）：")
            append(settings.customCategories.joinToString("、"))
        }
        if (settings.customAccounts.isNotEmpty()) {
            append("\n${nextNum++}. accountname（以及转账时的 accountname2）必须从以下钱迹资产中选择（原样输出其中一个）：")
            append(settings.customAccounts.joinToString("、"))
        }
    }

    /**
     * 构建视觉识别请求体（独立函数以便单元测试验证图片确实在请求中）。
     */
    internal fun buildVisionPayload(
        model: String,
        imageBase64: String,
        systemPrompt: String?,
        reasoningEffort: String?,
        imageMime: String = "image/jpeg",
    ): JsonObject = buildJsonObject {
        put("model", model)
        // 推理模型（reasoning_effort 非空）通常不接受自定义 temperature，避免 400
        if (reasoningEffort.isNullOrBlank()) {
            put("temperature", 0.1)
        } else {
            put("reasoning_effort", reasoningEffort)
        }
        put("messages", buildJsonArray {
            add(buildJsonObject {
                put("role", "system")
                put("content", systemPrompt?.takeIf { it.isNotBlank() } ?: PROMPT)
            })
            add(buildJsonObject {
                put("role", "user")
                put("content", buildJsonArray {
                    add(buildJsonObject {
                        put("type", "text")
                        put("text", "请分析这张图片并输出账单 JSON。")
                    })
                    add(buildJsonObject {
                        put("type", "image_url")
                        put("image_url", buildJsonObject {
                            put("url", "data:$imageMime;base64,$imageBase64")
                        })
                    })
                })
            })
        })
    }

    /** 调用 OpenAI 兼容接口做图片识别，返回账单 + 原始返回 + 用量 */
    suspend fun analyzeBill(
        baseUrl: String,
        apiKey: String,
        model: String,
        imageBase64: String,
        systemPrompt: String? = null,
        reasoningEffort: String? = null,
        imageKb: Int = 0,
        imageMime: String = "image/jpeg",
    ): Result<AiAnalysis> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildVisionPayload(model, imageBase64, systemPrompt, reasoningEffort, imageMime)

                val request = Request.Builder()
                    .url(normalizeBaseUrl(baseUrl) + "/chat/completions")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                    .post(
                        payload.toString().toByteArray(Charsets.UTF_8)
                            .toRequestBody("application/json; charset=utf-8".toMediaType())
                    )
                    .build()

                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    check(resp.isSuccessful) { "接口返回 HTTP ${resp.code}：${body.take(200)}" }
                    extractAll(body, imageKb)
                }
            }
        }

    /** 视觉自检探针结果 */
    data class VisionProbe(
        val reply: String,
        val promptTokens: Int,
        val totalTokens: Int,
    )

    /**
     * 视觉自检：用内置测试图（含已知金额 88.50）调用当前配置的模型，
     * 直接验证「图片是否真的被模型看到」。若模型没读图，会凭空回答或报错，
     * 且 prompt tokens 会异常偏低——这是判断服务商是否剥离图片的硬证据。
     */
    suspend fun visionProbe(
        baseUrl: String,
        apiKey: String,
        model: String,
        imageBase64: String,
        reasoningEffort: String? = null,
    ): Result<VisionProbe> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("model", model)
                    if (reasoningEffort.isNullOrBlank()) {
                        put("temperature", 0.1)
                        put("max_tokens", 256)
                    } else {
                        put("reasoning_effort", reasoningEffort)
                        // 推理模型思考过程会消耗输出 token，留足余量避免 content 被截断为空
                        put("max_tokens", 512)
                    }
                    put("messages", buildJsonArray {
                        add(buildJsonObject {
                            put("role", "user")
                            put("content", buildJsonArray {
                                add(buildJsonObject {
                                    put("type", "text")
                                    put("text", "What is the numeric amount printed in this image? Reply with the number only, nothing else.")
                                })
                                add(buildJsonObject {
                                    put("type", "image_url")
                                    put("image_url", buildJsonObject {
                                        put("url", "data:image/png;base64,$imageBase64")
                                    })
                                })
                            })
                        })
                    })
                }
                val request = Request.Builder()
                    .url(normalizeBaseUrl(baseUrl) + "/chat/completions")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                    .post(
                        payload.toString().toByteArray(Charsets.UTF_8)
                            .toRequestBody("application/json; charset=utf-8".toMediaType())
                    )
                    .build()
                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    check(resp.isSuccessful) { "接口返回 HTTP ${resp.code}：${body.take(200)}" }
                    val root = json.parseToJsonElement(body) as? JsonObject
                        ?: throw IllegalStateException("响应不是 JSON")
                    val reply = (root["choices"]?.let {
                        json.decodeFromJsonElement(kotlinx.serialization.json.JsonArray.serializer(), it)
                    }?.firstOrNull() as? JsonObject)
                        ?.get("message")?.let { it as? JsonObject }
                        ?.get("content")?.let { c ->
                            when (c) {
                                is JsonPrimitive -> c.content
                                is kotlinx.serialization.json.JsonArray ->
                                    c.mapNotNull { (it as? JsonObject)?.get("text")?.let { t -> (t as? JsonPrimitive)?.content } }
                                        .joinToString("\n")
                                else -> ""
                            }
                        }.orEmpty()
                    val usage = (root["usage"] as? JsonObject)
                    VisionProbe(
                        reply = reply.trim(),
                        promptTokens = ((usage?.get("prompt_tokens") as? JsonPrimitive)?.content)?.toIntOrNull() ?: 0,
                        totalTokens = ((usage?.get("total_tokens") as? JsonPrimitive)?.content)?.toIntOrNull() ?: 0,
                    )
                }
            }
        }

    /** 测试连通性：GET {baseUrl}/models，区分成功/认证失败/地址可达 */
    suspend fun testConnection(baseUrl: String, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(normalizeBaseUrl(baseUrl) + "/models")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                    .get()
                    .build()
                client.newCall(request).execute().use { resp ->
                    when {
                        resp.isSuccessful -> {}
                        resp.code == 401 || resp.code == 403 ->
                            throw IllegalStateException("认证失败（HTTP ${resp.code}），请检查 API Key")
                        else ->
                            throw IllegalStateException("地址可达，但服务返回 HTTP ${resp.code}（部分服务商不支持 /models，可忽略）")
                    }
                }
                "连接成功"
            }
        }

    /** 拉取服务商的模型列表：GET {baseUrl}/models（OpenAI 兼容） */
    suspend fun fetchModels(baseUrl: String, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(normalizeBaseUrl(baseUrl) + "/models")
                    .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
                    .get()
                    .build()
                client.newCall(request).execute().use { resp ->
                    check(resp.isSuccessful) { "HTTP ${resp.code}" }
                    val body = resp.body?.string().orEmpty()
                    val root = json.parseToJsonElement(body) as? JsonObject
                    val data = root?.get("data") as? kotlinx.serialization.json.JsonArray
                    data?.mapNotNull { el ->
                        ((el as? JsonObject)?.get("id") as? JsonPrimitive)?.content
                    }.orEmpty().distinct().sorted()
                }
            }
        }

    private fun normalizeBaseUrl(baseUrl: String): String = baseUrl.trim().trimEnd('/')

    /** 模型回复中表示"看不到图片"的典型措辞——出现即判定视觉链路失败而非账单问题 */
    private val CANNOT_SEE_IMAGE_MARKERS = listOf(
        "无法查看图片", "看不到图片", "无法查看图像", "无法识别图片", "无法分析图片",
        "无法查看您上传的图片", "cannot see", "can't see", "unable to view", "no image",
        "cannot view images", "don't have the ability to view",
    )

    /** 从 chat/completions 响应中解析账单 + 原始内容 + 用量；识别失败时抛出带原因的异常 */
    private fun extractAll(responseBody: String, imageKb: Int): AiAnalysis {
        val root = runCatching { json.parseToJsonElement(responseBody) }.getOrNull()
            ?: throw IllegalStateException("AI 返回的不是 JSON：${responseBody.take(150)}")

        // token 用量（OpenAI 兼容 usage 字段，缺失时为 null）
        val usage = (root as? JsonObject)?.get("usage")?.let { u ->
            (u as? JsonObject)?.let { o ->
                fun int(key: String) = ((o[key] as? JsonPrimitive)?.content)?.toIntOrNull() ?: 0
                TokenUsage(
                    promptTokens = int("prompt_tokens"),
                    completionTokens = int("completion_tokens"),
                    totalTokens = int("total_tokens"),
                )
            }
        }
        // 用量异常检测：一张 ≥40KB 的截图被真实处理后，prompt tokens 至少要包含
        // 数百到上千的图片 token；若总数仍然很小，说明服务端把图片剥掉了（纯文本回答 → 必然编造）
        val imageSuspect = usage != null && imageKb >= 40 && usage.promptTokens < 1000

        val content = (root as? JsonObject)
            ?.get("choices")?.let { json.decodeFromJsonElement(kotlinx.serialization.json.JsonArray.serializer(), it) }
            ?.firstOrNull()?.let { it as? JsonObject }
            ?.get("message")?.let { it as? JsonObject }
            ?.get("content")?.let { contentEl ->
                when (contentEl) {
                    is JsonPrimitive -> contentEl.content
                    is kotlinx.serialization.json.JsonArray ->
                        contentEl.mapNotNull { (it as? JsonObject)?.get("text")?.let { t -> (t as? JsonPrimitive)?.content } }
                            .joinToString("\n")
                    else -> null
                }
            } ?: throw IllegalStateException("AI 响应缺少消息内容：${responseBody.take(150)}")

        // 模型自述看不到图：多半是所选模型不支持视觉输入（服务端静默忽略图片）
        val lower = content.lowercase()
        CANNOT_SEE_IMAGE_MARKERS.firstOrNull { lower.contains(it) }?.let {
            throw IllegalStateException("AI 表示无法看到图片（所选模型可能不支持视觉输入，请换视觉模型）：${content.take(120)}")
        }

        // 提取首个 { 到最后一个 } 之间的 JSON
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) {
            throw IllegalStateException("AI 未返回 JSON：${content.take(150)}")
        }
        val extraction = runCatching {
            json.decodeFromString(AiExtraction.serializer(), content.substring(start, end + 1))
        }.getOrElse { throw IllegalStateException("AI 返回 JSON 解析失败：${content.take(150)}") }

        // 模型判定图片不是账单：明确报错而不是瞎猜
        extraction.error?.trim()?.takeIf { it.isNotEmpty() }?.let { err ->
            throw IllegalStateException(
                if (err.equals("not_bill", ignoreCase = true)) "图片不是账单/支付截图，已取消识别"
                else "AI 拒绝识别：$err",
            )
        }

        val money = extraction.money?.let { el ->
            (el as? JsonPrimitive)?.content?.trim()?.replace(",", "")?.takeIf { it.toDoubleOrNull() != null }
                ?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }
        } ?: throw IllegalStateException("AI 未在图片中识别出明确金额，已取消（不会编造数据）")

        val type = when (extraction.type?.lowercase()) {
            "income", "收入" -> Bill.TYPE_INCOME
            "transfer", "转账" -> Bill.TYPE_TRANSFER
            "repayment", "还款" -> Bill.TYPE_REPAYMENT
            "reimburse", "报销" -> Bill.TYPE_REIMBURSE
            else -> Bill.TYPE_EXPENSE
        }

        val fee = extraction.fee?.let { el ->
            (el as? JsonPrimitive)?.content?.trim()?.replace(",", "")?.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 }
                ?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }
        }

        val coupon = if (fee != null) {
            // 钱迹文档：已存在 fee 时 coupon 会被忽略
            null
        } else {
            extraction.coupon?.let { el ->
                (el as? JsonPrimitive)?.content?.trim()?.replace(",", "")?.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 }
                    ?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }
            }
        }

        return AiAnalysis(
            bill = Bill(
                type = type,
                money = money,
                time = extraction.time?.trim()?.takeIf { it.isNotEmpty() },
                remark = extraction.remark?.trim()?.takeIf { it.isNotEmpty() },
                catename = extraction.catename?.trim()?.takeIf { it.isNotEmpty() },
                accountname = extraction.accountname?.trim()?.takeIf { it.isNotEmpty() },
                accountname2 = extraction.accountName2?.trim()?.takeIf { it.isNotEmpty() },
                fee = fee,
                coupon = coupon,
                tags = extraction.tags.map { it.trim() }.filter { it.isNotEmpty() },
            ),
            rawContent = content,
            usage = usage,
            imageSuspect = imageSuspect,
        )
    }
}

/**
 * 应用用户设置：清单匹配 + 默认账本/资产/标签。
 * 严格遵循钱迹精确匹配约束：优先精确匹配（忽略大小写），
 * 仅在包含匹配结果**唯一无歧义**时才采用，避免把「招行」错配到任意第一张银行卡。
 */
fun finalizeBill(raw: Bill, settings: AppSettings): Bill {
    fun match(list: List<String>, value: String?): String? {
        val v = value?.trim().orEmpty()
        if (v.isEmpty() || list.isEmpty()) return null
        list.firstOrNull { it.equals(v, ignoreCase = true) }?.let { return it }
        val candidates = list.filter { it.contains(v, ignoreCase = true) || v.contains(it, ignoreCase = true) }
        return candidates.singleOrNull()
    }
    val needsSecond = Bill.needsSecondAccount(raw.type)
    val matchedCate = if (needsSecond) null else match(settings.customCategories, raw.catename)
    val matchedAccount = match(settings.customAccounts, raw.accountname)
    val matchedAccount2 = if (needsSecond) match(settings.customAccounts, raw.accountname2) else null
    // 默认不带标签：钱迹要求标签必须已存在且未归档，否则整笔记账被拒绝
    return raw.copy(
        catename = if (needsSecond) null else (matchedCate ?: raw.catename),
        bookname = raw.bookname ?: settings.defaultBook.takeIf { it.isNotBlank() },
        accountname = matchedAccount ?: raw.accountname ?: settings.defaultAccount.takeIf { it.isNotBlank() },
        accountname2 = if (needsSecond) (matchedAccount2 ?: raw.accountname2) else null,
        fee = if (needsSecond) raw.fee else null,
        coupon = if (settings.recognizeCoupon && (!needsSecond || raw.fee.isNullOrBlank())) raw.coupon else null,
        tags = emptyList(),
    )
}
