package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.BulkImportDialog
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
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
    val backdrop = rememberLayerBackdrop()
    var showBulkImport by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = title,
                expandable = false,
                progressiveBlur = true,
                backdrop = backdrop,
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        // 整页单个滚动容器：说明、添加卡、清单都在同一 LazyColumn 里，键盘弹出/长清单统一滚动
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = padding.calculateTopPadding() + 28.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hint") {
                Text(
                    text = hint,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            item(key = "addTitle") { SectionTitle(text = "添加") }
            item(key = "addCard") {
                Card {
                    GlassTextField(
                        state = inputState,
                        label = "名称（需与钱迹中完全一致）",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        Button(
                            onClick = {
                                val name = inputState.text.toString().trim()
                                if (name.isNotEmpty() && items.none { it == name }) {
                                    onChange(items + name)
                                    inputState.edit { replace(0, length, "") }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text("添加") }
                        Spacer(Modifier.padding(4.dp))
                        Button(
                            onClick = { showBulkImport = true },
                            modifier = Modifier.weight(1f),
                        ) { Text("批量导入") }
                    }
                    Text(
                        text = "「添加」逐个录入；「批量导入」粘贴整段文本，按换行/逗号/顿号自动拆分成多个名称，已有名称自动跳过。",
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    )
                }
            }
            item(key = "savedTitle") { SectionTitle(text = "已保存（${items.size}）") }
            if (items.isEmpty()) {
                item(key = "empty") {
                    Card {
                        Text(
                            text = "还没有添加任何名称",
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                item(key = "listCard") {
                    Card(modifier = Modifier.animateItem()) {
                        items.forEach { name ->
                            BasicComponent(
                                title = name,
                                endActions = {
                                    TextButton(text = "删除", onClick = { onChange(items - name) })
                                },
                            )
                        }
                    }
                }
            }
            item(key = "bottomSpacer") { Spacer(Modifier.padding(12.dp)) }
        }

        // 弹层必须位于 Scaffold 内容树内（MiuixPopupHost 挂载）
        BulkImportDialog(
            title = "批量导入",
            hint = "每行一个名称，也支持用逗号、顿号分隔；已存在的名称会自动跳过。",
            show = showBulkImport,
            backdrop = backdrop,
            onDismiss = { showBulkImport = false },
            onConfirm = { names ->
                val next = (items + names).distinct()
                onChange(next)
            },
        )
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
        hint = "维护钱迹里实际存在的分类名（可含一二级，用 /::/ 分隔，如：三餐/::/午餐）。保存后自动注入 AI 提示词，识别结果优先从中匹配。",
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
        hint = "维护钱迹里实际存在的资产名（如：微信零钱、招商银行储蓄卡）。保存后自动注入 AI 提示词，识别结果优先从中匹配。",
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
