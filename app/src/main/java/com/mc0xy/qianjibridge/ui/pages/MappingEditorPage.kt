package com.mc0xy.qianjibridge.ui.pages

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.toQianjiCatename
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.BasicInputField
import com.mc0xy.qianjibridge.ui.components.BulkImportDialog
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarResult
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.icon.symbol.Wallet
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

// ————————————————————————————————————————————————————————————
// 管理账户（保持平铺简洁列表）
// ————————————————————————————————————————————————————————————

/** 单一活跃弹层身份，避免多个弹窗状态互相冲突 */
private sealed interface NameListOverlay {
    data object Add : NameListOverlay
    data class Edit(val original: String) : NameListOverlay
    data object BulkImport : NameListOverlay
    data object ClearAll : NameListOverlay
}

/**
 * 账户名称清单管理页。
 * - 列表优先布局：右下角 GlassFAB 添加 + 顶栏「更多」菜单聚合批量操作
 * - 条目点击即可编辑重命名，右侧删除按钮即时删除并附带 Snackbar「撤销」恢复到原位置
 * - 列表 ≥ 6 项自动显示搜索框
 */
@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun NameListEditorPage(
    title: String,
    itemLabel: String,
    inputPlaceholder: String,
    hint: String,
    bulkHint: String,
    loading: Boolean,
    items: List<String>,
    onBack: () -> Unit,
    onChange: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val moreAnchor = rememberGlassPopupAnchor()

    var showMoreMenu by remember { mutableStateOf(false) }
    var activeOverlay by remember { mutableStateOf<NameListOverlay?>(null) }
    var lastEditTarget by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val latestItems by rememberUpdatedState(items)

    val editTarget = (activeOverlay as? NameListOverlay.Edit)?.original
    LaunchedEffect(editTarget) {
        if (editTarget != null) lastEditTarget = editTarget
    }

    fun showFeedback(message: String) {
        scope.launch {
            snackbarHostState.newestSnackbarData()?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun deleteWithUndo(target: String) {
        val index = items.indexOf(target)
        if (index < 0) return
        val next = items.toMutableList().apply { removeAt(index) }
        onChange(next)
        scope.launch {
            snackbarHostState.newestSnackbarData()?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "已删除「$target」",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                val cur = latestItems
                val restored = cur.toMutableList().apply {
                    add(index.coerceIn(0, size), target)
                }.distinct()
                onChange(restored)
            }
        }
    }

    val filteredItems = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items else items.filter { it.contains(q, ignoreCase = true) }
    }

    val menuEntries = remember(items, title, itemLabel) {
        val menuItems = buildList {
            add(
                DropdownItem(
                    text = "批量导入",
                    onClick = { activeOverlay = NameListOverlay.BulkImport },
                ),
            )
            if (items.isNotEmpty()) {
                add(
                    DropdownItem(
                        text = "复制全部",
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText(title, items.joinToString("\n")))
                            showFeedback("已复制 ${items.size} 个$itemLabel")
                        },
                    ),
                )
                add(
                    DropdownItem(
                        text = "清空全部",
                        onClick = { activeOverlay = NameListOverlay.ClearAll },
                    ),
                )
            }
        }
        listOf(DropdownEntry(items = menuItems))
    }

    val emptyIcon = remember { MiuixIcons.Symbol.Wallet.toImageVector() }
    val moreIcon = remember { MiuixIcons.Symbol.More.toImageVector() }
    val addIcon = remember { MiuixIcons.Symbol.Add.toImageVector() }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(state = snackbarHostState) },
            topBar = {
                GlassTopAppBar(
                    title = title,
                    expandable = false,
                    progressiveBlur = true,
                    scrollBehavior = scrollBehavior,
                    backdrop = backdrop,
                    navigationIcon = { BackButton(onBack) },
                    actions = {
                        GlassIconButton(
                            onClick = { showMoreMenu = !showMoreMenu },
                            modifier = Modifier.glassPopupAnchor(
                                anchor = moreAnchor,
                                cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                floating = true,
                            ),
                        ) {
                            Icon(
                                imageVector = moreIcon,
                                contentDescription = "更多操作",
                                modifier = Modifier
                                    .size(28.dp)
                                    .glassPopupAnchorContent(moreAnchor),
                            )
                        }
                    },
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = !loading && items.isNotEmpty(),
                    enter = scaleIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(tween(180)),
                    exit = scaleOut(targetScale = 0.7f, animationSpec = tween(140)) + fadeOut(tween(140)),
                ) {
                    GlassFloatingActionButton(
                        onClick = { activeOverlay = NameListOverlay.Add },
                        backdrop = backdrop,
                    ) {
                        Icon(
                            imageVector = addIcon,
                            tint = MiuixTheme.colorScheme.onPrimary,
                            contentDescription = "添加$itemLabel",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            },
        ) { padding ->
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator()
                }
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .background(MiuixTheme.colorScheme.surface)
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .verticalScrollBar(
                            state = listState,
                            trackPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
                            interactive = false,
                        )
                        .imePadding(),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = (if (items.isNotEmpty()) 88.dp else 24.dp) + padding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (items.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            EmptyStateBlock(
                                icon = emptyIcon,
                                title = "还没有添加$itemLabel",
                                hint = hint,
                                addText = "添加$itemLabel",
                                onBulkImport = { activeOverlay = NameListOverlay.BulkImport },
                                onAdd = { activeOverlay = NameListOverlay.Add },
                            )
                        }
                    } else {
                        if (items.size >= 6 || query.isNotEmpty()) {
                            item(key = "search", contentType = "search") {
                                BasicInputField(
                                    query = query,
                                    onQueryChange = { query = it },
                                    label = "搜索$itemLabel",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item(key = "hint", contentType = "hint") {
                            Text(
                                text = hint,
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                        item(key = "savedTitle", contentType = "header") {
                            val titleText = if (query.isBlank()) {
                                "已保存（${items.size}）· 点击编辑"
                            } else {
                                "匹配结果（${filteredItems.size}/${items.size}）"
                            }
                            SectionTitle(text = titleText, topPadding = 2.dp, bottomPadding = 0.dp)
                        }
                        if (filteredItems.isEmpty()) {
                            item(key = "noMatch", contentType = "empty") {
                                NoMatchCard(itemLabel = itemLabel, onClear = { query = "" })
                            }
                        } else {
                            item(key = "listCard", contentType = "list") {
                                Card(modifier = Modifier.animateItem()) {
                                    filteredItems.forEach { name ->
                                        BasicComponent(
                                            title = name,
                                            onClick = { activeOverlay = NameListOverlay.Edit(name) },
                                            endActions = {
                                                IconButton(onClick = { deleteWithUndo(name) }) {
                                                    Icon(
                                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                                        contentDescription = "删除",
                                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // —— Scaffold 托管的玻璃弹层（保持组合，仅通过 show 控制显隐）——
            NameItemDialog(
                title = "添加$itemLabel",
                placeholder = inputPlaceholder,
                hint = "需与钱迹中的资产名称完全一致",
                initial = "",
                show = activeOverlay == NameListOverlay.Add,
                backdrop = backdrop,
                existingItems = items,
                editingOriginal = null,
                onDismiss = { activeOverlay = null },
                onConfirm = { normalized ->
                    onChange(items + normalized)
                    activeOverlay = null
                    showFeedback("已添加「$normalized」")
                },
            )

            NameItemDialog(
                title = "编辑$itemLabel",
                placeholder = inputPlaceholder,
                hint = "需与钱迹中的资产名称完全一致",
                initial = lastEditTarget.orEmpty(),
                show = editTarget != null,
                backdrop = backdrop,
                existingItems = items,
                editingOriginal = lastEditTarget,
                onDismiss = { activeOverlay = null },
                onConfirm = { normalized ->
                    val original = editTarget ?: lastEditTarget ?: return@NameItemDialog
                    if (normalized != original) {
                        onChange(items.map { if (it == original) normalized else it })
                        showFeedback("已更新为「$normalized」")
                    }
                    activeOverlay = null
                },
            )

            BulkImportDialog(
                title = "批量导入$itemLabel",
                hint = bulkHint,
                show = activeOverlay == NameListOverlay.BulkImport,
                backdrop = backdrop,
                existingItems = items,
                onDismiss = { activeOverlay = null },
                onConfirm = { added ->
                    val next = (items + added).distinct()
                    val reallyAdded = next.size - items.size
                    onChange(next)
                    if (reallyAdded > 0) {
                        showFeedback("已导入 $reallyAdded 个$itemLabel")
                    }
                },
            )

            ClearAllConfirmDialog(
                title = "清空全部$itemLabel",
                message = "将清空全部 ${items.size} 个$itemLabel，且无法恢复。确定清空吗？",
                show = activeOverlay == NameListOverlay.ClearAll,
                backdrop = backdrop,
                onDismiss = { activeOverlay = null },
                onConfirm = {
                    val count = items.size
                    activeOverlay = null
                    query = ""
                    onChange(emptyList())
                    showFeedback("已清空 $count 个$itemLabel")
                },
            )
        }

        // BoxScope 玻璃下拉菜单：置于 Scaffold 外层同级 BoxScope，避免采样自身
        GlassIconDropdownMenu(
            show = showMoreMenu,
            onDismissRequest = { showMoreMenu = false },
            anchor = moreAnchor,
            anchorContent = {
                Icon(
                    imageVector = moreIcon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
            },
            entries = menuEntries,
            backdrop = backdrop,
        )
    }
}

/** 单条目新增/编辑玻璃对话框：内置非空与重名校验，自动弹起键盘 */
@Composable
private fun NameItemDialog(
    title: String,
    placeholder: String,
    hint: String,
    initial: String,
    show: Boolean,
    backdrop: Backdrop?,
    existingItems: List<String>,
    editingOriginal: String?,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val draft = remember { TextFieldState(initial) }
    var errorText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // 仅在打开时重置草稿与焦点，保持退场动画期间内容完整不闪烁
    LaunchedEffect(show, editingOriginal) {
        if (show) {
            draft.edit { replace(0, length, initial) }
            errorText = ""
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = hint,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            GlassTextField(
                state = draft,
                label = placeholder,
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
            if (errorText.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = if (editingOriginal == null) "添加" else "保存",
                    onClick = {
                        val normalized = draft.text.toString().trim()
                        when {
                            normalized.isEmpty() -> errorText = "名称不能为空"
                            existingItems.any { it == normalized && it != editingOriginal } ->
                                errorText = "已存在相同名称"
                            else -> {
                                errorText = ""
                                onConfirm(normalized)
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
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

    NameListEditorPage(
        title = "管理账户",
        itemLabel = "账户",
        inputPlaceholder = "如：微信零钱、招商银行储蓄卡",
        hint = "维护钱迹中实际存在的资产名，识别时自动注入提示词并优先匹配",
        bulkHint = "每行一个账户，也支持用逗号、顿号分隔；已有名称会自动跳过。",
        loading = !loaded,
        items = items,
        onBack = onBack,
        onChange = { next ->
            items = next
            scope.launch { SettingsStore.setCustomAccounts(context, next) }
        },
    )
}

// ————————————————————————————————————————————————————————————
// 管理分类（按一级分类分组的卡片 + 二级分类 FlowRow 标签网格）
// ————————————————————————————————————————————————————————————

private data class CategoryEntry(
    val raw: String,
    val label: String,
)

private data class CategoryGroup(
    val key: String,
    val title: String,
    val isPrimaryGroup: Boolean,
    val entries: List<CategoryEntry>,
)

/** 按一级分类分组：二级分类归入所属大类，同名主分类置顶标注，其余独立一级归入末尾「一级分类」组 */
private fun buildCategoryGroups(items: List<String>, query: String): List<CategoryGroup> {
    val q = query.trim()
    val filtered = if (q.isEmpty()) {
        items
    } else {
        items.filter { raw ->
            raw.contains(q, ignoreCase = true) ||
                raw.replace("/::/", " · ").contains(q, ignoreCase = true)
        }
    }

    val primaryBuckets = LinkedHashMap<String, MutableList<CategoryEntry>>()
    val standalone = mutableListOf<CategoryEntry>()

    // 第一遍：收集所有含 /::/ 的二级分类，建立一级分组
    filtered.forEach { raw ->
        if (raw.contains("/::/")) {
            val parts = raw.split("/::/", limit = 2)
            val parent = parts[0].trim()
            val child = parts[1].trim()
            primaryBuckets.getOrPut(parent) { mutableListOf() }.add(
                CategoryEntry(raw = raw, label = child.ifEmpty { raw }),
            )
        }
    }

    // 第二遍：一级分类若与某个二级分组同名则置顶并标注「（主分类）」，否则归入独立分组
    val mainByParent = LinkedHashMap<String, MutableList<CategoryEntry>>()
    filtered.forEach { raw ->
        if (!raw.contains("/::/")) {
            val name = raw.trim()
            if (primaryBuckets.containsKey(name)) {
                mainByParent.getOrPut(name) { mutableListOf() }.add(
                    CategoryEntry(raw = raw, label = "$name（主分类）"),
                )
            } else {
                standalone.add(CategoryEntry(raw = raw, label = name))
            }
        }
    }

    return buildList {
        primaryBuckets.forEach { (parent, children) ->
            val mains = mainByParent[parent].orEmpty()
            add(
                CategoryGroup(
                    key = "primary:$parent",
                    title = parent,
                    isPrimaryGroup = true,
                    entries = mains + children,
                ),
            )
        }
        if (standalone.isNotEmpty()) {
            add(
                CategoryGroup(
                    key = "standalone",
                    title = "一级分类",
                    isPrimaryGroup = false,
                    entries = standalone,
                ),
            )
        }
    }
}

private sealed interface CategoryOverlay {
    data class Add(val presetPrimary: String = "") : CategoryOverlay
    data class Edit(val original: String) : CategoryOverlay
    data object BulkImport : CategoryOverlay
    data object ClearAll : CategoryOverlay
}

@OptIn(ExperimentalScrollBarApi::class)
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

    val backdrop = rememberLayerBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val moreAnchor = rememberGlassPopupAnchor()

    var showMoreMenu by remember { mutableStateOf(false) }
    var activeOverlay by remember { mutableStateOf<CategoryOverlay?>(null) }
    var lastAddPreset by remember { mutableStateOf("") }
    var lastEditTarget by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var collapsedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    val latestItems by rememberUpdatedState(items)

    val addOverlay = activeOverlay as? CategoryOverlay.Add
    val editOverlay = activeOverlay as? CategoryOverlay.Edit
    LaunchedEffect(addOverlay) {
        if (addOverlay != null) lastAddPreset = addOverlay.presetPrimary
    }
    LaunchedEffect(editOverlay) {
        if (editOverlay != null) lastEditTarget = editOverlay.original
    }

    fun displayOf(raw: String): String = raw.replace("/::/", " · ")
    fun updateItems(next: List<String>) {
        items = next
        scope.launch { SettingsStore.setCustomCategories(context, next) }
    }

    fun showFeedback(message: String) {
        scope.launch {
            snackbarHostState.newestSnackbarData()?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    fun deleteWithUndo(target: String) {
        val index = items.indexOf(target)
        if (index < 0) return
        val next = items.toMutableList().apply { removeAt(index) }
        updateItems(next)
        scope.launch {
            snackbarHostState.newestSnackbarData()?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "已删除「${displayOf(target)}」",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                val cur = latestItems
                val restored = cur.toMutableList().apply {
                    add(index.coerceIn(0, size), target)
                }.distinct()
                updateItems(restored)
            }
        }
    }

    val groups = remember(items, query) { buildCategoryGroups(items, query) }
    val primaryNames = remember(items) {
        items.mapNotNull { raw ->
            if (raw.contains("/::/")) raw.substringBefore("/::/").trim().takeIf { it.isNotEmpty() } else null
        }.distinct()
    }
    val filteredCount = remember(groups) { groups.sumOf { it.entries.size } }
    val allCollapsed = remember(groups, collapsedKeys) {
        groups.isNotEmpty() && groups.all { it.key in collapsedKeys }
    }

    val menuEntries = remember(items) {
        val menuItems = buildList {
            add(
                DropdownItem(
                    text = "批量导入",
                    onClick = { activeOverlay = CategoryOverlay.BulkImport },
                ),
            )
            if (items.isNotEmpty()) {
                add(
                    DropdownItem(
                        text = "复制全部",
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("管理分类", items.joinToString("\n")))
                            showFeedback("已复制 ${items.size} 个分类")
                        },
                    ),
                )
                add(
                    DropdownItem(
                        text = "清空全部",
                        onClick = { activeOverlay = CategoryOverlay.ClearAll },
                    ),
                )
            }
        }
        listOf(DropdownEntry(items = menuItems))
    }

    val emptyIcon = remember { MiuixIcons.Symbol.Tags.toImageVector() }
    val moreIcon = remember { MiuixIcons.Symbol.More.toImageVector() }
    val addIcon = remember { MiuixIcons.Symbol.Add.toImageVector() }
    val isSearching = query.isNotBlank()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(state = snackbarHostState) },
            topBar = {
                GlassTopAppBar(
                    title = "管理分类",
                    expandable = false,
                    progressiveBlur = true,
                    scrollBehavior = scrollBehavior,
                    backdrop = backdrop,
                    navigationIcon = { BackButton(onBack) },
                    actions = {
                        GlassIconButton(
                            onClick = { showMoreMenu = !showMoreMenu },
                            modifier = Modifier.glassPopupAnchor(
                                anchor = moreAnchor,
                                cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                floating = true,
                            ),
                        ) {
                            Icon(
                                imageVector = moreIcon,
                                contentDescription = "更多操作",
                                modifier = Modifier
                                    .size(28.dp)
                                    .glassPopupAnchorContent(moreAnchor),
                            )
                        }
                    },
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = loaded && items.isNotEmpty(),
                    enter = scaleIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(tween(180)),
                    exit = scaleOut(targetScale = 0.7f, animationSpec = tween(140)) + fadeOut(tween(140)),
                ) {
                    GlassFloatingActionButton(
                        onClick = { activeOverlay = CategoryOverlay.Add(presetPrimary = "") },
                        backdrop = backdrop,
                    ) {
                        Icon(
                            imageVector = addIcon,
                            tint = MiuixTheme.colorScheme.onPrimary,
                            contentDescription = "添加分类",
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            },
        ) { padding ->
            if (!loaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .background(MiuixTheme.colorScheme.surface)
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator()
                }
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop)
                        .background(MiuixTheme.colorScheme.surface)
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .verticalScrollBar(
                            state = listState,
                            trackPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding()),
                            interactive = false,
                        )
                        .imePadding(),
                    overscrollEffect = null,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = padding.calculateTopPadding() + 4.dp,
                        bottom = (if (items.isNotEmpty()) 88.dp else 24.dp) + padding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (items.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            EmptyStateBlock(
                                icon = emptyIcon,
                                title = "还没有添加分类",
                                hint = "按一级/二级分类分组管理，识别时自动注入提示词并优先匹配",
                                addText = "添加分类",
                                onBulkImport = { activeOverlay = CategoryOverlay.BulkImport },
                                onAdd = { activeOverlay = CategoryOverlay.Add(presetPrimary = "") },
                            )
                        }
                    } else {
                        if (items.size >= 6 || isSearching) {
                            item(key = "search", contentType = "search") {
                                BasicInputField(
                                    query = query,
                                    onQueryChange = { query = it },
                                    label = "搜索分类",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        item(key = "summaryHeader", contentType = "header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (!isSearching) {
                                        "共 ${items.size} 个分类 · ${groups.size} 组"
                                    } else {
                                        "匹配 $filteredCount/${items.size}"
                                    },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                if (groups.size >= 2 && !isSearching) {
                                    TextButton(
                                        text = if (allCollapsed) "全部展开" else "全部收起",
                                        onClick = {
                                            collapsedKeys = if (allCollapsed) {
                                                emptySet()
                                            } else {
                                                groups.map { it.key }.toSet()
                                            }
                                        },
                                        colors = ButtonDefaults.textButtonColors(
                                            color = Color.Transparent,
                                            textColor = MiuixTheme.colorScheme.primary,
                                        ),
                                    )
                                }
                            }
                        }
                        if (groups.isEmpty()) {
                            item(key = "noMatch", contentType = "empty") {
                                NoMatchCard(itemLabel = "分类", onClear = { query = "" })
                            }
                        } else {
                            items(groups, key = { it.key }, contentType = { "group" }) { group ->
                                val expanded = isSearching || group.key !in collapsedKeys
                                CategoryGroupCard(
                                    group = group,
                                    expanded = expanded,
                                    collapsible = !isSearching,
                                    onToggle = {
                                        collapsedKeys = if (group.key in collapsedKeys) {
                                            collapsedKeys - group.key
                                        } else {
                                            collapsedKeys + group.key
                                        }
                                    },
                                    onAddSub = {
                                        activeOverlay = CategoryOverlay.Add(
                                            presetPrimary = if (group.isPrimaryGroup) group.title else "",
                                        )
                                    },
                                    onEditEntry = { raw ->
                                        activeOverlay = CategoryOverlay.Edit(raw)
                                    },
                                    onDeleteEntry = ::deleteWithUndo,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }

            // —— Scaffold 托管的玻璃弹层（始终保持组合，避免退场动画被截断）——
            CategoryItemDialog(
                title = if (lastAddPreset.isNotEmpty()) "添加「$lastAddPreset」子分类" else "添加分类",
                confirmText = "添加",
                initialPrimary = lastAddPreset,
                initialSub = "",
                focusSubOnOpen = lastAddPreset.isNotEmpty(),
                show = addOverlay != null,
                backdrop = backdrop,
                primaryNames = primaryNames,
                existingItems = items,
                editingOriginal = null,
                sessionKey = "add:$lastAddPreset",
                onDismiss = { activeOverlay = null },
                onConfirm = { normalized ->
                    updateItems(items + normalized)
                    // 若新增在当前已折叠分组下，自动展开方便立即看到
                    val groupKey = if (normalized.contains("/::/")) {
                        "primary:${normalized.substringBefore("/::/").trim()}"
                    } else {
                        "standalone"
                    }
                    collapsedKeys = collapsedKeys - groupKey
                    activeOverlay = null
                    showFeedback("已添加「${displayOf(normalized)}」")
                },
            )

            val editParts = lastEditTarget?.let { raw ->
                if (raw.contains("/::/")) {
                    val p = raw.split("/::/", limit = 2)
                    p[0].trim() to p[1].trim()
                } else {
                    raw.trim() to ""
                }
            } ?: ("" to "")

            CategoryItemDialog(
                title = "编辑分类",
                confirmText = "保存",
                initialPrimary = editParts.first,
                initialSub = editParts.second,
                focusSubOnOpen = false,
                show = editOverlay != null,
                backdrop = backdrop,
                primaryNames = primaryNames,
                existingItems = items,
                editingOriginal = lastEditTarget,
                sessionKey = "edit:${lastEditTarget.orEmpty()}",
                onDismiss = { activeOverlay = null },
                onConfirm = { normalized ->
                    val original = editOverlay?.original ?: lastEditTarget ?: return@CategoryItemDialog
                    if (normalized != original) {
                        updateItems(items.map { if (it == original) normalized else it })
                        showFeedback("已更新为「${displayOf(normalized)}」")
                    }
                    activeOverlay = null
                },
            )

            BulkImportDialog(
                title = "批量导入分类",
                hint = "每行一个分类，也支持用逗号、顿号分隔；一二级用「 · 」或 /::/ 均可，重复项自动跳过。",
                show = activeOverlay == CategoryOverlay.BulkImport,
                backdrop = backdrop,
                existingItems = items,
                normalize = { it.trim().toQianjiCatename() },
                onDismiss = { activeOverlay = null },
                onConfirm = { added ->
                    val next = (items + added).distinct()
                    val reallyAdded = next.size - items.size
                    updateItems(next)
                    if (reallyAdded > 0) {
                        showFeedback("已导入 $reallyAdded 个分类")
                    }
                },
            )

            ClearAllConfirmDialog(
                title = "清空全部分类",
                message = "将清空全部 ${items.size} 个分类，且无法恢复。确定清空吗？",
                show = activeOverlay == CategoryOverlay.ClearAll,
                backdrop = backdrop,
                onDismiss = { activeOverlay = null },
                onConfirm = {
                    val count = items.size
                    activeOverlay = null
                    query = ""
                    collapsedKeys = emptySet()
                    updateItems(emptyList())
                    showFeedback("已清空 $count 个分类")
                },
            )
        }

        // BoxScope 玻璃下拉菜单：置于 Scaffold 外层同级 BoxScope，避免采样自身
        GlassIconDropdownMenu(
            show = showMoreMenu,
            onDismissRequest = { showMoreMenu = false },
            anchor = moreAnchor,
            anchorContent = {
                Icon(
                    imageVector = moreIcon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
            },
            entries = menuEntries,
            backdrop = backdrop,
        )
    }
}

/** 单个一级分类分组卡片：标题栏显示数量 + 一键添加子分类 + 折叠控制，卡片体用 FlowRow 紧凑排布二级分类芯片 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryGroupCard(
    group: CategoryGroup,
    expanded: Boolean,
    collapsible: Boolean,
    onToggle: () -> Unit,
    onAddSub: () -> Unit,
    onEditEntry: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val chipBg = colors.onSurface.copy(alpha = 0.06f)
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) -90f else 90f,
        label = "groupChevron",
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .then(if (collapsible) Modifier.clickable(onClick = onToggle) else Modifier)
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = group.title,
                        style = MiuixTheme.textStyles.main,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(chipBg)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${group.entries.size}",
                            style = MiuixTheme.textStyles.footnote2,
                            color = colors.onSurfaceVariantSummary,
                        )
                    }
                }
                IconButton(onClick = onAddSub) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = if (group.isPrimaryGroup) "在${group.title}下添加子分类" else "添加一级分类",
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (collapsible) {
                    Box(
                        modifier = Modifier.padding(end = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                            contentDescription = if (expanded) "收起分组" else "展开分组",
                            tint = colors.onSurfaceVariantSummary,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = chevronRotation },
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) + fadeOut(tween(140)),
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(0.5.dp)
                            .background(colors.dividerLine),
                    )
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        group.entries.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(chipBg),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.label,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .clickable { onEditEntry(entry.raw) }
                                        .padding(start = 12.dp, top = 7.dp, end = 6.dp, bottom = 7.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteEntry(entry.raw) }
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                        contentDescription = "删除${entry.label}",
                                        tint = colors.onSurfaceVariantSummary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 分类新增/编辑双字段玻璃对话框：一级分类 + 二级分类（可选），支持快捷选择已有大类 */
@Composable
private fun CategoryItemDialog(
    title: String,
    confirmText: String,
    initialPrimary: String,
    initialSub: String,
    focusSubOnOpen: Boolean,
    show: Boolean,
    backdrop: Backdrop?,
    primaryNames: List<String>,
    existingItems: List<String>,
    editingOriginal: String?,
    sessionKey: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val primaryDraft = remember { TextFieldState(initialPrimary) }
    val subDraft = remember { TextFieldState(initialSub) }
    var errorText by remember { mutableStateOf("") }
    val primaryFocus = remember { FocusRequester() }
    val subFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // 仅在打开时重置草稿与焦点，保持退场动画期间内容完整不闪烁
    LaunchedEffect(show, sessionKey) {
        if (show) {
            primaryDraft.edit { replace(0, length, initialPrimary) }
            subDraft.edit { replace(0, length, initialSub) }
            errorText = ""
            if (focusSubOnOpen) {
                subFocus.requestFocus()
            } else {
                primaryFocus.requestFocus()
            }
            keyboard?.show()
        }
    }

    val colors = MiuixTheme.colorScheme
    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = "一级分类",
                style = MiuixTheme.textStyles.footnote1,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            GlassTextField(
                state = primaryDraft,
                label = "如：正餐 或 咖啡",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(primaryFocus),
            )
            if (primaryNames.isNotEmpty() && !focusSubOnOpen) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    primaryNames.forEach { name ->
                        val selected = primaryDraft.text.toString().trim() == name
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (selected) colors.primary.copy(alpha = 0.16f)
                                    else colors.onSurface.copy(alpha = 0.06f),
                                )
                                .clickable {
                                    primaryDraft.edit { replace(0, length, name) }
                                    errorText = ""
                                    subFocus.requestFocus()
                                    keyboard?.show()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = name,
                                style = MiuixTheme.textStyles.footnote2,
                                color = if (selected) colors.primary else colors.onSurface,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "二级分类（可选，留空为一级分类）",
                style = MiuixTheme.textStyles.footnote1,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            GlassTextField(
                state = subDraft,
                label = "如：午餐",
                useLabelAsPlaceholder = true,
                lineLimits = TextFieldLineLimits.SingleLine,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(subFocus),
            )
            if (errorText.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = colors.error,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                TextButton(
                    text = confirmText,
                    onClick = {
                        val p = primaryDraft.text.toString().trim().toQianjiCatename()
                        val s = subDraft.text.toString().trim().toQianjiCatename()
                        if (p.isEmpty()) {
                            errorText = "一级分类不能为空"
                            return@TextButton
                        }
                        val normalized = if (s.isEmpty()) p else "${p.substringBefore("/::/")}/::/$s"
                        if (existingItems.any { it == normalized && it != editingOriginal }) {
                            errorText = "已存在相同分类"
                            return@TextButton
                        }
                        errorText = ""
                        onConfirm(normalized)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
            }
        }
    }
}

// ————————————————————————————————————————————————————————————
// 共用空态 / 无匹配 / 清空确认弹窗
// ————————————————————————————————————————————————————————————

@Composable
private fun EmptyStateBlock(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    hint: String,
    addText: String,
    onBulkImport: () -> Unit,
    onAdd: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MiuixTheme.textStyles.title3,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = hint,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onBulkImport,
                modifier = Modifier.weight(1f),
            ) { Text("批量导入") }
            Button(
                onClick = onAdd,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) { Text(addText) }
        }
    }
}

@Composable
private fun NoMatchCard(itemLabel: String, onClear: () -> Unit) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp, horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "没有找到匹配的$itemLabel",
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(
                text = "清除搜索",
                onClick = onClear,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
    }
}

@Composable
private fun ClearAllConfirmDialog(
    title: String,
    message: String,
    show: Boolean,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    OverlayDialog(
        title = title,
        show = show,
        motion = DialogMotion.Glass,
        surface = glassDialogSurface(backdrop),
        onDismissRequest = onDismiss,
    ) {
        Column {
            Text(
                text = message,
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "清空",
                    onClick = onConfirm,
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
