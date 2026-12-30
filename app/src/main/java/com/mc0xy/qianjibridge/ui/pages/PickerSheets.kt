package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.data.ModelsDevProvider
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BasicInputField
import com.mc0xy.qianjibridge.ui.components.ModelIcon
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import com.mc0xy.qianjibridge.ui.components.SettingsEditDialog
import com.mc0xy.qianjibridge.ui.components.TwoFieldEditDialog
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class ModelRow(val id: String, val name: String)

/**
 * 选择服务商 GlassBottomSheet。
 * @param onPicked 选定后回调（设置页据此打开模型选择 Sheet）
 * @param onAddCustom 打开自定义服务商对话框
 */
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
        }
        onPicked()
    }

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
                .heightIn(max = 460.dp)
                .imePadding()
                .padding(innerPadding),
        ) {
            BasicInputField(
                query = query,
                onQueryChange = { query = it },
                label = "搜索服务商",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "customProvider") {
                        BasicComponent(
                            title = "自定义服务商…",
                            summary = "任意 OpenAI 兼容接口（中转/聚合/自建）",
                            onClick = onAddCustom,
                        )
                    }
                    items(filteredProviders, key = { it.id.orEmpty() }) { p ->
                        val id = p.id.orEmpty()
                        val name = p.name ?: id
                        BasicComponent(
                            title = name,
                            summary = "${p.models.size} 个模型",
                            startAction = { ProviderIcon(providerId = id, name = name, size = 40.dp) },
                            onClick = { pick(id, name) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 选择模型 GlassBottomSheet：GET {baseUrl}/models 实时拉取，失败回退 models.dev 数据。
 */
@Composable
fun ModelSheet(
    show: Boolean,
    backdrop: Backdrop?,
    providerId: String,
    baseUrl: String,
    apiKey: String,
    visionOnly: Boolean,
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
    var devProvider by remember { mutableStateOf<ModelsDevProvider?>(null) }

    LaunchedEffect(Unit) {
        if (providerId != "custom") {
            devProvider = ModelsDevRepository.snapshot(context).getOrNull()?.firstOrNull { it.id == providerId }
        }
    }

    LaunchedEffect(attempt, show, baseUrl, apiKey) {
        if (!show) return@LaunchedEffect
        if (baseUrl.isBlank()) {
            loadError = "请先在设置中填写 API 地址"
            models = null
            loading = false
            return@LaunchedEffect
        }
        loading = true
        loadError = null
        AiClient.fetchModels(baseUrl, apiKey).fold(
            onSuccess = { ids ->
                models = ids.map { ModelRow(it, it) }
                loading = false
            },
            onFailure = { e ->
                val fallback = devProvider?.let { p ->
                    val list = if (visionOnly) ModelsDevRepository.visionModels(p) else p.models.values.toList()
                    list.map { ModelRow(it.id, it.name ?: it.id) }
                }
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
                .heightIn(max = 460.dp)
                .imePadding()
                .padding(innerPadding),
        ) {
            BasicInputField(
                query = query,
                onQueryChange = { query = it },
                label = "搜索模型",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            val filteredModels = remember(models, query) {
                val q = query.trim()
                models?.filter { m ->
                    q.isBlank() || m.id.contains(q, ignoreCase = true) || m.name.contains(q, ignoreCase = true)
                }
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
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (loadError != null) {
                        item(key = "fallbackNote") {
                            Text(
                                text = loadError.orEmpty(),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                    item(key = "manualEntry") {
                        BasicComponent(
                            title = "手动输入模型 ID…",
                            summary = "列表里找不到时使用",
                            onClick = { showManualDialog = true },
                        )
                    }
                    items(filteredModels.orEmpty(), key = { it.id }) { m ->
                        BasicComponent(
                            title = m.name,
                            summary = if (currentModel == m.id) m.id + "（当前）" else m.id,
                            startAction = { ModelIcon(modelId = m.id, providerId = providerId, size = 40.dp) },
                            onClick = { onModelChosen(m.id) },
                            modifier = Modifier.animateItem(),
                        )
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
