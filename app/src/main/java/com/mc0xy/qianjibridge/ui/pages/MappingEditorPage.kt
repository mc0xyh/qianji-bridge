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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.CategoryMapping
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BackButton
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 分类/账户映射共用编辑页。
 * @param onChange 提交新的完整映射列表（调用方负责持久化与刷新）
 */
@Composable
fun MappingEditorPage(
    title: String,
    hint: String,
    mappings: List<CategoryMapping>,
    onBack: () -> Unit,
    onChange: (List<CategoryMapping>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val fromState = rememberTextFieldState()
    val toState = rememberTextFieldState()

    fun submit() {
        val from = fromState.text.toString().trim()
        val to = toState.text.toString().trim()
        if (from.isNotEmpty() && to.isNotEmpty()) {
            val next = mappings.filter { it.from != from } + CategoryMapping(from, to)
            onChange(next)
            fromState.edit { replace(0, length, "") }
            toState.edit { replace(0, length, "") }
        }
    }

    Scaffold(topBar = { SmallTopAppBar(title = title, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            Text(
                text = hint,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Card(modifier = Modifier.padding(horizontal = 12.dp)) {
                TextField(
                    state = fromState,
                    label = "AI 识别名（如：咖啡、外卖、微信）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
                TextField(
                    state = toState,
                    label = "钱迹真实名（如：三餐/::/午餐、微信零钱）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
                Row(Modifier.padding(12.dp)) {
                    Button(onClick = { submit() }) { Text("添加映射") }
                }
            }
            Spacer(Modifier.padding(vertical = 8.dp))
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(mappings, key = { it.from }) { m ->
                    Card(
                        insideMargin = PaddingValues(12.dp),
                        pressFeedbackType = PressFeedbackType.None,
                        modifier = Modifier.animateItem(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(text = m.from, style = MiuixTheme.textStyles.main)
                                Text(
                                    text = "→ ${m.to}",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { onChange(mappings - m) }) { Text("删除") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryMappingPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mappings by remember { mutableStateOf<List<CategoryMapping>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        mappings = SettingsStore.load(context).mappings
        loaded = true
    }

    if (!loaded) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    MappingEditorPage(
        title = "分类映射",
        hint = "AI 识别出的分类名 → 钱迹里的真实分类名（支持一二级：三餐/::/午餐）",
        mappings = mappings,
        onBack = onBack,
        onChange = { next ->
            scope.launch {
                SettingsStore.setMappings(context, next)
                mappings = next
            }
        },
    )
}

@Composable
fun AccountMappingPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mappings by remember { mutableStateOf<List<CategoryMapping>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        mappings = SettingsStore.load(context).accountMappings
        loaded = true
    }

    if (!loaded) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    MappingEditorPage(
        title = "账户映射",
        hint = "AI 识别出的账户名 → 钱迹里的真实资产名（如：微信 → 微信零钱、招行 → 招商银行储蓄卡）",
        mappings = mappings,
        onBack = onBack,
        onChange = { next ->
            scope.launch {
                SettingsStore.setAccountMappings(context, next)
                mappings = next
            }
        },
    )
}
