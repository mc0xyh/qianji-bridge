package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.components.BackButton
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

private fun TextFieldState.initWith(text: String) {
    edit { replace(0, length, text) }
}

/**
 * 编辑账单页（全屏，Miuix Glass 风格）。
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
    var showRaw by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
                backdrop = backdrop,
                navigationIcon = { BackButton(onBack) },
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
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "amount") {
                GlassCard(insideMargin = PaddingValues(16.dp)) {
                    TextField(
                        state = moneyState,
                        label = "金额",
                        useLabelAsPlaceholder = false,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    GlassScrollableTabRow(
                        tabs = Bill.TAB_NAMES,
                        selectedIndex = typeIndex,
                        onSelect = { typeIndex = it },
                        backdrop = backdrop,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item(key = "detailTitle") { SectionTitleCompat("明细") }
            item(key = "detailCard") {
                GlassCard {
                    Field(state = timeState, label = "时间", hint = "格式 yyyy-MM-dd HH:mm:ss，留空为当前时间")
                    Field(state = remarkState, label = "备注")
                    Field(state = cateState, label = "分类", hint = "如：餐饮；一二级用 三餐/::/午餐 分隔")
                    Field(state = couponState, label = "优惠券金额", keyboardType = KeyboardType.Decimal, hint = "红包/满减实际抵扣的金额（money 含该部分）")
                    Field(state = bookState, label = "账本")
                }
            }

            if (Bill.needsSecondAccount(currentType)) {
                item(key = "transferTitle") { SectionTitleCompat("转账信息") }
                item(key = "transferCard") {
                    GlassCard {
                        Field(state = accountState, label = "转出账户")
                        Field(state = account2State, label = "转入账户")
                        Field(state = feeState, label = "手续费", keyboardType = KeyboardType.Decimal)
                    }
                }
            } else {
                item(key = "accountCard") {
                    GlassCard {
                        Field(state = accountState, label = "资产账户")
                    }
                }
            }

            item(key = "tagsCard") {
                GlassCard {
                    Field(state = tagsState, label = "标签", hint = "逗号分隔；需已存在于钱迹，否则记账会被拒绝")
                }
            }

            // AI 原始返回与用量（仅识别类记录）
            if (rawResponse.isNotBlank()) {
                item(key = "aiTitle") { SectionTitleCompat("AI 返回详情") }
                item(key = "aiCard") {
                    GlassCard(insideMargin = PaddingValues(16.dp)) {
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
                        modifier = Modifier.padding(horizontal = 4.dp),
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
                                coupon = couponState.text.toString().trim().takeIf { it.isNotEmpty() },
                                tags = emptyList(),
                            ),
                            showQianjiResult,
                        ),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }

            // 删除当前记录（仅编辑已有记录时出现）
            if (recordId?.isNotEmpty() == true) {
                item(key = "delete") {
                    TextButton(
                        text = "删除此记录",
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = MiuixTheme.colorScheme.error,
                        ),
                    )
                }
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

/** 小节标题（分组间距对齐规范） */
@Composable
private fun SectionTitleCompat(text: String) {
    SmallTitle(text = text, insideMargin = PaddingValues(4.dp, 8.dp))
}

@Composable
private fun Field(
    state: TextFieldState,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String? = null,
) {
    Column {
        TextField(
            state = state,
            label = label,
            useLabelAsPlaceholder = false,
            lineLimits = TextFieldLineLimits.SingleLine,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        )
        if (hint != null) {
            Text(
                text = hint,
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}
