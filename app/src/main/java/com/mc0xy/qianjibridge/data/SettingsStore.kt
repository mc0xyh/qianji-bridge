package com.mc0xy.qianjibridge.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "qianji_bridge_settings")

/** AI 输出分类 → 钱迹真实分类 的映射 */
@Serializable
data class CategoryMapping(
    val from: String,
    val to: String,
)

data class AppSettings(
    val providerId: String = "",
    val providerName: String = "",
    val baseUrl: String = "",
    val apiKey: String = "",
    val model: String = "",
    val defaultBook: String = "",
    val defaultAccount: String = "",
    val defaultTags: String = "",
    val autoSend: Boolean = true,
    val showQianjiResult: Boolean = true,
    val visionOnly: Boolean = true,
    val mappings: List<CategoryMapping> = emptyList(),
    val accountMappings: List<CategoryMapping> = emptyList(),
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
    private val KEY_DEFAULT_TAGS = stringPreferencesKey("default_tags")
    private val KEY_AUTO_SEND = booleanPreferencesKey("auto_send")
    private val KEY_SHOW_RESULT = booleanPreferencesKey("show_result")
    private val KEY_VISION_ONLY = booleanPreferencesKey("vision_only")
    private val KEY_MAPPINGS = stringPreferencesKey("mappings")
    private val KEY_ACCOUNT_MAPPINGS = stringPreferencesKey("account_mappings")
    private val KEY_FETCHED_AT = longPreferencesKey("models_dev_fetched_at")

    suspend fun load(context: Context): AppSettings {
        val p = context.dataStore.data.first()
        val mappings = decodeMappings(p[KEY_MAPPINGS])
        val accountMappings = decodeMappings(p[KEY_ACCOUNT_MAPPINGS])
        return AppSettings(
            providerId = p[KEY_PROVIDER_ID].orEmpty(),
            providerName = p[KEY_PROVIDER_NAME].orEmpty(),
            baseUrl = p[KEY_BASE_URL].orEmpty(),
            apiKey = p[KEY_API_KEY].orEmpty(),
            model = p[KEY_MODEL].orEmpty(),
            defaultBook = p[KEY_DEFAULT_BOOK].orEmpty(),
            defaultAccount = p[KEY_DEFAULT_ACCOUNT].orEmpty(),
            defaultTags = p[KEY_DEFAULT_TAGS].orEmpty(),
            autoSend = p[KEY_AUTO_SEND] ?: true,
            showQianjiResult = p[KEY_SHOW_RESULT] ?: true,
            visionOnly = p[KEY_VISION_ONLY] ?: true,
            mappings = mappings,
            accountMappings = accountMappings,
            modelsDevFetchedAt = p[KEY_FETCHED_AT] ?: 0L,
        )
    }

    private fun decodeMappings(raw: String?): List<CategoryMapping> = runCatching {
        json.decodeFromString(ListSerializer(CategoryMapping.serializer()), raw.orEmpty())
    }.getOrDefault(emptyList())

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
    suspend fun setDefaultTags(context: Context, v: String) = context.dataStore.edit { it[KEY_DEFAULT_TAGS] = v }
    suspend fun setAutoSend(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_AUTO_SEND] = v }
    suspend fun setShowQianjiResult(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_SHOW_RESULT] = v }
    suspend fun setVisionOnly(context: Context, v: Boolean) = context.dataStore.edit { it[KEY_VISION_ONLY] = v }
    suspend fun setModelsDevFetchedAt(context: Context, v: Long) = context.dataStore.edit { it[KEY_FETCHED_AT] = v }

    suspend fun setMappings(context: Context, mappings: List<CategoryMapping>) {
        context.dataStore.edit {
            it[KEY_MAPPINGS] = json.encodeToString(ListSerializer(CategoryMapping.serializer()), mappings)
        }
    }

    suspend fun setAccountMappings(context: Context, mappings: List<CategoryMapping>) {
        context.dataStore.edit {
            it[KEY_ACCOUNT_MAPPINGS] = json.encodeToString(ListSerializer(CategoryMapping.serializer()), mappings)
        }
    }
}
