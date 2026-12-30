package com.mc0xy.qianjibridge.ui.pages

import android.os.Build
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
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
import com.mc0xy.qianjibridge.ui.theme.AppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 思考强度选项：界面文案与请求参数值一一对应 */
private val REASONING_EFFORT_LABELS = listOf("关闭（默认行为）", "低 (low)", "中 (medium)", "高 (high)")
private val REASONING_EFFORT_VALUES = listOf("", "low", "medium", "high")

private enum class DiagStatus { SUCCESS, WARNING, ERROR }

private data class DiagResult(
    val status: DiagStatus,
    val badge: String,
    val detail: String,
)

/** 单一活跃弹层身份：避免多个独立状态并存导致弹层互斥漏洞 */
private sealed interface SettingsOverlay {
    data object ProviderSheet : SettingsOverlay
    data object ModelSheet : SettingsOverlay
    data object CustomProviderDialog : SettingsOverlay
    data object ClearHistoryDialog : SettingsOverlay
    data class EditField(val field: String) : SettingsOverlay
}

@Composable
fun SettingsPage(
    topPadding: Dp,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    backdrop: Backdrop?,
    snackbarHostState: SnackbarHostState,
    isVisible: Boolean,
    onNavigate: (Screen) -> Unit,
    onManualEdit: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var settings by remember { mutableStateOf<AppSettings?>(null) }
    var historyCount by remember { mutableIntStateOf(0) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<DiagResult?>(null) }
    var probing by remember { mutableStateOf(false) }
    var probeResult by remember { mutableStateOf<DiagResult?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var activeOverlay by remember { mutableStateOf<SettingsOverlay?>(null) }

    val versionLabel = remember(context) {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
                @Suppress("DEPRECATION")
                info.versionCode.toLong()
            }
            "${info.versionName.orEmpty()} ($code)"
        }.getOrDefault("—")
    }

    LaunchedEffect(Unit) {
        settings = SettingsStore.load(context)
        historyCount = HistoryStore.list(context).size
    }

    // 每次切到设置页时刷新历史条数与配置计数（如返回自管理分类/账户）
    LaunchedEffect(isVisible) {
        if (isVisible && settings != null) {
            historyCount = HistoryStore.list(context).size
            settings = SettingsStore.load(context)
        }
    }

    fun showToastMessage(message: String) {
        scope.launch {
            snackbarHostState.newestSnackbarData()?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun reload() {
        scope.launch { settings = SettingsStore.load(context) }
    }

    fun clearDiag() {
        testResult = null
        probeResult = null
    }

    fun commit(field: String, value: String, toastMessage: String? = null) {
        scope.launch {
            when (field) {
                "baseUrl" -> {
                    SettingsStore.setBaseUrl(context, value)
                    clearDiag()
                }
                "apiKey" -> {
                    SettingsStore.setApiKey(context, value)
                    clearDiag()
                }
                "book" -> SettingsStore.setDefaultBook(context, value)
                "account" -> SettingsStore.setDefaultAccount(context, value)
                "prompt" -> SettingsStore.setCustomPrompt(context, value)
            }
            settings = SettingsStore.load(context)
            toastMessage?.let(::showToastMessage)
        }
    }

    val s = settings
    if (s == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding),
            contentAlignment = Alignment.Center,
        ) {
            InfiniteProgressIndicator()
        }
        return
    }

    val missing = buildList {
        if (s.baseUrl.isBlank()) add("API 地址")
        if (s.apiKey.isBlank()) add("API Key")
        if (s.model.isBlank()) add("模型")
    }
    val categoryGroupCount = remember(s.customCategories) {
        val primaries = s.customCategories
            .filter { it.contains("/::/") }
            .map { it.substringBefore("/::/").trim() }
            .toSet()
        val hasStandalone = s.customCategories.any { raw ->
            !raw.contains("/::/") && raw.trim() !in primaries
        }
        primaries.size + if (hasStandalone) 1 else 0
    }
    val canTestConnection = s.baseUrl.isNotBlank() && !testing
    val canVisionProbe = s.baseUrl.isNotBlank() && s.model.isNotBlank() && !probing

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic()
            .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .imePadding(),
        overscrollEffect = null,
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = topPadding + 4.dp,
            bottom = 12.dp + bottomPadding,
        ),
    ) {
        // —— 顶部配置缺失提醒（仅在缺少必填项时置顶显示） ——
        if (missing.isNotEmpty()) {
            item(key = "missingBanner") {
                Card(
                    modifier = Modifier
                        .padding(top = 4.dp, bottom = 4.dp)
                        .animateItem(),
                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MiuixTheme.colorScheme.error.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "待配置",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Text(
                            text = "缺少 ${missing.joinToString("、")}，分享识别暂不可用",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // —— 1. AI 模型 ——
        item(key = "aiTitle") { SectionTitle(text = "AI 模型", modifier = Modifier.animateItem()) }
        item(key = "aiCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = s.providerName.ifBlank { "选择服务商" },
                    summary = s.providerId.ifBlank { "数据来自 models.dev" },
                    startAction = if (s.providerId.isNotBlank()) {
                        { ProviderIcon(providerId = s.providerId, name = s.providerName, size = 28.dp) }
                    } else {
                        null
                    },
                    onClick = { activeOverlay = SettingsOverlay.ProviderSheet },
                )
                ArrowPreference(
                    title = "模型",
                    summary = s.model.ifBlank { "请先选择服务商并填写 API 地址" },
                    onClick = { activeOverlay = SettingsOverlay.ModelSheet },
                    enabled = s.providerId.isNotBlank() && s.baseUrl.isNotBlank(),
                    startAction = if (s.model.isNotBlank()) {
                        { ModelIcon(modelId = s.model, providerId = s.providerId, size = 28.dp) }
                    } else {
                        null
                    },
                )
                ArrowPreference(
                    title = "API 地址",
                    summary = s.baseUrl.ifBlank { "未设置" },
                    onClick = { activeOverlay = SettingsOverlay.EditField("baseUrl") },
                )
                ArrowPreference(
                    title = "API Key",
                    summary = if (s.apiKey.isBlank()) "未设置" else "••••••••" + s.apiKey.takeLast(4),
                    onClick = { activeOverlay = SettingsOverlay.EditField("apiKey") },
                )
                ArrowPreference(
                    title = "刷新模型数据",
                    summary = when {
                        refreshing -> "正在从 models.dev 拉取…"
                        s.modelsDevFetchedAt > 0L ->
                            "上次更新：" + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                .format(Date(s.modelsDevFetchedAt))
                        else -> "从 models.dev 拉取服务商与模型列表"
                    },
                    enabled = !refreshing,
                    endActions = {
                        if (refreshing) InfiniteProgressIndicator()
                    },
                    onClick = {
                        if (refreshing) return@ArrowPreference
                        refreshing = true
                        scope.launch {
                            try {
                                val res = ModelsDevRepository.snapshot(context, force = true)
                                res.fold(
                                    onSuccess = { list ->
                                        SettingsStore.setModelsDevFetchedAt(context, System.currentTimeMillis())
                                        settings = SettingsStore.load(context)
                                        showToastMessage("已刷新 ${list.size} 个服务商数据")
                                    },
                                    onFailure = { e ->
                                        showToastMessage("刷新失败：${e.message?.take(40) ?: "网络异常"}")
                                    },
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                showToastMessage("刷新失败：${e.message?.take(40) ?: "未知错误"}")
                            } finally {
                                refreshing = false
                            }
                        }
                    },
                )
            }
        }

        // —— 2. 识别调优 ——
        item(key = "tuningTitle") { SectionTitle(text = "识别调优", modifier = Modifier.animateItem()) }
        item(key = "tuningCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "管理分类",
                    summary = if (s.customCategories.isEmpty()) {
                        "未添加 · 注入提示词并优先匹配"
                    } else {
                        "${s.customCategories.size} 个分类 · $categoryGroupCount 组"
                    },
                    onClick = { onNavigate(Screen.Mapping) },
                )
                ArrowPreference(
                    title = "管理账户",
                    summary = if (s.customAccounts.isEmpty()) {
                        "未添加 · 注入提示词并优先匹配"
                    } else {
                        "${s.customAccounts.size} 个账户"
                    },
                    onClick = { onNavigate(Screen.Accounts) },
                )
                SwitchPreference(
                    checked = s.recognizeCoupon,
                    onCheckedChange = { v ->
                        scope.launch {
                            SettingsStore.setRecognizeCoupon(context, v)
                            reload()
                        }
                    },
                    title = "识别优惠券",
                    summary = "提取红包/满减抵扣金额并写入账单",
                )
                GlassDropdownPreference(
                    onSelectedIndexChange = { idx ->
                        scope.launch {
                            SettingsStore.setReasoningEffort(context, REASONING_EFFORT_VALUES[idx])
                            probeResult = null
                            reload()
                        }
                    },
                    items = REASONING_EFFORT_LABELS,
                    selectedIndex = REASONING_EFFORT_VALUES.indexOf(s.reasoningEffort).coerceAtLeast(0),
                    title = "思考强度",
                    summary = "关闭时不传参数，使用模型默认行为",
                    backdrop = backdrop,
                )
                ArrowPreference(
                    title = "System Prompt",
                    summary = if (s.customPrompt.isBlank()) {
                        "默认（自动注入清单与优惠券规则）"
                    } else {
                        "已自定义（完整替代内置提示词）"
                    },
                    onClick = { activeOverlay = SettingsOverlay.EditField("prompt") },
                )
            }
        }

        // —— 3. 记账行为 ——
        item(key = "defaultTitle") { SectionTitle(text = "记账行为", modifier = Modifier.animateItem()) }
        item(key = "defaultCard") {
            Card(modifier = Modifier.animateItem()) {
                SwitchPreference(
                    checked = s.autoSend,
                    onCheckedChange = { v ->
                        scope.launch {
                            SettingsStore.setAutoSend(context, v)
                            reload()
                        }
                    },
                    title = "自动发送到钱迹",
                    summary = "关闭后先打开确认页手动发送",
                )
                SwitchPreference(
                    checked = s.showQianjiResult,
                    onCheckedChange = { v ->
                        scope.launch {
                            SettingsStore.setShowQianjiResult(context, v)
                            reload()
                        }
                    },
                    title = "显示钱迹结果提示",
                    summary = "关闭后钱迹静默记账（showresult=0）",
                )
                ArrowPreference(
                    title = "默认账本",
                    summary = s.defaultBook.ifBlank { "未设置（使用钱迹默认账本）" },
                    onClick = { activeOverlay = SettingsOverlay.EditField("book") },
                )
                ArrowPreference(
                    title = "默认资产",
                    summary = s.defaultAccount.ifBlank { "未设置（优先使用 AI 识别账户）" },
                    onClick = { activeOverlay = SettingsOverlay.EditField("account") },
                )
            }
        }

        // —— 4. 诊断与工具 ——
        item(key = "diagTitle") { SectionTitle(text = "诊断与工具", modifier = Modifier.animateItem()) }
        item(key = "diagCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "测试连接",
                    summary = when {
                        testing -> "正在验证接口与 Key…"
                        testResult != null -> testResult!!.detail
                        s.baseUrl.isBlank() -> "请先设置 API 地址"
                        else -> "验证 API 地址与 Key 是否可用"
                    },
                    enabled = canTestConnection,
                    endActions = {
                        when {
                            testing -> InfiniteProgressIndicator()
                            testResult != null -> DiagBadge(testResult!!)
                        }
                    },
                    onClick = {
                        if (!canTestConnection) return@ArrowPreference
                        testing = true
                        testResult = null
                        scope.launch {
                            try {
                                val r = AiClient.testConnection(s.baseUrl, s.apiKey)
                                testResult = r.fold(
                                    onSuccess = { msg ->
                                        DiagResult(DiagStatus.SUCCESS, "正常", msg)
                                    },
                                    onFailure = { e ->
                                        DiagResult(
                                            DiagStatus.ERROR,
                                            "失败",
                                            e.message ?: "连接失败",
                                        )
                                    },
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                testResult = DiagResult(DiagStatus.ERROR, "失败", e.message ?: "未知错误")
                            } finally {
                                testing = false
                            }
                        }
                    },
                )
                ArrowPreference(
                    title = "视觉自检",
                    summary = when {
                        probing -> "正在发送内置测试图…"
                        probeResult != null -> probeResult!!.detail
                        s.baseUrl.isBlank() || s.model.isBlank() -> "请先设置 API 地址并选择模型"
                        else -> "验证当前模型能否真正读取图片"
                    },
                    enabled = canVisionProbe,
                    endActions = {
                        when {
                            probing -> InfiniteProgressIndicator()
                            probeResult != null -> DiagBadge(probeResult!!)
                        }
                    },
                    onClick = {
                        if (!canVisionProbe) return@ArrowPreference
                        probing = true
                        probeResult = null
                        scope.launch {
                            try {
                                val png = context.assets.open("vision_test.png").use { it.readBytes() }
                                val b64 = Base64.encodeToString(png, Base64.NO_WRAP)
                                val r = AiClient.visionProbe(
                                    baseUrl = s.baseUrl,
                                    apiKey = s.apiKey,
                                    model = s.model,
                                    imageBase64 = b64,
                                    reasoningEffort = s.reasoningEffort.ifBlank { null },
                                )
                                probeResult = r.fold(
                                    onSuccess = { probe ->
                                        val readOk = probe.reply.replace(",", "").contains("88.5")
                                        when {
                                            readOk && probe.promptTokens >= 500 -> DiagResult(
                                                status = DiagStatus.SUCCESS,
                                                badge = "通过",
                                                detail = "回复「${probe.reply.take(24)}」· 用量 ${probe.promptTokens} tokens",
                                            )
                                            readOk -> DiagResult(
                                                status = DiagStatus.WARNING,
                                                badge = "注意",
                                                detail = "回复正确但用量偏低（${probe.promptTokens} tokens）",
                                            )
                                            else -> DiagResult(
                                                status = DiagStatus.ERROR,
                                                badge = "未读图",
                                                detail = "回复「${probe.reply.take(24)}」（仅 ${probe.promptTokens} tokens），请换视觉模型",
                                            )
                                        }
                                    },
                                    onFailure = { e ->
                                        DiagResult(
                                            DiagStatus.ERROR,
                                            "失败",
                                            e.message?.take(80) ?: "自检失败",
                                        )
                                    },
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                probeResult = DiagResult(
                                    DiagStatus.ERROR,
                                    "失败",
                                    e.message?.take(80) ?: "读取测试图失败",
                                )
                            } finally {
                                probing = false
                            }
                        }
                    },
                )
                ArrowPreference(
                    title = "手动记账",
                    summary = "不走 AI，直接编辑账单发到钱迹",
                    onClick = onManualEdit,
                )
            }
        }

        // —— 5. 数据与关于 ——
        item(key = "aboutTitle") { SectionTitle(text = "数据与关于", modifier = Modifier.animateItem()) }
        item(key = "aboutCard") {
            Card(modifier = Modifier.animateItem()) {
                ArrowPreference(
                    title = "清空历史记录",
                    summary = if (historyCount > 0) "当前 $historyCount 条本地记录" else "暂无历史记录",
                    enabled = historyCount > 0,
                    onClick = { activeOverlay = SettingsOverlay.ClearHistoryDialog },
                )
                BasicComponent(
                    title = "版本信息",
                    summary = "钱迹桥 $versionLabel",
                )
            }
        }
    }

    // —— 弹层与对话框（必须位于 Scaffold 内容树内，MiuixPopupHost 才能挂载）——
    ProviderSheet(
        show = activeOverlay == SettingsOverlay.ProviderSheet,
        backdrop = backdrop,
        onDismiss = { activeOverlay = null },
        onPicked = {
            clearDiag()
            reload()
            activeOverlay = SettingsOverlay.ModelSheet
        },
        onAddCustom = { activeOverlay = SettingsOverlay.CustomProviderDialog },
    )
    ModelSheet(
        show = activeOverlay == SettingsOverlay.ModelSheet,
        backdrop = backdrop,
        providerId = s.providerId,
        baseUrl = s.baseUrl,
        apiKey = s.apiKey,
        currentModel = s.model,
        onDismiss = { activeOverlay = null },
        onModelChosen = { id ->
            // 先乐观更新 UI，再落库并在写入完成后刷新，避免 DataStore 读写竞态
            settings = s.copy(model = id)
            clearDiag()
            activeOverlay = null
            scope.launch {
                SettingsStore.setModel(context, id)
                reload()
            }
        },
    )

    SettingsEditDialog(
        title = "API 地址",
        backdrop = backdrop,
        initial = s.baseUrl,
        show = activeOverlay == SettingsOverlay.EditField("baseUrl"),
        onDismiss = { activeOverlay = null },
        onConfirm = { commit("baseUrl", it, "已保存 API 地址") },
        keyboardType = KeyboardType.Uri,
    )
    SettingsEditDialog(
        title = "API Key",
        backdrop = backdrop,
        initial = s.apiKey,
        show = activeOverlay == SettingsOverlay.EditField("apiKey"),
        onDismiss = { activeOverlay = null },
        onConfirm = { commit("apiKey", it, "已保存 API Key") },
    )
    SettingsEditDialog(
        title = "默认账本",
        backdrop = backdrop,
        initial = s.defaultBook,
        show = activeOverlay == SettingsOverlay.EditField("book"),
        onDismiss = { activeOverlay = null },
        onConfirm = { commit("book", it, "已更新默认账本") },
    )
    DefaultAccountDialog(
        initial = s.defaultAccount,
        accounts = s.customAccounts,
        show = activeOverlay == SettingsOverlay.EditField("account"),
        backdrop = backdrop,
        onDismiss = { activeOverlay = null },
        onConfirm = { commit("account", it, if (it.isEmpty()) "已清空默认资产" else "默认资产已设为「$it」") },
    )
    // 完整提示词编辑器：预填当前完整生效文本（默认 = 内置 + 清单注入），保存后整体生效
    PromptEditorDialog(
        initial = s.customPrompt.ifBlank { AiClient.defaultFullSystemPrompt(s) },
        show = activeOverlay == SettingsOverlay.EditField("prompt"),
        backdrop = backdrop,
        onDismiss = { activeOverlay = null },
        onSave = { value ->
            commit("prompt", value, if (value.isEmpty()) "已恢复默认 Prompt" else "已保存自定义 Prompt")
            activeOverlay = null
        },
    )
    TwoFieldEditDialog(
        title = "自定义服务商",
        backdrop = backdrop,
        label1 = "名称（如：我的中转站）",
        initial1 = "",
        label2 = "API 地址（如：https://api.example.com/v1）",
        initial2 = "",
        show = activeOverlay == SettingsOverlay.CustomProviderDialog,
        onDismiss = { activeOverlay = null },
        onConfirm = { name, baseUrl ->
            if (name.isNotBlank() && baseUrl.isNotBlank()) {
                scope.launch {
                    SettingsStore.setProvider(context, "custom", name, baseUrl)
                    settings = SettingsStore.load(context)
                    clearDiag()
                    activeOverlay = SettingsOverlay.ModelSheet
                }
            }
        },
    )
    OverlayDialog(
        title = "清空历史记录",
        show = activeOverlay == SettingsOverlay.ClearHistoryDialog,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = { activeOverlay = null },
    ) {
        Column {
            Text(
                text = "将删除全部 $historyCount 条本地识别与发送记录，且无法恢复。确定清空吗？",
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "取消",
                    onClick = { activeOverlay = null },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "清空",
                    onClick = {
                        val cleared = historyCount
                        activeOverlay = null
                        scope.launch {
                            HistoryStore.clear(context)
                            historyCount = 0
                            showToastMessage("已清空 $cleared 条历史记录")
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColors(
                        color = Color.Transparent,
                        textColor = MiuixTheme.colorScheme.error,
                    ),
                )
            }
        }
    }
}

/** 诊断状态小徽标：以柔和底色 + 文本同时表达语义（不只依赖颜色） */
@Composable
private fun DiagBadge(result: DiagResult) {
    val color = when (result.status) {
        DiagStatus.SUCCESS -> Color(AppColors.SUCCESS)
        DiagStatus.WARNING -> Color(AppColors.WARNING)
        DiagStatus.ERROR -> MiuixTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = result.badge,
            style = MiuixTheme.textStyles.footnote2,
            color = color,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 默认资产编辑对话框：若已维护账户清单，提供快捷点选与清空；同时支持手动输入 */
@Composable
private fun DefaultAccountDialog(
    initial: String,
    accounts: List<String>,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val draft = remember { TextFieldState(initial) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(show) {
        if (show) {
            draft.edit { replace(0, length, initial) }
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val colors = MiuixTheme.colorScheme
    OverlayDialog(
        title = "默认资产",
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = "留空时优先使用 AI 识别到的账户名称",
                style = MiuixTheme.textStyles.footnote1,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            GlassTextField(
                state = draft,
                label = "如：微信零钱",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            if (accounts.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val current = draft.text.toString().trim()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (current.isEmpty()) colors.primary.copy(alpha = 0.16f)
                                else colors.onSurface.copy(alpha = 0.06f),
                            )
                            .clickable { draft.edit { replace(0, length, "") } }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "不设置",
                            style = MiuixTheme.textStyles.footnote2,
                            color = if (current.isEmpty()) colors.primary else colors.onSurface,
                            maxLines = 1,
                        )
                    }
                    accounts.forEach { acc ->
                        val active = current == acc
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) colors.primary.copy(alpha = 0.16f)
                                    else colors.onSurface.copy(alpha = 0.06f),
                                )
                                .clickable { draft.edit { replace(0, length, acc) } }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = acc,
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (active) colors.primary else colors.onSurface,
                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = "确定",
                    onClick = {
                        onConfirm(draft.text.toString().trim())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

/**
 * 完整 System Prompt 编辑器（玻璃对话框）。
 * 仅在打开时重置草稿，避免退场动画期间内容闪烁。
 */
@Composable
private fun PromptEditorDialog(
    initial: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val draft = remember { TextFieldState(initial) }

    LaunchedEffect(show) {
        if (show) {
            draft.edit { replace(0, length, initial) }
        }
    }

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
                    text = "重置",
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
