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
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 名称清单编辑页（管理分类 / 管理账户共用）。
 * 用户直接维护钱迹里实际存在的名称，识别时自动注入 prompt 约束并做匹配。
 */
@Composable
fun NameListEditorPage(
    title: String,
    hint: String,
    items: List<String>,
    onBack: () -> Unit,
    onChange: (List<String>) -> Unit,
) {
    val inputState = rememberTextFieldState()

    Scaffold(topBar = { SmallTopAppBar(title = title, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(top = padding.calculateTopPadding()),
        ) {
            SectionTitle(text = "添加")
            Card(modifier = Modifier.padding(horizontal = 12.dp)) {
                TextField(
                    state = inputState,
                    label = "名称（需与钱迹中完全一致）",
                    useLabelAsPlaceholder = true,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(8.dp),
                )
                Row(Modifier.padding(12.dp)) {
                    Button(onClick = {
                        val name = inputState.text.toString().trim()
                        if (name.isNotEmpty() && items.none { it == name }) {
                            onChange(items + name)
                            inputState.edit { replace(0, length, "") }
                        }
                    }) { Text("添加") }
                }
            }
            Spacer(Modifier.padding(vertical = 8.dp))
            SectionTitle(text = "已保存（${items.size}）")
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it }) { name ->
                    Card(insideMargin = PaddingValues(12.dp), modifier = Modifier.animateItem()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = name, style = MiuixTheme.textStyles.main, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { onChange(items - name) }) { Text("删除") }
                        }
                    }
                }
                if (items.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "还没有添加任何名称",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(12.dp),
                        )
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
    var items by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        items = SettingsStore.load(context).customCategories
        loaded = true
    }

    if (!loaded) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    NameListEditorPage(
        title = "管理分类",
        hint = "维护钱迹里实际存在的分类名（可含一二级，用 /::/ 分隔，如：三餐/::/午餐）。\n保存后自动注入 AI 提示词，识别结果优先从中匹配。",
        items = items,
        onBack = onBack,
        onChange = { next ->
            scope.launch {
                SettingsStore.setCustomCategories(context, next)
                items = next
            }
        },
    )
}

@Composable
fun AccountMappingPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<String>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        items = SettingsStore.load(context).customAccounts
        loaded = true
    }

    if (!loaded) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    NameListEditorPage(
        title = "管理账户",
        hint = "维护钱迹里实际存在的资产名（如：微信零钱、招商银行储蓄卡）。\n保存后自动注入 AI 提示词，识别结果优先从中匹配。",
        items = items,
        onBack = onBack,
        onChange = { next ->
            scope.launch {
                SettingsStore.setCustomAccounts(context, next)
                items = next
            }
        },
    )
}
