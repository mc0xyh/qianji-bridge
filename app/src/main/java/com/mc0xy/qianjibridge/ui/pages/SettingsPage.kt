package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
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
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import com.mc0xy.qianjibridge.ui.components.SettingsEditDialog
import com.mc0xy.qianjibridge.ui.components.TwoFieldEditDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 思考强度选项：界面文案与请求参数值一一对应 */
private val REASONING_EFFORT_LABELS = listOf("关闭（默认行为）", "低 (low)", "中 (medium)", "高 (high)")
private val REASONING_EFFORT_VALUES = listOf("", "low", "medium", "high")

/** 底部弹层类型 */
private enum class PickerSheet { None, Provider, Model }

@Composable
fun SettingsPage(
    topPadding: Dp,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    backdrop: Backdrop?,
    onNavigate: (Screen) -> Unit,
    onManualEdit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var testResult by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    var clearArmed by remember { mutableStateOf(false) }
    var editingField by remember { mutableStateOf<String?>(null) }
    var activeSheet by remember { mutableStateOf<PickerSheet>(PickerSheet.None) }
    var showCustomProviderDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { settings = SettingsStore.load(context) }
    // 弹层关闭后刷新设置状态
    LaunchedEffect(activeSheet) {
        if (activeSheet == PickerSheet.None) settings = SettingsStore.load(context)
    }

    val s = settings
    if (s == null) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    fun reload() {
        scope.launch { settings = SettingsStore.load(context) }
    }

    fun commit(field: String, value: String) {
        scope.launch {
            when (field) {
                "baseUrl" -> SettingsStore.setBaseUrl(context, value)
                "apiKey" -> SettingsStore.setApiKey(context, value)
                "book" -> SettingsStore.setDefaultBook(context, value)
                "account" -> SettingsStore.setDefaultAccount(context, value)
                "prompt" -> SettingsStore.setCustomPrompt(context, value)
            }
            reload()
        }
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
            top = topPadding + 8.dp, bottom = 24.dp + bottomPadding,
        ),
    ) {
        item(key = "aiTitle") { SectionTitle(text = "AI 服务", modifier = Modifier.animateItem()) }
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
                    onClick = { activeSheet = PickerSheet.Provider },
                )
                ArrowPreference(
                    title = "模型",
                    summary = s.model.ifBlank { "请先选择服务商并填写 API 地址" },
                    onClick = { activeSheet = PickerSheet.Model },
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
                ArrowPreference(
                    title = "视觉自检",
                    summary = when {
                        probing -> "正在发送内置测试图…"
                        probeResult.isNotEmpty() -> probeResult
                        else -> "验证当前模型能否真正读到图片"
                    },
                    onClick = {
                        if (probing) return@ArrowPreference
                        if (s.baseUrl.isBlank() || s.model.isBlank()) {
                            probeResult = "请先设置 API 地址并选择模型"
                        } else {
                            probing = true
                            probeResult = ""
                            scope.launch {
                                val r = runCatching {
                                    val png = context.assets.open("vision_test.png").use { it.readBytes() }
                                    val b64 = android.util.Base64.encodeToString(png, android.util.Base64.NO_WRAP)
                                    AiClient.visionProbe(s.baseUrl, s.apiKey, s.model, b64, s.reasoningEffort.ifBlank { null })
                                }.getOrElse { throw it }
                                probing = false
                                r.fold(
                                    onSuccess = { probe ->
                                        val readOk = probe.reply.replace(",", "").contains("88.5")
                                        probeResult = when {
                                            readOk && probe.promptTokens >= 500 ->
                                                "✓ 模型能读图（回复「${probe.reply.take(24)}」，用量 ${probe.promptTokens} tokens）"
                                            readOk ->
                                                "✓ 回复正确但用量偏低（${probe.promptTokens} tokens），部分服务商不计图片 tokens"
                                            else ->
                                                "✗ 模型没读到图（回复「${probe.reply.take(24)}」，仅 ${probe.promptTokens} tokens）——请更换视觉模型"
                                        }
                                    },
                                    onFailure = { probeResult = "自检失败：${it.message?.take(80)}" },
                                )
                            }
                        }
                    },
                )
                GlassDropdownPreference(
                    onSelectedIndexChange = { idx ->
                        scope.launch { SettingsStore.setReasoningEffort(context, REASONING_EFFORT_VALUES[idx]); reload() }
                    },
                    items = REASONING_EFFORT_LABELS,
                    selectedIndex = REASONING_EFFORT_VALUES.indexOf(s.reasoningEffort).coerceAtLeast(0),
                    title = "思考强度",
                    summary = "关闭时不传参数，使用模型默认行为",
                    backdrop = backdrop,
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

        item(key = "defaultTitle") { SectionTitle(text = "记账默认", modifier = Modifier.animateItem()) }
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

        item(key = "mappingTitle") { SectionTitle(text = "识别约束", modifier = Modifier.animateItem()) }
        item(key = "mappingCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "管理分类",
                    summary = "${s.customCategories.size} 个 · 注入 AI 提示词并优先匹配",
                    onClick = { onNavigate(Screen.Mapping) },
                )
                ArrowPreference(
                    title = "管理账户",
                    summary = "${s.customAccounts.size} 个 · 注入 AI 提示词并优先匹配",
                    onClick = { onNavigate(Screen.Accounts) },
                )
                ArrowPreference(
                    title = "System Prompt",
                    summary = if (s.customPrompt.isBlank()) {
                        "默认（自动注入分类/账户清单与优惠券规则）· 点击编辑完整提示词"
                    } else {
                        "已自定义（完整替代内置）· 点击查看/编辑"
                    },
                    onClick = { editingField = "prompt" },
                )
                SwitchPreference(
                    checked = s.recognizeCoupon,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setRecognizeCoupon(context, v); reload() } },
                    title = "识别优惠券",
                    summary = "开启后 AI 提取红包/满减抵扣金额并写入账单；关闭则不提取",
                )
                SwitchPreference(
                    checked = s.visionOnly,
                    onCheckedChange = { v -> scope.launch { SettingsStore.setVisionOnly(context, v); reload() } },
                    title = "仅显示支持图片的模型",
                    summary = "对离线回退的模型数据生效",
                )
            }
        }

        item(key = "otherTitle") { SectionTitle(text = "其他", modifier = Modifier.animateItem()) }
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
                    onClick = onManualEdit,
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
    }

    // —— 弹层与对话框（必须位于 Scaffold 内容树内，MiuixPopupHost 才能挂载）——
    ProviderSheet(
        show = activeSheet == PickerSheet.Provider,
        backdrop = backdrop,
        onDismiss = { activeSheet = PickerSheet.None },
        onPicked = { activeSheet = PickerSheet.Model },
        onAddCustom = { showCustomProviderDialog = true },
    )
    ModelSheet(
        show = activeSheet == PickerSheet.Model,
        backdrop = backdrop,
        providerId = s.providerId,
        baseUrl = s.baseUrl,
        apiKey = s.apiKey,
        visionOnly = s.visionOnly,
        currentModel = s.model,
        onDismiss = { activeSheet = PickerSheet.None },
        onModelChosen = { id ->
            scope.launch { SettingsStore.setModel(context, id) }
            activeSheet = PickerSheet.None
        },
    )

    SettingsEditDialog(
        title = "API 地址",
        backdrop = backdrop,
        initial = s.baseUrl,
        show = editingField == "baseUrl",
        onDismiss = { editingField = null },
        onConfirm = { commit("baseUrl", it) },
        keyboardType = KeyboardType.Uri,
    )
    SettingsEditDialog(
        title = "API Key",
        backdrop = backdrop,
        initial = s.apiKey,
        show = editingField == "apiKey",
        onDismiss = { editingField = null },
        onConfirm = { commit("apiKey", it) },
    )
    SettingsEditDialog(
        title = "默认账本",
        backdrop = backdrop,
        initial = s.defaultBook,
        show = editingField == "book",
        onDismiss = { editingField = null },
        onConfirm = { commit("book", it) },
    )
    SettingsEditDialog(
        title = "默认资产",
        backdrop = backdrop,
        initial = s.defaultAccount,
        show = editingField == "account",
        onDismiss = { editingField = null },
        onConfirm = { commit("account", it) },
    )
    // 完整提示词编辑器：预填当前完整生效文本（默认 = 内置 + 清单注入），保存后整体生效
    PromptEditorDialog(
        initial = s.customPrompt.ifBlank { AiClient.defaultFullSystemPrompt(s) },
        show = editingField == "prompt",
        backdrop = backdrop,
        onDismiss = { editingField = null },
        onSave = {
            commit("prompt", it)
            editingField = null
        },
    )
    TwoFieldEditDialog(
        title = "自定义服务商",
        backdrop = backdrop,
        label1 = "名称（如：我的中转站）",
        initial1 = "",
        label2 = "API 地址（如：https://api.example.com/v1）",
        initial2 = "",
        show = showCustomProviderDialog,
        onDismiss = { showCustomProviderDialog = false },
        onConfirm = { name, baseUrl ->
            if (name.isNotBlank() && baseUrl.isNotBlank()) {
                scope.launch {
                    SettingsStore.setProvider(context, "custom", name, baseUrl)
                    settings = SettingsStore.load(context)
                }
                activeSheet = PickerSheet.Model
            }
        },
    )
}

/**
 * 完整 System Prompt 编辑器（玻璃对话框）。
 * 预填当前完整生效文本；「保存」后整体替代内置提示词（清单注入不再自动追加）；
 * 「恢复默认」清空自定义，回到内置提示词 + 自动注入。
 */
@Composable
private fun PromptEditorDialog(
    initial: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val draft = remember(show) { TextFieldState(initial) }

    OverlayDialog(
        title = "编辑 System Prompt（完整）",
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.heightIn(max = 560.dp)) {
            Text(
                text = "保存后此内容将整体替代内置提示词并作为 system 消息完整发送；" +
                    "分类/账户清单注入不再自动追加，请自行保留清单约束文本。",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            GlassTextField(
                state = draft,
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 8, maxHeightInLines = 16),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "恢复默认",
                    onClick = { onSave("") },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "保存",
                    onClick = { onSave(draft.text.toString().trim()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}
