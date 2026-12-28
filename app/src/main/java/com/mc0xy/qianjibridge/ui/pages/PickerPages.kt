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
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.ModelsDevProvider
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.ProviderIcon
import com.mc0xy.qianjibridge.ui.components.SettingRow
import com.mc0xy.qianjibridge.ui.components.SwitchRow
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ProviderPickerPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString()
    var loadError by remember { mutableStateOf<String?>(null) }
    val providers by androidx.compose.runtime.produceState<List<ModelsDevProvider>?>(initialValue = null) {
        ModelsDevRepository.snapshot(context).fold(
            onSuccess = { value = it },
            onFailure = { loadError = it.message },
        )
    }

    Scaffold(topBar = { TopAppBar(title = "选择服务商", navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            TextField(
                state = searchState,
                label = "搜索服务商",
                useLabelAsPlaceholder = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            // 重过滤缓存于 remember，避免每次重组都全量过滤
            val filtered = remember(providers, query) {
                providers
                    ?.filter {
                        query.isBlank() ||
                            it.name.orEmpty().contains(query, true) ||
                            it.id.orEmpty().contains(query, true)
                    }
                    .orEmpty()
            }
            if (loadError != null) {
                Column(Modifier.padding(24.dp)) {
                    Text("加载失败：$loadError", color = MiuixTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                    Text("可在设置中点击「刷新模型数据」重试，离线时使用内置数据。")
                }
            } else if (providers == null) {
                Column(Modifier.padding(24.dp)) { Text("正在加载 models.dev 数据…") }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id.orEmpty() }) { p ->
                        val id = p.id.orEmpty()
                        val name = p.name ?: id
                        SettingRow(
                            title = name,
                            summary = "${p.models.size} 个模型",
                            onClick = {
                                scope.launch {
                                    SettingsStore.setProvider(context, id, name, ModelsDevRepository.suggestBaseUrl(id))
                                }
                                onBack()
                            },
                            startAction = { ProviderIcon(providerId = id, name = name, size = 28.dp) },
                        )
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
    val searchState = rememberTextFieldState()
    val query = searchState.text.toString()
    var settings by remember { mutableStateOf<com.mc0xy.qianjibridge.data.AppSettings?>(null) }
    var providers by remember { mutableStateOf<List<ModelsDevProvider>?>(null) }

    LaunchedEffect(Unit) {
        settings = SettingsStore.load(context)
        providers = ModelsDevRepository.snapshot(context).getOrNull()
    }

    Scaffold(topBar = { TopAppBar(title = "选择模型", navigationIcon = { BackButton(onBack) }) }) { padding ->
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
            TextField(
                state = searchState,
                label = "搜索模型",
                useLabelAsPlaceholder = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            SwitchRow(
                title = "仅显示支持图片的模型",
                checked = s.visionOnly,
                onChange = { v ->
                    scope.launch {
                        SettingsStore.setVisionOnly(context, v)
                        settings = SettingsStore.load(context)
                    }
                },
            )
            if (provider == null) {
                Text(
                    "未找到提供商数据，请先在设置中选择服务商，或刷新模型数据。",
                    modifier = Modifier.padding(24.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                return@Scaffold
            }

            // 过滤/排序结果缓存于 remember，键为真实输入（规范：重过滤移出列表组合）
            val all = remember(provider, s.visionOnly) {
                if (s.visionOnly) ModelsDevRepository.visionModels(provider) else provider.models.values.toList()
            }
            val filtered = remember(all, query) {
                all.filter {
                    query.isBlank() || (it.name ?: it.id).contains(query, true) || it.id.contains(query, true)
                }
            }
            if (all.isEmpty() && s.visionOnly) {
                Text(
                    "该服务商暂无图片输入模型，可关闭上方过滤查看全部。",
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { m ->
                    val selected = s.model == m.id
                    SettingRow(
                        title = m.name ?: m.id,
                        summary = m.id + if (selected) "（当前）" else "",
                        onClick = {
                            scope.launch { SettingsStore.setModel(context, m.id) }
                            onBack()
                        },
                    )
                }
            }
        }
    }
}
