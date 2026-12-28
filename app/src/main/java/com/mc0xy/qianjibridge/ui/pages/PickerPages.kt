package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.ModelsDevProvider
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
                // 展开态：搜索结果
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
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

            // 收起态：完整列表 / 加载 / 错误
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
                else -> {
                    val all = providers.orEmpty()
                    LazyColumn(
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(all, key = { it.id.orEmpty() }) { p ->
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
    }
}

@Composable
fun ModelPickerPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf<com.mc0xy.qianjibridge.data.AppSettings?>(null) }
    var providers by remember { mutableStateOf<List<ModelsDevProvider>?>(null) }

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
        val provider = s.providerId.takeIf { it.isNotBlank() }?.let { pid ->
            providers?.firstOrNull { it.id == pid }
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
                val results = remember(provider, s.visionOnly, query) {
                    val all = if (s.visionOnly) {
                        provider?.let { ModelsDevRepository.visionModels(it) }.orEmpty()
                    } else {
                        provider?.models?.values?.toList().orEmpty()
                    }
                    all.filter {
                        query.isBlank() || (it.name ?: it.id).contains(query, true) || it.id.contains(query, true)
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results, key = { it.id }) { m ->
                        val selected = s.model == m.id
                        BasicComponent(
                            title = m.name ?: m.id,
                            summary = m.id + if (selected) "（当前）" else "",
                            onClick = {
                                scope.launch { SettingsStore.setModel(context, m.id) }
                                expanded = false
                                onBack()
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            if (provider == null) {
                Text(
                    "未找到提供商数据，请先在设置中选择服务商，或刷新模型数据。",
                    modifier = Modifier.padding(24.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                return@Column
            }

            val all = remember(provider, s.visionOnly) {
                if (s.visionOnly) ModelsDevRepository.visionModels(provider) else provider.models.values.toList()
            }
            if (all.isEmpty() && s.visionOnly) {
                Text(
                    "该服务商暂无图片输入模型，可展开搜索并关闭过滤查看全部。",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "visionFilter") {
                    Card {
                        BasicComponent(
                            title = "仅显示支持图片的模型",
                            endActions = {
                                Switch(checked = s.visionOnly, onCheckedChange = { v ->
                                    scope.launch {
                                        SettingsStore.setVisionOnly(context, v)
                                        settings = SettingsStore.load(context)
                                    }
                                })
                            },
                        )
                    }
                }
                items(all, key = { it.id }) { m ->
                    val selected = s.model == m.id
                    BasicComponent(
                        title = m.name ?: m.id,
                        summary = m.id + if (selected) "（当前）" else "",
                        onClick = {
                            scope.launch { SettingsStore.setModel(context, m.id) }
                            onBack()
                        },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}
