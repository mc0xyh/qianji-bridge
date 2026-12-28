package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.components.BackButton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 账单编辑页：recordId 为空表示新建（手动测试），否则编辑历史记录并重新发送。
 */
@Composable
fun EditBillPage(recordId: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loaded by remember { mutableStateOf(false) }
    var record by remember { mutableStateOf<HistoryRecord?>(null) }
    var typeIndex by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf("") }
    var showQianjiResult by remember { mutableStateOf(true) }

    val moneyState = rememberTextFieldState()
    val timeState = rememberTextFieldState()
    val remarkState = rememberTextFieldState()
    val cateState = rememberTextFieldState()
    val bookState = rememberTextFieldState()
    val accountState = rememberTextFieldState()
    val account2State = rememberTextFieldState()
    val feeState = rememberTextFieldState()
    val tagsState = rememberTextFieldState()

    LaunchedEffect(recordId) {
        val settings = SettingsStore.load(context)
        showQianjiResult = settings.showQianjiResult
        val rec = recordId?.let { HistoryStore.get(context, it) }
        record = rec
        val bill = rec?.bill ?: Bill()
        typeIndex = Bill.TAB_TYPES.indexOf(bill.type).coerceAtLeast(0)
        moneyState.initWith(bill.money)
        timeState.initWith(bill.time.orEmpty())
        remarkState.initWith(bill.remark.orEmpty())
        cateState.initWith(bill.catename.orEmpty())
        bookState.initWith(bill.bookname.orEmpty())
        accountState.initWith(bill.accountname.orEmpty())
        account2State.initWith(bill.accountname2.orEmpty())
        feeState.initWith(bill.fee.orEmpty())
        tagsState.initWith(bill.tags.joinToString(","))
        if (rec == null && bill.money.isEmpty() && bill.catename == null) {
            // 手动新建：预填默认值
            bookState.initWith(settings.defaultBook)
            accountState.initWith(settings.defaultAccount)
        }
        loaded = true
    }

    if (!loaded) {
        Column(Modifier.fillMaxSize()) {}
        return
    }

    val currentType = Bill.TAB_TYPES[typeIndex]

    Scaffold(topBar = {
        SmallTopAppBar(
            title = if (recordId == null) "手动记账" else "编辑账单",
            navigationIcon = { BackButton(onBack) },
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Card(insideMargin = PaddingValues(16.dp)) {
                    TextField(
                        state = moneyState,
                        label = "金额（¥）",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    TabRow(
                        tabs = Bill.TAB_NAMES,
                        selectedTabIndex = typeIndex,
                        onTabSelected = { typeIndex = it },
                    )
                }
            }

            item { SmallTitle(text = "明细") }
            item {
                Card {
                    Field(state = timeState, label = "时间（yyyy-MM-dd HH:mm:ss，可空=当前时间）")
                    Field(state = remarkState, label = "备注")
                    Field(state = cateState, label = "分类（如：餐饮 或 三餐/::/午餐）")
                    Field(state = bookState, label = "账本（可空）")
                }
            }

            if (Bill.needsSecondAccount(currentType)) {
                item { SmallTitle(text = "转账信息") }
                item {
                    Card {
                        Field(state = accountState, label = "转出账户")
                        Field(state = account2State, label = "转入账户")
                        Field(state = feeState, label = "手续费（可空）", keyboardType = KeyboardType.Decimal)
                    }
                }
            } else {
                item {
                    Card {
                        Field(state = accountState, label = "资产账户（如：微信，可空）")
                    }
                }
            }

            item { SmallTitle(text = "标签") }
            item {
                Card {
                    Field(state = tagsState, label = "标签，逗号分隔（需已存在于钱迹）")
                }
            }

            if (errorText.isNotEmpty()) {
                item {
                    Text(
                        text = errorText,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            item {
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
                                tags = tagsState.text.toString().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() },
                            )
                            val errors = QianjiDeeplink.validate(bill)
                            if (errors.isNotEmpty()) {
                                errorText = errors.joinToString("\n")
                            } else {
                                errorText = ""
                                val deeplink = QianjiDeeplink.build(bill, showQianjiResult)
                                scope.launch {
                                    val rec = record
                                    val newRecord = HistoryRecord(
                                        id = rec?.id ?: java.util.UUID.randomUUID().toString(),
                                        createdAt = rec?.createdAt ?: System.currentTimeMillis(),
                                        thumbPath = rec?.thumbPath,
                                        bill = bill,
                                        deeplink = deeplink,
                                        status = RecordStatus.SENT,
                                        detail = "手动发送",
                                    )
                                    if (rec == null) HistoryStore.add(context, newRecord) else HistoryStore.update(context, newRecord)
                                    QianjiDeeplink.send(context, deeplink)
                                    onBack()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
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
                                tags = emptyList(),
                            ),
                            showQianjiResult,
                        ),
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}

@Composable
private fun Field(
    state: TextFieldState,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    TextField(
        state = state,
        label = label,
        useLabelAsPlaceholder = true,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    )
}

/** 用指定文本整体替换输入框内容 */
private fun TextFieldState.initWith(text: String) {
    edit { replace(0, length, text) }
}
