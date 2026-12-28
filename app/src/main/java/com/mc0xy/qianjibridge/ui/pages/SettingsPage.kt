package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.mc0xy.qianjibridge.ui.components.DebouncedTextField
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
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
                    summary = s.model.ifBlank { "请先选择服务商" },
                    onClick = { onNavigate(Screen.Models) },
                    enabled = s.providerId.isNotBlank(),
                )
                DebouncedTextField(
                    initial = s.baseUrl,
                    label = "API 地址",
                    keyboardType = KeyboardType.Uri,
                    onCommit = { v -> scope.launch { SettingsStore.setBaseUrl(context, v) } },
                )
                DebouncedTextField(
                    initial = s.apiKey,
                    label = "API Key",
                    keyboardType = KeyboardType.Password,
                    onCommit = { v -> scope.launch { SettingsStore.setApiKey(context, v) } },
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            if (testing) return@Button
                            if (s.baseUrl.isBlank()) {
                                testResult = "请先填写 API 地址"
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
                    ) { Text(if (testing) "测试中…" else "测试连接") }
                    Spacer(Modifier.width(12.dp))
                    if (testResult.isNotEmpty()) {
                        Text(
                            text = testResult,
                            style = MiuixTheme.textStyles.footnote1,
                            color = if (testResult.startsWith("连接成功")) {
                                MiuixTheme.colorScheme.primary
                            } else {
                                MiuixTheme.colorScheme.error
                            },
                        )
                    }
                }
                if (missing.isNotEmpty()) {
                    Text(
                        text = "配置未完成：缺少 ${missing.joinToString("、")}，分享识别功能暂不可用",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }

        item(key = "defaultTitle") { SmallTitle(text = "记账默认", modifier = Modifier.animateItem()) }
        item(key = "defaultCard") {
            Card(modifier = Modifier.animateItem()) {
                DebouncedTextField(
                    initial = s.defaultBook,
                    label = "默认账本（可空）",
                    onCommit = { v -> scope.launch { SettingsStore.setDefaultBook(context, v) } },
                )
                DebouncedTextField(
                    initial = s.defaultAccount,
                    label = "默认资产，如：微信（可空）",
                    onCommit = { v -> scope.launch { SettingsStore.setDefaultAccount(context, v) } },
                )
                DebouncedTextField(
                    initial = s.defaultTags,
                    label = "默认标签，逗号分隔（可空）",
                    onCommit = { v -> scope.launch { SettingsStore.setDefaultTags(context, v) } },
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
                    summary = "${s.accountMappings.size} 条 · AI 账户名 → 钱迹资产名（微信/支付宝/银行）",
                    onClick = { onNavigate(Screen.Accounts) },
                )
                SwitchPreference(
                    checked = s.visionOnly,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setVisionOnly(context, v); reload() } },
                    title = "仅显示支持图片的模型",
                    summary = "过滤 models.dev 中带图片输入的模型",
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
                        "从 models.dev 拉取提供商与模型列表"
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
                    endActions = {
                        Text(if (refreshing) "刷新中…" else "›", style = MiuixTheme.textStyles.title3)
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
}
