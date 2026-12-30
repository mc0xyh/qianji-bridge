package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.data.ModelsDevProvider
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BasicInputField
import com.mc0xy.qianjibridge.ui.components.ModelIcon
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import com.mc0xy.qianjibridge.ui.components.SettingsEditDialog
import com.mc0xy.qianjibridge.ui.theme.AppColors
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * 模型列表项。
 * @param supportsVision true=支持图片输入，false=据 models.dev 确认不支持（不可选），null=未收录（保留可选）
 */
private data class ModelRow(
    val id: String,
    val name: String,
    val supportsVision: Boolean?,
)

private fun List<ModelRow>.sortedByVision(): List<ModelRow> = sortedWith(
    compareBy<ModelRow>(
        {
            when (it.supportsVision) {
                true -> 0
                null -> 1
                false -> 2
            }
        },
        { it.name.lowercase() },
    ),
)

/**
 * 选择服务商 GlassBottomSheet。
 * @param onPicked 选定后回调（设置页据此打开模型选择 Sheet）
 * @param onAddCustom 打开自定义服务商对话框
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun ProviderSheet(
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onPicked: () -> Unit,
    onAddCustom: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var providers by remember { mutableStateOf<List<ModelsDevProvider>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt, show) {
        if (!show) return@LaunchedEffect
        loading = true
        loadError = null
        ModelsDevRepository.snapshot(context).fold(
            onSuccess = { providers = it; loading = false },
            onFailure = { loadError = it.message; loading = false },
        )
    }

    fun pick(providerId: String, name: String) {
        scope.launch {
            SettingsStore.setProvider(context, providerId, name, ModelsDevRepository.suggestBaseUrl(providerId))
            onPicked()
        }
    }

    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.65f).dp.coerceIn(320.dp, 540.dp)
    GlassBottomSheet(
        show = show,
        backdrop = backdrop,
        title = "选择服务商",
        onDismissRequest = onDismiss,
        endAction = {
            GlassIconButton(onClick = onDismiss) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = "关闭",
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .imePadding()
                .padding(innerPadding),
        ) {
            BasicInputField(
                query = query,
                onQueryChange = { query = it },
                label = "搜索服务商",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            // 搜索过滤缓存于 remember，避免每次重组全量过滤
            val filteredProviders = remember(providers, query) {
                val q = query.trim()
                providers?.filter { p ->
                    q.isBlank() ||
                        (p.name ?: p.id.orEmpty()).contains(q, ignoreCase = true) ||
                        p.id.orEmpty().contains(q, ignoreCase = true)
                }.orEmpty()
            }
            when {
                loading -> Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    InfiniteProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("正在加载 models.dev 数据…", style = MiuixTheme.textStyles.main)
                }
                loadError != null -> Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("加载失败：$loadError", color = MiuixTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { attempt++ }) { Text("重试") }
                }
                else -> {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .overScrollVertical()
                            .verticalScrollBar(state = listState, interactive = false),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item(key = "customProvider") {
                        Card {
                            ArrowPreference(
                                title = "自定义服务商",
                                summary = "任意 OpenAI 兼容接口（中转/聚合/自建）",
                                onClick = onAddCustom,
                            )
                        }
                    }
                    item(key = "providerSectionTitle") {
                        SectionTitle(
                            text = if (query.isBlank()) "全部服务商" else "匹配结果（${filteredProviders.size}）",
                            topPadding = 4.dp,
                            bottomPadding = 0.dp,
                        )
                    }
                    items(filteredProviders, key = { it.id.orEmpty() }) { p ->
                        val id = p.id.orEmpty()
                        val name = p.name ?: id
                        Card(modifier = Modifier.animateItem()) {
                            BasicComponent(
                                title = name,
                                summary = "${p.models.size} 个模型",
                                startAction = {
                                    SheetIconBox {
                                        ProviderIcon(providerId = id, name = name, size = 24.dp)
                                    }
                                },
                                onClick = { pick(id, name) },
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

/**
 * 选择模型 GlassBottomSheet：GET {baseUrl}/models 实时拉取，失败回退 models.dev 数据。
 * 结合 models.dev 标注图片输入能力：支持图片排在前面，确认不支持图片的置灰不可选。
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun ModelSheet(
    show: Boolean,
    backdrop: Backdrop?,
    providerId: String,
    baseUrl: String,
    apiKey: String,
    currentModel: String,
    onDismiss: () -> Unit,
    onModelChosen: (String) -> Unit,
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var models by remember { mutableStateOf<List<ModelRow>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var showManualDialog by remember { mutableStateOf(false) }

    LaunchedEffect(attempt, show, baseUrl, apiKey, providerId) {
        if (!show) return@LaunchedEffect
        if (baseUrl.isBlank()) {
            loadError = "请先在设置中填写 API 地址"
            models = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        loadError = null
        val allProviders = ModelsDevRepository.snapshot(context).getOrNull().orEmpty()
        val devProvider = if (providerId != "custom") {
            allProviders.firstOrNull { it.id == providerId }
        } else {
            null
        }
        AiClient.fetchModels(baseUrl, apiKey).fold(
            onSuccess = { ids ->
                val supportMap = ModelsDevRepository.resolveVisionSupport(allProviders, ids)
                models = ids.map { id ->
                    ModelRow(id = id, name = id, supportsVision = supportMap[id])
                }.sortedByVision()
                loading = false
            },
            onFailure = { e ->
                val fallback = devProvider?.models?.values?.map { m ->
                    ModelRow(
                        id = m.id,
                        name = m.name ?: m.id,
                        supportsVision = ModelsDevRepository.supportsImage(m),
                    )
                }?.sortedByVision()
                if (fallback.isNullOrEmpty()) {
                    models = null
                    loadError = "拉取失败：${e.message}"
                } else {
                    models = fallback
                    loadError = "接口拉取失败（${e.message}），已使用 models.dev 离线数据"
                }
                loading = false
            },
        )
    }

    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.65f).dp.coerceIn(320.dp, 540.dp)
    GlassBottomSheet(
        show = show,
        backdrop = backdrop,
        title = "选择模型",
        onDismissRequest = onDismiss,
        endAction = {
            GlassIconButton(onClick = onDismiss) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = "关闭",
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .imePadding()
                .padding(innerPadding),
        ) {
            BasicInputField(
                query = query,
                onQueryChange = { query = it },
                label = "搜索模型",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            val filteredModels = remember(models, query) {
                val q = query.trim()
                models?.filter { m ->
                    q.isBlank() || m.id.contains(q, ignoreCase = true) || m.name.contains(q, ignoreCase = true)
                }.orEmpty()
            }
            when {
                loading -> Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    InfiniteProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("正在从服务商拉取模型列表…", style = MiuixTheme.textStyles.main)
                }
                models == null -> Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(loadError.orEmpty(), color = MiuixTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { attempt++ }) { Text("重试") }
                }
                else -> {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .overScrollVertical()
                            .verticalScrollBar(state = listState, interactive = false),
                        overscrollEffect = null,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (loadError != null) {
                        item(key = "fallbackNote") {
                            Text(
                                text = loadError.orEmpty(),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                    item(key = "manualEntry") {
                        Card {
                            ArrowPreference(
                                title = "手动输入模型 ID",
                                summary = "列表里找不到时使用",
                                onClick = { showManualDialog = true },
                            )
                        }
                    }
                    item(key = "modelSectionTitle") {
                        val visionCount = filteredModels.count { it.supportsVision == true }
                        val sectionText = buildString {
                            if (query.isBlank()) {
                                append("全部模型（${filteredModels.size}）")
                            } else {
                                append("匹配结果（${filteredModels.size}）")
                            }
                            if (visionCount > 0) {
                                append(" · $visionCount 个支持图片")
                            }
                        }
                        SectionTitle(
                            text = sectionText,
                            topPadding = 4.dp,
                            bottomPadding = 0.dp,
                        )
                    }
                    items(filteredModels, key = { it.id }) { m ->
                        val isCurrent = currentModel == m.id
                        val isSelectable = m.supportsVision != false
                        // 避免标题与副标题显示完全相同的模型 ID
                        val summary = when {
                            m.name != m.id -> m.id
                            isCurrent -> "当前使用"
                            else -> null
                        }
                        Card(modifier = Modifier.animateItem()) {
                            BasicComponent(
                                title = m.name,
                                summary = summary,
                                enabled = isSelectable,
                                startAction = {
                                    SheetIconBox(
                                        modifier = if (isSelectable) Modifier else Modifier.alpha(0.4f),
                                    ) {
                                        ModelIcon(modelId = m.id, providerId = providerId, size = 24.dp)
                                    }
                                },
                                endActions = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        VisionBadge(m.supportsVision)
                                        if (isCurrent) {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                                                contentDescription = "当前模型",
                                                tint = MiuixTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                },
                                onClick = if (isSelectable) ({ onModelChosen(m.id) }) else null,
                            )
                        }
                    }
                }
                }
            }
        }
    }

    SettingsEditDialog(
        title = "模型 ID",
        backdrop = backdrop,
        initial = "",
        show = showManualDialog,
        onDismiss = { showManualDialog = false },
        onConfirm = { id -> if (id.isNotBlank()) onModelChosen(id) },
        keyboardType = KeyboardType.Ascii,
    )
}

/** 图片识别能力标签：支持=绿，确认不支持=红，未收录=中性灰（保持可选） */
@Composable
private fun VisionBadge(supportsVision: Boolean?) {
    val colors = MiuixTheme.colorScheme
    val (label, tint) = when (supportsVision) {
        true -> "支持图片" to Color(AppColors.SUCCESS)
        false -> "不支持图片" to colors.error
        null -> "未知" to colors.onSurfaceVariantSummary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = tint,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/** 弹层列表行图标容器：柔和圆角底衬 + 统一留白，避免粗重黑图标直接贴着文字 */
@Composable
private fun SheetIconBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .padding(end = 4.dp)
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
