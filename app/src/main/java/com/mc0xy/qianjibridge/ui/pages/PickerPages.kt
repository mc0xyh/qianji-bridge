package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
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
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.ModelIcon
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import com.mc0xy.qianjibridge.ui.components.SettingsEditDialog
import com.mc0xy.qianjibridge.ui.components.TwoFieldEditDialog
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class ModelRow(val id: String, val name: String)

@Composable
fun ProviderPickerPage(
    onBack: () -> Unit,
    onPicked: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var providers by remember { mutableStateOf<List<ModelsDevProvider>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var showCustomDialog by remember { mutableStateOf(false) }

    LaunchedEffect(attempt) {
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
        expanded = false
        onPicked()
    }

    Scaffold(topBar = { SmallTopAppBar(title = "选择服务商", navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            SearchBar(
                inputField = {
                    InputField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = { expanded = false },
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        label = "搜索服务商",
                    )
                },
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                val results = remember(providers, query) {
                    providers?.filter {
                        query.isBlank() ||
                            it.name.orEmpty().contains(query, true) ||
                            it.id.orEmpty().contains(query, true)
                    }.orEmpty()
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.id.orEmpty() }) { p ->
                        val id = p.id.orEmpty()
                        val name = p.name ?: id
                        BasicComponent(
                            title = name,
                            summary = "${p.models.size} 个模型",
                            startAction = { ProviderIcon(providerId = id, name = name, size = 28.dp) },
                            onClick = { pick(id, name) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            when {
                loading -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(64.dp))
                    CircularProgressIndicator(modifier = Modifier.height(48.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("正在加载 models.dev 数据…", style = MiuixTheme.textStyles.main)
                }
                loadError != null -> Column(Modifier.padding(24.dp)) {
                    Text("加载失败：$loadError", color = MiuixTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "离线时会自动使用内置数据；也可以点击重试。",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { attempt++ }) { Text("重试") }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // 固定首项：自定义 OpenAI 兼容服务商
                    item(key = "customProvider") {
                        BasicComponent(
                            title = "自定义服务商…",
                            summary = "任意 OpenAI 兼容接口（中转/聚合/自建）",
                            onClick = { showCustomDialog = true },
                        )
                    }
                    items(providers.orEmpty(), key = { it.id.orEmpty() }) { p ->
                        val id = p.id.orEmpty()
                        val name = p.name ?: id
                        BasicComponent(
                            title = name,
                            summary = "${p.models.size} 个模型",
                            startAction = { ProviderIcon(providerId = id, name = name, size = 28.dp) },
                            onClick = { pick(id, name) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }

    TwoFieldEditDialog(
        title = "自定义服务商",
        label1 = "名称（如：我的中转站）",
        initial1 = "",
        label2 = "API 地址（如：https://api.example.com/v1）",
        initial2 = "",
        show = showCustomDialog,
        onDismiss = { showCustomDialog = false },
        onConfirm = { name, baseUrl ->
            if (name.isNotBlank() && baseUrl.isNotBlank()) {
                scope.launch {
                    SettingsStore.setProvider(context, "custom", name, baseUrl)
                }
                onPicked()
            }
        },
    )
}

@Composable
fun ModelPickerPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf<com.mc0xy.qianjibridge.data.AppSettings?>(null) }
    var providers by remember { mutableStateOf<List<ModelsDevProvider>?>(null) }
    var models by remember { mutableStateOf<List<ModelRow>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var showManualDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        settings = SettingsStore.load(context)
        providers = ModelsDevRepository.snapshot(context).getOrNull()
    }

    Scaffold(topBar = { SmallTopAppBar(title = "选择模型", navigationIcon = { BackButton(onBack) }) }) { padding ->
        val s = settings
        if (s == null) {
            Column(Modifier.fillMaxSize()) {}
            return@Scaffold
        }
        val devProvider = s.providerId.takeIf { it.isNotBlank() && it != "custom" }?.let { pid ->
            providers?.firstOrNull { it.id == pid }
        }

        // 模型列表：优先 GET {baseUrl}/models 实时拉取；失败回退 models.dev 数据
        LaunchedEffect(attempt, s.baseUrl, s.apiKey) {
            if (s.baseUrl.isBlank()) {
                loadError = "请先在设置中填写 API 地址"
                models = null
                loading = false
                return@LaunchedEffect
            }
            loading = true
            loadError = null
            AiClient.fetchModels(s.baseUrl, s.apiKey).fold(
                onSuccess = { ids ->
                    models = ids.map { ModelRow(it, it) }
                    loading = false
                },
                onFailure = { e ->
                    val fallback = devProvider?.let { p ->
                        val list = if (s.visionOnly) ModelsDevRepository.visionModels(p) else p.models.values.toList()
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

        fun choose(id: String) {
            scope.launch { SettingsStore.setModel(context, id) }
            expanded = false
            onBack()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            SearchBar(
                inputField = {
                    InputField(
                        query = query,
                        onQueryChange = { query = it },
                        onSearch = { expanded = false },
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        label = "搜索模型",
                    )
                },
                expanded = expanded,
                onExpandedChange = { expanded = it },
            ) {
                val results = remember(models, query) {
                    models.orEmpty().filter {
                        query.isBlank() || it.name.contains(query, true) || it.id.contains(query, true)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(results, key = { it.id }) { m ->
                        BasicComponent(
                            title = m.name,
                            summary = if (s.model == m.id) m.id + "（当前）" else m.id,
                            startAction = { ModelIcon(modelId = m.id, providerId = s.providerId, size = 28.dp) },
                            onClick = { choose(m.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            when {
                loading -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(64.dp))
                    CircularProgressIndicator(modifier = Modifier.height(48.dp))
                    Spacer(Modifier.height(16.dp))
                    Text("正在从 ${s.baseUrl} 拉取模型列表…", style = MiuixTheme.textStyles.main)
                }
                models == null -> Column(Modifier.padding(24.dp)) {
                    Text(loadError.orEmpty(), color = MiuixTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { attempt++ }) { Text("重试") }
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (loadError != null) {
                        item(key = "fallbackNote") {
                            Text(
                                text = loadError.orEmpty(),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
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
                    items(models.orEmpty(), key = { it.id }) { m ->
                        BasicComponent(
                            title = m.name,
                            summary = if (s.model == m.id) m.id + "（当前）" else m.id,
                            startAction = { ModelIcon(modelId = m.id, providerId = s.providerId, size = 28.dp) },
                            onClick = { choose(m.id) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }

    SettingsEditDialog(
        title = "模型 ID",
        initial = "",
        show = showManualDialog,
        onDismiss = { showManualDialog = false },
        onConfirm = { id ->
            if (id.isNotBlank()) {
                scope.launch { SettingsStore.setModel(context, id) }
                onBack()
            }
        },
        keyboardType = KeyboardType.Ascii,
    )
}
