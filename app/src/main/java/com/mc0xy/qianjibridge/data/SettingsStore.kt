package com.mc0xy.qianjibridge.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "qianji_bridge_settings")

data class AppSettings(
    val providerId: String = "",
    val providerName: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val defaultBook: String = "",
    val defaultAccount: String = "",
    val autoSend: Boolean = true,
    val showQianjiResult: Boolean = true,
    val visionOnly: Boolean = true,
    /** 钱迹里实际存在的分类名清单，识别时自动注入 prompt 约束 */
    val customCategories: List<String> = emptyList(),
    /** 钱迹里实际存在的资产/账户名清单，识别时自动注入 prompt 约束 */
    val customAccounts: List<String> = emptyList(),
    /** 自定义 system prompt，留空使用内置提示词 */
    val customPrompt: String = "",
    /** 思考强度：""/low/medium/high，非空时注入 reasoning_effort 参数 */
    val reasoningEffort: String = "",
    /** 是否让 AI 提取优惠券/满减抵扣金额 */
    val recognizeCoupon: Boolean = true,
    val modelsDevFetchedAt: Long = 0L,
)

object SettingsStore {

    private val json = Json { ignoreUnknownKeys = true }

    private val KEY_PROVIDER_ID = stringPreferencesKey("provider_id")
    private val KEY_PROVIDER_NAME = stringPreferencesKey("provider_name")
    private val KEY_BASE_URL = stringPreferencesKey("base_url")
    private val KEY_API_KEY = stringPreferencesKey("api_key")
    private val KEY_MODEL = stringPreferencesKey("model")
    private val KEY_DEFAULT_BOOK = stringPreferencesKey("default_book")
    private val KEY_DEFAULT_ACCOUNT = stringPreferencesKey("default_account")
    private val KEY_AUTO_SEND = booleanPreferencesKey("auto_send")
    private val KEY_SHOW_RESULT = booleanPreferencesKey("show_result")
    private val KEY_VISION_ONLY = booleanPreferencesKey("vision_only")
    private val KEY_CUSTOM_CATEGORIES = stringPreferencesKey("custom_categories")
    private val KEY_CUSTOM_ACCOUNTS = stringPreferencesKey("custom_accounts")
    private val KEY_CUSTOM_PROMPT = stringPreferencesKey("custom_prompt")
    private val KEY_REASONING_EFFORT = stringPreferencesKey("reasoning_effort")
    private val KEY_RECOGNIZE_COUPON = booleanPreferencesKey("recognize_coupon")
    private val KEY_FETCHED_AT = longPreferencesKey("models_dev_fetched_at")

    private fun decodeStringList(raw: String?): List<String> = runCatching {
        json.decodeFromString(ListSerializer(String.serializer()), raw.orEmpty())
    }.getOrDefault(emptyList())

    suspend fun load(context: Context): AppSettings {
        val p = context.dataStore.data.first()
        return AppSettings(
            providerId = p[KEY_PROVIDER_ID].orEmpty(),
            providerName = p[KEY_PROVIDER_NAME].orEmpty(),
            baseUrl = p[KEY_BASE_URL].orEmpty(),
            apiKey = p[KEY_API_KEY].orEmpty(),
            model = p[KEY_MODEL].orEmpty(),
            defaultBook = p[KEY_DEFAULT_BOOK].orEmpty(),
            defaultAccount = p[KEY_DEFAULT_ACCOUNT].orEmpty(),
            autoSend = p[KEY_AUTO_SEND] ?: true,
            showQianjiResult = p[KEY_SHOW_RESULT] ?: true,
            visionOnly = p[KEY_VISION_ONLY] ?: true,
            customCategories = decodeStringList(p[KEY_CUSTOM_CATEGORIES]),
            customAccounts = decodeStringList(p[KEY_CUSTOM_ACCOUNTS]),
            customPrompt = p[KEY_CUSTOM_PROMPT].orEmpty(),
            reasoningEffort = p[KEY_REASONING_EFFORT].orEmpty(),
            recognizeCoupon = p[KEY_RECOGNIZE_COUPON] ?: true,
            modelsDevFetchedAt = p[KEY_FETCHED_AT] ?: 0L,
        )
    }

    suspend fun setProvider(context: Context, id: String, name: String, suggestedBaseUrl: String?) {
        context.dataStore.edit {
            it[KEY_PROVIDER_ID] = id
            it[KEY_PROVIDER_NAME] = name
            suggestedBaseUrl?.let { url -> it[KEY_BASE_URL] = url }
        }
    }

    suspend fun setBaseUrl(context: Context, v: String) = context.dataStore.edit { it[KEY_BASE_URL] = v }
    suspend fun setApiKey(context: Context, v: String) = context.dataStore.edit { it[KEY_API_KEY] = v }
    suspend fun setModel(context: Context, v: String) = context.dataStore.edit { it[KEY_MODEL] = v }
    suspend fun setDefaultBook(context: Context, v: String) = context.dataStore.edit { it[KEY_DEFAULT_BOOK] = v }
    suspend fun setDefaultAccount(context: Context, v: String) = context.dataStore.edit { it[KEY_DEFAULT_ACCOUNT] = v }
    suspend fun setAutoSend(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_AUTO_SEND] = v }
    suspend fun setShowQianjiResult(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_SHOW_RESULT] = v }
    suspend fun setVisionOnly(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_VISION_ONLY] = v }
    suspend fun setCustomPrompt(context: Context, v: String) = context.dataStore.edit { it[KEY_CUSTOM_PROMPT] = v }
    suspend fun setReasoningEffort(context: Context, v: String) = context.dataStore.edit { it[KEY_REASONING_EFFORT] = v }
    suspend fun setRecognizeCoupon(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_RECOGNIZE_COUPON] = v }
    suspend fun setModelsDevFetchedAt(context: Context, v: Long) = context.dataStore.edit { it[KEY_FETCHED_AT] = v }

    suspend fun setCustomCategories(context: Context, items: List<String>) {
        context.dataStore.edit {
            it[KEY_CUSTOM_CATEGORIES] = json.encodeToString(ListSerializer(String.serializer()), items)
        }
    }

    suspend fun setCustomAccounts(context: Context, items: List<String>) {
        context.dataStore.edit {
            it[KEY_CUSTOM_ACCOUNTS] = json.encodeToString(ListSerializer(String.serializer()), items)
        }
    }
}
