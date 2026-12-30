package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.sharedThumb
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

private fun TextFieldState.initWith(text: String) {
    edit { replace(0, length, text) }
}

/** 字段提示文字的水平缩进：item 内 16dp，加页面 gutter 12dp 后与 GlassTextField 内部文字（16dp 内边距）精确对齐 */
private val HintHorizontal = 16.dp

/**
 * 编辑账单页（全屏，Miuix Glass 风格）。
 * 表单按官方 GlassTextFieldDemo 规范：GlassTextField 裸排、统一间距，不套双层卡片。
 * @param recordId null 或空串=新建；非空=编辑对应历史记录
 */
@Composable
fun EditBillPage(
    recordId: String?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()

    var loaded by remember { mutableStateOf(false) }
    var typeIndex by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf("") }
    var showQianjiResult by remember { mutableStateOf(true) }
    var existingRecord by remember { mutableStateOf<HistoryRecord?>(null) }
    var rawResponse by remember { mutableStateOf("") }
    var usageText by remember { mutableStateOf("") }
    var imageSuspect by remember { mutableStateOf(false) }
    var recognizeCoupon by remember { mutableStateOf(true) }
    var showRaw by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showImagePreview by remember { mutableStateOf(false) }

    val moneyState = rememberTextFieldState()
    val timeState = rememberTextFieldState()
    val remarkState = rememberTextFieldState()
    val cateState = rememberTextFieldState()
    val bookState = rememberTextFieldState()
    val accountState = rememberTextFieldState()
    val account2State = rememberTextFieldState()
    val feeState = rememberTextFieldState()
    val couponState = rememberTextFieldState()
    val tagsState = rememberTextFieldState()

    LaunchedEffect(recordId) {
        val settings = SettingsStore.load(context)
        showQianjiResult = settings.showQianjiResult
        val rec = recordId?.takeIf { it.isNotEmpty() }?.let { HistoryStore.get(context, it) }
        existingRecord = rec
        rawResponse = rec?.rawResponse.orEmpty()
        usageText = rec?.usage?.let { u ->
            "提示 ${u.promptTokens} · 生成 ${u.completionTokens} · 共计 ${u.totalTokens} tokens"
        }.orEmpty()
        imageSuspect = rec?.imageSuspect == true
        recognizeCoupon = settings.recognizeCoupon
        val bill = rec?.bill ?: Bill()
        typeIndex = Bill.TAB_TYPES.indexOf(bill.type).coerceAtLeast(0)
        moneyState.initWith(bill.money)
        timeState.initWith(bill.time.orEmpty())
        remarkState.initWith(bill.remark.orEmpty())
        cateState.initWith(bill.catename.orEmpty())
        bookState.initWith(bill.bookname ?: settings.defaultBook)
        accountState.initWith(bill.accountname ?: settings.defaultAccount)
        account2State.initWith(bill.accountname2.orEmpty())
        feeState.initWith(bill.fee.orEmpty())
        couponState.initWith(bill.coupon.orEmpty())
        tagsState.initWith(bill.tags.joinToString(","))
        loaded = true
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                title = if (recordId?.isNotEmpty() == true) "编辑账单" else "手动记账",
                expandable = false,
                progressiveBlur = true,
                backdrop = backdrop,
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (recordId?.isNotEmpty() == true) {
                        GlassIconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                contentDescription = "删除记录",
                                tint = MiuixTheme.colorScheme.error,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!loaded) return@Scaffold
        val currentType = Bill.TAB_TYPES[typeIndex]

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(MiuixTheme.colorScheme.surface)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = innerPadding.calculateTopPadding() + 28.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 账单截图（识别类记录），点击放大查看
            existingRecord?.thumbPath?.takeIf { it.isNotBlank() }?.let { path ->
                item(key = "screenshot") {
                    ScreenshotCard(
                        path = path,
                        sharedKey = "thumb-$recordId",
                        onPreview = { showImagePreview = true },
                    )
                }
            }
            // 金额 + 类型（官方 GlassTextField 形态：玻璃输入框 + 玻璃分段选择）
            item(key = "money") {
                GlassTextField(
                    state = moneyState,
                    label = "金额",
                    useLabelAsPlaceholder = false,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "type") {
                GlassScrollableTabRow(
                    tabs = Bill.TAB_NAMES,
                    selectedIndex = typeIndex,
                    onSelect = { typeIndex = it },
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item(key = "detailTitle") { SectionTitleCompat("明细") }
            item(key = "detailFields") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Field(state = timeState, label = "时间", hint = "格式 yyyy-MM-dd HH:mm:ss，留空为当前时间")
                    Field(state = remarkState, label = "备注")
                    Field(state = cateState, label = "分类", hint = "如：餐饮；一二级用 三餐/::/午餐 分隔")
                    Field(
                        state = couponState,
                        label = "优惠券金额",
                        keyboardType = KeyboardType.Decimal,
                        hint = "红包/满减抵扣的金额，已含在金额内",
                    )
                    Field(state = bookState, label = "账本")
                }
            }

            if (Bill.needsSecondAccount(currentType)) {
                item(key = "transferTitle") { SectionTitleCompat("转账信息") }
                item(key = "transferFields") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Field(state = accountState, label = "转出账户")
                        Field(state = account2State, label = "转入账户")
                        Field(state = feeState, label = "手续费", keyboardType = KeyboardType.Decimal)
                    }
                }
            } else {
                item(key = "accountTitle") { SectionTitleCompat("资产") }
                item(key = "accountFields") {
                    Field(state = accountState, label = "资产账户")
                }
            }

            item(key = "tagsTitle") { SectionTitleCompat("标签") }
            item(key = "tagsField") {
                Field(state = tagsState, label = "标签", hint = "逗号分隔；需已存在于钱迹，否则记账会被拒绝")
            }

            // AI 原始返回与用量（仅识别类记录）
            if (rawResponse.isNotBlank()) {
                item(key = "aiTitle") { SectionTitleCompat("AI 返回详情") }
                item(key = "aiCard") {
                    GlassCard(insideMargin = PaddingValues(16.dp), modifier = Modifier.fillMaxWidth()) {
                        if (imageSuspect) {
                            Text(
                                text = "⚠️ 图片疑似未被模型接收，以下返回为编造内容，请更换支持视觉的模型后重新识别",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        if (usageText.isNotBlank()) {
                            Text(
                                text = usageText +
                                    (existingRecord?.imageKb?.takeIf { it > 0 }?.let { " · 发送图片 ${it}KB" } ?: ""),
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        TextButton(
                            text = if (showRaw) "收起原始返回" else "查看原始返回",
                            onClick = { showRaw = !showRaw },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.textButtonColors(
                                color = Color.Transparent,
                                textColor = MiuixTheme.colorScheme.primary,
                            ),
                        )
                        if (showRaw) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = rawResponse,
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            if (errorText.isNotEmpty()) {
                item(key = "error") {
                    Text(
                        text = errorText,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = HintHorizontal),
                    )
                }
            }

            item(key = "submit") {
                Column {
                    Button(
                        onClick = {
                            val bill = Bill(
                                type = currentType,
                                money = moneyState.text.toString().trim(),
                                time = timeState.text.toString().trim().takeIf { it.isNotEmpty() },
                                remark = remarkState.text.toString().trim().takeIf { it.isNotEmpty() },
                                catename = cateState.text.toString().trim().takeIf { it.isNotEmpty() },
                                bookname = bookState.text.toString().trim().takeIf { it.isNotEmpty() },
                                accountname = accountState.text.toString().trim().takeIf { it.isNotEmpty() },
                                accountname2 = account2State.text.toString().trim().takeIf { it.isNotEmpty() },
                                fee = feeState.text.toString().trim().takeIf { it.isNotEmpty() },
                                coupon = couponState.text.toString().trim().takeIf { it.isNotEmpty() },
                                tags = tagsState.text.toString().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() },
                            )
                            val errors = QianjiDeeplink.validate(bill)
                            if (errors.isNotEmpty()) {
                                errorText = errors.joinToString("\n")
                            } else {
                                errorText = ""
                                val deeplink = QianjiDeeplink.build(bill, showQianjiResult)
                                scope.launch {
                                    val rec = existingRecord
                                    val newRecord = HistoryRecord(
                                        id = rec?.id ?: UUID.randomUUID().toString(),
                                        createdAt = rec?.createdAt ?: System.currentTimeMillis(),
                                        thumbPath = rec?.thumbPath,
                                        bill = bill,
                                        deeplink = deeplink,
                                        status = RecordStatus.SENT,
                                        detail = "手动发送",
                                        rawResponse = rec?.rawResponse.orEmpty(),
                                        usage = rec?.usage,
                                        imageSuspect = rec?.imageSuspect == true,
                                        imageKb = rec?.imageKb ?: 0,
                                    )
                                    if (rec == null) HistoryStore.add(context, newRecord) else HistoryStore.update(context, newRecord)
                                    QianjiDeeplink.send(context, deeplink)
                                    onBack()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) { Text("生成并记账") }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = QianjiDeeplink.build(
                            Bill(
                                type = currentType,
                                money = moneyState.text.toString().trim().ifBlank { "0" },
                                time = timeState.text.toString().trim().takeIf { it.isNotEmpty() },
                                remark = remarkState.text.toString().trim().takeIf { it.isNotEmpty() },
                                catename = cateState.text.toString().trim().takeIf { it.isNotEmpty() },
                                bookname = bookState.text.toString().trim().takeIf { it.isNotEmpty() },
                                accountname = accountState.text.toString().trim().takeIf { it.isNotEmpty() },
                                accountname2 = account2State.text.toString().trim().takeIf { it.isNotEmpty() },
                                fee = feeState.text.toString().trim().takeIf { it.isNotEmpty() },
                                coupon = if (recognizeCoupon) couponState.text.toString().trim().takeIf { it.isNotEmpty() } else null,
                                tags = emptyList(),
                            ),
                            showQianjiResult,
                        ),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = HintHorizontal),
                    )
                }
            }

            // 删除按钮已移至顶栏右侧（GlassIconButton）
        }

    // 截图放大预览（玻璃对话框，位于 Scaffold 内容树内才能挂载）
    if (existingRecord?.thumbPath?.isNotBlank() == true) {
        OverlayDialog(
            title = "账单截图",
            show = showImagePreview,
            motion = DialogMotion.Glass,
            surface = top.yukonga.miuix.kmp.glass.glassDialogSurface(backdrop),
            onDismissRequest = { showImagePreview = false },
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                AsyncImage(
                    model = java.io.File(existingRecord!!.thumbPath!!),
                    contentDescription = "账单截图",
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.FillWidth,
                )
                Spacer(Modifier.height(12.dp))
                TextButton(
                    text = "关闭",
                    onClick = { showImagePreview = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // 删除确认（玻璃对话框）
    OverlayDialog(
        title = "删除记录",
        show = showDeleteConfirm,
        onDismissRequest = { showDeleteConfirm = false },
        motion = DialogMotion.Glass,
        surface = top.yukonga.miuix.kmp.glass.glassDialogSurface(backdrop),
    ) {
        Column {
            Text(
                text = "删除后无法恢复，确定删除这条记录吗？",
                style = MiuixTheme.textStyles.main,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(
                    text = "取消",
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "删除",
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            val id = recordId ?: return@launch
                            val rec = existingRecord
                            rec?.thumbPath?.let { p ->
                                runCatching { java.io.File(p).delete() }
                            }
                            HistoryStore.remove(context, id)
                            onBack()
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
}

/** 小节标题：缩进与 GlassTextField 内部文字（gutter 12 + 字段内边距 16）精确对齐 */
@Composable
private fun SectionTitleCompat(text: String) {
    SmallTitle(text = text, insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp))
}

/** Glass 输入字段：官方 GlassTextField 形态，提示文字与字段内部值对齐 */
@Composable
private fun Field(
    state: TextFieldState,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String? = null,
) {
    Column {
        GlassTextField(
            state = state,
            label = label,
            useLabelAsPlaceholder = false,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth(),
        )
        if (hint != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = hint,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = HintHorizontal),
            )
        }
    }
}

/** 账单截图卡片：完整展示截图（Fit 不裁切），与历史缩略图共享元素衔接，点击放大预览 */
@Composable
private fun ScreenshotCard(path: String, sharedKey: String, onPreview: () -> Unit) {
    GlassCard(insideMargin = PaddingValues(8.dp), modifier = Modifier.fillMaxWidth()) {
        AsyncImage(
            model = java.io.File(path),
            contentDescription = "账单截图，点击放大",
            modifier = Modifier
                .sharedThumb(sharedKey)
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onPreview),
            contentScale = ContentScale.Fit,
        )
    }
}
