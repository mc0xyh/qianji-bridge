package com.mc0xy.qianjibridge.ai

import com.mc0xy.qianjibridge.data.AppSettings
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
    val coupon: JsonElement? = null,
    val tags: List<String> = emptyList(),
)

object AiClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val PROMPT = """
        你是记账信息提取助手。请分析这张图片（可能是支付/收款截图、账单明细、购物小票或转账记录），提取账单信息。
        只输出一个 JSON 对象，不要输出任何其他文字、解释或 markdown 代码块标记。格式：
        {"type":"expense|income|transfer|repayment|reimburse","money":金额数字,"time":"yyyy-MM-dd HH:mm:ss 或 null","remark":"简短备注","catename":"分类","accountname":"支付账户","accountname2":"转入账户（仅转账）","coupon":优惠抵扣金额或 null,"tags":["标签"]}
        规则：
        1. type：普通消费=expense，收入/收款=income，转账=transfer，信用卡还款=repayment，报销=reimburse。
        2. money 必须是纯数字（不含货币符号和千分位逗号），这是最重要的字段；如果图片中完全无法确定金额，输出 null。
        3. time 为交易时间，无法确定时为 null。
        4. catename 给出一个常见分类建议（如：餐饮、交通、购物、咖啡、话费、房租、工资、红包、日用）。catename 支持一二级分类，一二级之间用 /::/ 分隔（如 三餐/::/午餐）；若下方给出了分类清单，必须从清单中原样选择（保持清单原文格式，可能是一级或一二级）。
        5. accountname 为支付渠道（如：微信、支付宝、银行卡），不确定时为 null。
        6. coupon 为优惠抵扣金额（红包/满减/折扣实际抵掉的金额），必须是纯数字，图片中没有优惠信息时为 null。若图片同时显示原价与实付价，money 取实付价、coupon 取抵扣差额。
        7. tags 为空数组或合理的标签建议。
    """.trimIndent()

    /** 组装 system prompt：用户自定义优先，否则内置默认；并注入可选分类/账户清单约束 */
    fun buildSystemPrompt(settings: com.mc0xy.qianjibridge.data.AppSettings): String {
        val base = settings.customPrompt.trim().ifEmpty { PROMPT }
        val extra = buildString {
            if (settings.customCategories.isNotEmpty()) {
                append("\n6. catename 必须从以下钱迹分类中选择（原样输出其中一个）：")
                append(settings.customCategories.joinToString("、"))
            }
            if (settings.customAccounts.isNotEmpty()) {
                append("\n7. accountname 必须从以下钱迹资产中选择（原样输出其中一个）：")
                append(settings.customAccounts.joinToString("、"))
            }
        }
        return base + extra
    }

    /** 调用 OpenAI 兼容接口做图片识别，返回 Bill */
    suspend fun analyzeBill(
        baseUrl: String,
        apiKey: String,
        model: String,
        imageBase64: String,
        systemPrompt: String? = null,
        reasoningEffort: String? = null,
    ): Result<Bill> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("model", model)
                    put("temperature", 0.1)
                    if (!reasoningEffort.isNullOrBlank()) {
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
                                        put("url", "data:image/jpeg;base64,$imageBase64")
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
                    val bill = extractBill(body)
                    check(bill != null) { "未能从回复中解析出金额" }
                    bill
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

    /** 从 chat/completions 响应中解析账单 */
    private fun extractBill(responseBody: String): Bill? {
        val root = runCatching { json.parseToJsonElement(responseBody) }.getOrNull() ?: return null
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
            } ?: return null

        // 提取首个 { 到最后一个 } 之间的 JSON
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val extraction = runCatching {
            json.decodeFromString(AiExtraction.serializer(), content.substring(start, end + 1))
        }.getOrNull() ?: return null

        val money = extraction.money?.let { el ->
            (el as? JsonPrimitive)?.content?.trim()?.replace(",", "")?.takeIf { it.toDoubleOrNull() != null }
                ?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }
        } ?: return null

        val type = when (extraction.type?.lowercase()) {
            "income", "收入" -> Bill.TYPE_INCOME
            "transfer", "转账" -> Bill.TYPE_TRANSFER
            "repayment", "还款" -> Bill.TYPE_REPAYMENT
            "reimburse", "报销" -> Bill.TYPE_REIMBURSE
            else -> Bill.TYPE_EXPENSE
        }

        val coupon = extraction.coupon?.let { el ->
            (el as? JsonPrimitive)?.content?.trim()?.replace(",", "")?.takeIf { it.toDoubleOrNull() ?: 0.0 > 0 }
                ?.let { BigDecimal(it).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() }
        }

        return Bill(
            type = type,
            money = money,
            time = extraction.time?.trim()?.takeIf { it.isNotEmpty() },
            remark = extraction.remark?.trim()?.takeIf { it.isNotEmpty() },
            catename = extraction.catename?.trim()?.takeIf { it.isNotEmpty() },
            accountname = extraction.accountname?.trim()?.takeIf { it.isNotEmpty() },
            accountname2 = extraction.accountName2?.trim()?.takeIf { it.isNotEmpty() },
            coupon = coupon,
            tags = extraction.tags.map { it.trim() }.filter { it.isNotEmpty() },
        )
    }
}

/**
 * 应用用户设置：清单匹配 + 默认账本/资产/标签。
 * AI 输出的 catename/accountname 与用户维护的钱迹真实清单做匹配（原样优先，其次包含匹配）。
 */
fun finalizeBill(raw: Bill, settings: AppSettings): Bill {
    fun match(list: List<String>, value: String?): String? {
        val v = value?.trim().orEmpty()
        if (v.isEmpty() || list.isEmpty()) return null
        return list.firstOrNull { it == v }
            ?: list.firstOrNull { v.contains(it, ignoreCase = true) || it.contains(v, ignoreCase = true) }
    }
    val matchedCate = match(settings.customCategories, raw.catename)
    val matchedAccount = match(settings.customAccounts, raw.accountname)
    // 默认不带标签：钱迹要求标签必须已存在，否则整笔记账被拒绝；
    // AI 建议的标签不注入，仅在手动编辑页由用户显式填写
    return raw.copy(
        catename = matchedCate ?: raw.catename,
        bookname = raw.bookname ?: settings.defaultBook.takeIf { it.isNotBlank() },
        accountname = matchedAccount ?: raw.accountname ?: settings.defaultAccount.takeIf { it.isNotBlank() },
        tags = emptyList(),
    )
}
