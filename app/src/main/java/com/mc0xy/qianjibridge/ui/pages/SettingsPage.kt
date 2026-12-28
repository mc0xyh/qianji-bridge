package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.data.AppSettings
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.Screen
import com.mc0xy.qianjibridge.ui.components.ModelIcon
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import com.mc0xy.qianjibridge.ui.components.SettingsEditDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SettingsPage(
    topPadding: Dp,
    scrollBehavior: ScrollBehavior,
    onNavigate: (Screen) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var testResult by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var clearArmed by remember { mutableStateOf(false) }

    // 对话框编辑状态：null 表示关闭
    var editingField by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { settings = SettingsStore.load(context) }

    val s = settings
    if (s == null) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    fun reload() {
        scope.launch { settings = SettingsStore.load(context) }
    }

    val missing = buildList {
        if (s.baseUrl.isBlank()) add("API 地址")
        if (s.apiKey.isBlank()) add("API Key")
        if (s.model.isBlank()) add("模型")
    }

    // 通用：编辑对话框保存回调
    fun commit(field: String, value: String) {
        scope.launch {
            when (field) {
                "baseUrl" -> SettingsStore.setBaseUrl(context, value)
                "apiKey" -> SettingsStore.setApiKey(context, value)
                "book" -> SettingsStore.setDefaultBook(context, value)
                "account" -> SettingsStore.setDefaultAccount(context, value)
                "tags" -> SettingsStore.setDefaultTags(context, value)
            }
            reload()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .imePadding(),
        contentPadding = PaddingValues(
            start = 12.dp, end = 12.dp,
            top = topPadding + 8.dp, bottom = 24.dp,
        ),
    ) {
        item(key = "aiTitle") { SmallTitle(text = "AI 服务", modifier = Modifier.animateItem()) }
        item(key = "aiCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = s.providerName.ifBlank { "选择服务商" },
                    summary = s.providerId.ifBlank { "数据来自 models.dev" },
                    startAction = {
                        if (s.providerId.isNotBlank()) {
                            ProviderIcon(providerId = s.providerId, name = s.providerName, size = 28.dp)
                        }
                    },
                    onClick = { onNavigate(Screen.Providers) },
                )
                ArrowPreference(
                    title = "模型",
                    summary = s.model.ifBlank { "请先选择服务商并填写 API 地址" },
                    onClick = { onNavigate(Screen.Models) },
                    enabled = s.providerId.isNotBlank() && s.baseUrl.isNotBlank(),
                    startAction = {
                        if (s.model.isNotBlank()) {
                            ModelIcon(modelId = s.model, providerId = s.providerId, size = 28.dp)
                        }
                    },
                )
                ArrowPreference(
                    title = "API 地址",
                    summary = s.baseUrl.ifBlank { "未设置" },
                    onClick = { editingField = "baseUrl" },
                )
                ArrowPreference(
                    title = "API Key",
                    summary = if (s.apiKey.isBlank()) "未设置" else "••••••••" + s.apiKey.takeLast(4),
                    onClick = { editingField = "apiKey" },
                )
                ArrowPreference(
                    title = "测试连接",
                    summary = when {
                        testing -> "测试中…"
                        testResult.isNotEmpty() -> testResult
                        else -> "验证 API 地址与 Key"
                    },
                    onClick = {
                        if (testing) return@ArrowPreference
                        if (s.baseUrl.isBlank()) {
                            testResult = "请先设置 API 地址"
                        } else {
                            testing = true
                            testResult = ""
                            scope.launch {
                                val r = AiClient.testConnection(s.baseUrl, s.apiKey)
                                testing = false
                                testResult = r.getOrElse { "连接失败：${it.message}" }
                            }
                        }
                    },
                )
                if (missing.isNotEmpty()) {
                    Text(
                        text = "配置未完成：缺少 ${missing.joinToString("、")}，分享识别功能暂不可用",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        item(key = "defaultTitle") { SmallTitle(text = "记账默认", modifier = Modifier.animateItem()) }
        item(key = "defaultCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "默认账本",
                    summary = s.defaultBook.ifBlank { "未设置（使用钱迹默认账本）" },
                    onClick = { editingField = "book" },
                )
                ArrowPreference(
                    title = "默认资产",
                    summary = s.defaultAccount.ifBlank { "未设置（AI 识别的账户优先）" },
                    onClick = { editingField = "account" },
                )
                ArrowPreference(
                    title = "默认标签",
                    summary = s.defaultTags.ifBlank { "未设置" },
                    onClick = { editingField = "tags" },
                )
                SwitchPreference(
                    checked = s.autoSend,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setAutoSend(context, v); reload() } },
                    title = "自动发送到钱迹",
                    summary = "关闭后先进入确认页手动记账",
                )
                SwitchPreference(
                    checked = s.showQianjiResult,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setShowQianjiResult(context, v); reload() } },
                    title = "显示钱迹结果提示",
                    summary = "关闭后钱迹静默记账（showresult=0）",
                )
            }
        }

        item(key = "mappingTitle") { SmallTitle(text = "映射", modifier = Modifier.animateItem()) }
        item(key = "mappingCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "管理分类映射",
                    summary = "${s.mappings.size} 条 · AI 分类名 → 钱迹分类名",
                    onClick = { onNavigate(Screen.Mapping) },
                )
                ArrowPreference(
                    title = "管理账户映射",
                    summary = "${s.accountMappings.size} 条 · AI 账户名 → 钱迹资产名",
                    onClick = { onNavigate(Screen.Accounts) },
                )
                SwitchPreference(
                    checked = s.visionOnly,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setVisionOnly(context, v); reload() } },
                    title = "仅显示支持图片的模型",
                    summary = "对离线回退的模型数据生效",
                )
            }
        }

        item(key = "otherTitle") { SmallTitle(text = "其他", modifier = Modifier.animateItem()) }
        item(key = "otherCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "刷新模型数据",
                    summary = if (s.modelsDevFetchedAt > 0L) {
                        "上次拉取：" + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                            .format(Date(s.modelsDevFetchedAt))
                    } else {
                        "从 models.dev 拉取提供商列表"
                    },
                    onClick = {
                        if (!refreshing) {
                            refreshing = true
                            scope.launch {
                                ModelsDevRepository.snapshot(context, force = true)
                                SettingsStore.setModelsDevFetchedAt(context, System.currentTimeMillis())
                                refreshing = false
                                reload()
                            }
                        }
                    },
                )
                ArrowPreference(
                    title = "手动记账测试",
                    summary = "不走 AI，直接编辑账单发到钱迹",
                    onClick = { onNavigate(Screen.Edit(null)) },
                )
                ArrowPreference(
                    title = if (clearArmed) "再点一次确认清空" else "清空历史记录",
                    onClick = {
                        if (clearArmed) {
                            scope.launch { HistoryStore.clear(context) }
                            clearArmed = false
                        } else {
                            clearArmed = true
                        }
                    },
                )
            }
        }

        item(key = "footer") {
            Text(
                text = "钱迹桥 v1.0.0 · 数据源 models.dev · 图标 lobehub",
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
            )
        }
    }

    // 编辑对话框（草稿制，取消不落库）
    SettingsEditDialog(
        title = "API 地址",
        initial = s.baseUrl,
        show = editingField == "baseUrl",
        onDismiss = { editingField = null },
        onConfirm = { commit("baseUrl", it) },
        keyboardType = KeyboardType.Uri,
    )
    SettingsEditDialog(
        title = "API Key",
        initial = s.apiKey,
        show = editingField == "apiKey",
        onDismiss = { editingField = null },
        onConfirm = { commit("apiKey", it) },
    )
    SettingsEditDialog(
        title = "默认账本",
        initial = s.defaultBook,
        show = editingField == "book",
        onDismiss = { editingField = null },
        onConfirm = { commit("book", it) },
    )
    SettingsEditDialog(
        title = "默认资产",
        initial = s.defaultAccount,
        show = editingField == "account",
        onDismiss = { editingField = null },
        onConfirm = { commit("account", it) },
    )
    SettingsEditDialog(
        title = "默认标签",
        initial = s.defaultTags,
        show = editingField == "tags",
        onDismiss = { editingField = null },
        onConfirm = { commit("tags", it) },
    )
}
