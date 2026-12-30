package com.mc0xy.qianjibridge.ui.pages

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.mc0xy.qianjibridge.MainActivity
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.data.TokenUsage
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.qianji.toQianjiCatename
import com.mc0xy.qianjibridge.ui.components.BackButton
import com.mc0xy.qianjibridge.ui.components.BasicInputField
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import com.mc0xy.qianjibridge.ui.theme.AppColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.glassDialogSurface
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Send
import top.yukonga.miuix.kmp.layout.DialogMotion
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private fun TextFieldState.initWith(text: String) {
    edit { replace(0, length, text) }
}

/**
 * 编辑账单页。
 * - 首帧直出：传入 initialRecord 后不等待磁盘读取即可挂载主卡片与截图，确保共享元素过渡从第 0 帧完整衔接
 * - 类别切换：使用 TabRowWithContour 等宽单行分段控件，5 个类型完整展示不裁切
 * - 分类选择：点击「选择」弹出可搜索、按一级分类分组的 GlassBottomSheet
 * - 提交操作：右下角 GlassFloatingActionButton 发送到钱迹，校验错误通过 Miuix Snackbar 提示
 */
@Composable
fun EditBillPage(
    recordId: String?,
    initialRecord: HistoryRecord? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val isEditingExisting = !recordId.isNullOrEmpty()

    var loaded by remember(recordId) { mutableStateOf(initialRecord != null || !isEditingExisting) }
    var existingRecord by remember(recordId) { mutableStateOf(initialRecord) }
    var typeIndex by remember(recordId) {
        mutableIntStateOf(Bill.TAB_TYPES.indexOf(initialRecord?.bill?.type ?: Bill.TYPE_EXPENSE).coerceAtLeast(0))
    }
    var showQianjiResult by remember { mutableStateOf(true) }
    var rawResponse by remember(recordId) { mutableStateOf(initialRecord?.rawResponse.orEmpty()) }
    var tokenUsage by remember(recordId) { mutableStateOf(initialRecord?.usage) }
    var imageSuspect by remember(recordId) { mutableStateOf(initialRecord?.imageSuspect == true) }
    var recognizeCoupon by remember { mutableStateOf(true) }
    var savedCategories by remember { mutableStateOf<List<String>>(emptyList()) }
    var savedAccounts by remember { mutableStateOf<List<String>>(emptyList()) }
    var showRaw by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showImagePreview by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val initialBill = initialRecord?.bill ?: Bill()
    val moneyState = rememberTextFieldState(initialBill.money)
    val timeState = rememberTextFieldState(initialBill.time.orEmpty())
    val remarkState = rememberTextFieldState(initialBill.remark.orEmpty())
    val cateState = rememberTextFieldState(initialBill.catename.orEmpty().replace("/::/", " · "))
    val bookState = rememberTextFieldState(initialBill.bookname.orEmpty())
    val accountState = rememberTextFieldState(initialBill.accountname.orEmpty())
    val account2State = rememberTextFieldState(initialBill.accountname2.orEmpty())
    val feeState = rememberTextFieldState(initialBill.fee.orEmpty())
    val couponState = rememberTextFieldState(initialBill.coupon.orEmpty())
    val tagsState = rememberTextFieldState(initialBill.tags.joinToString(","))

    LaunchedEffect(recordId) {
        val settings = SettingsStore.load(context)
        showQianjiResult = settings.showQianjiResult
        recognizeCoupon = settings.recognizeCoupon
        savedCategories = settings.customCategories
        savedAccounts = settings.customAccounts

        val rec = if (isEditingExisting) {
            HistoryStore.get(context, recordId) ?: initialRecord
        } else {
            null
        }
        val shouldApplyRecord = initialRecord == null || rec != initialRecord
        existingRecord = rec
        rawResponse = rec?.rawResponse.orEmpty()
        tokenUsage = rec?.usage
        imageSuspect = rec?.imageSuspect == true

        val bill = rec?.bill ?: Bill()
        if (shouldApplyRecord) {
            typeIndex = Bill.TAB_TYPES.indexOf(bill.type).coerceAtLeast(0)
            moneyState.initWith(bill.money)
            timeState.initWith(bill.time.orEmpty())
            remarkState.initWith(bill.remark.orEmpty())
            cateState.initWith(bill.catename.orEmpty().replace("/::/", " · "))
            account2State.initWith(bill.accountname2.orEmpty())
            feeState.initWith(bill.fee.orEmpty())
            couponState.initWith(bill.coupon.orEmpty())
            tagsState.initWith(bill.tags.joinToString(","))
        }
        if (bookState.text.isBlank()) {
            bookState.initWith(bill.bookname ?: settings.defaultBook)
        }
        if (accountState.text.isBlank()) {
            accountState.initWith(bill.accountname ?: settings.defaultAccount)
        }
        loaded = true
    }

    val currentType = Bill.TAB_TYPES[typeIndex]
    val sendIcon = remember { MiuixIcons.Symbol.Send.toImageVector() }

    fun submitBill() {
        val bill = Bill(
            type = currentType,
            money = moneyState.text.toString().trim(),
            time = timeState.text.toString().trim().takeIf { it.isNotEmpty() },
            remark = remarkState.text.toString().trim().takeIf { it.isNotEmpty() },
            catename = cateState.text.toString().trim().takeIf { it.isNotEmpty() }?.toQianjiCatename(),
            bookname = bookState.text.toString().trim().takeIf { it.isNotEmpty() },
            accountname = accountState.text.toString().trim().takeIf { it.isNotEmpty() },
            accountname2 = account2State.text.toString().trim().takeIf { it.isNotEmpty() },
            fee = feeState.text.toString().trim().takeIf { it.isNotEmpty() },
            coupon = couponState.text.toString().trim().takeIf { it.isNotEmpty() },
            tags = tagsState.text.toString().split(',', '，').map { it.trim() }.filter { it.isNotEmpty() },
        )
        val errors = QianjiDeeplink.validate(bill)
        if (errors.isNotEmpty()) {
            scope.launch {
                snackbarHostState.newestSnackbarData()?.dismiss()
                snackbarHostState.showSnackbar(
                    message = errors.first(),
                    duration = SnackbarDuration.Short,
                )
            }
            return
        }
        val now = System.currentTimeMillis()
        if (now - MainActivity.lastSentAtMs < MainActivity.QIANJI_RATE_LIMIT_MS) {
            scope.launch {
                snackbarHostState.newestSnackbarData()?.dismiss()
                snackbarHostState.showSnackbar(
                    message = "钱迹 3 秒内限记一次，请稍后再试",
                    duration = SnackbarDuration.Short,
                )
            }
            return
        }
        val deeplink = QianjiDeeplink.build(bill, showQianjiResult)
        scope.launch {
            val sent = QianjiDeeplink.send(context, deeplink)
            if (sent) {
                MainActivity.lastSentAtMs = System.currentTimeMillis()
            }
            val rec = existingRecord
            val newRecord = HistoryRecord(
                id = rec?.id ?: UUID.randomUUID().toString(),
                createdAt = rec?.createdAt ?: System.currentTimeMillis(),
                thumbPath = rec?.thumbPath,
                bill = bill,
                deeplink = deeplink,
                status = if (sent) RecordStatus.SENT else RecordStatus.FAILED,
                detail = when {
                    !sent -> "唤起钱迹失败，请确认已安装并登录钱迹"
                    isEditingExisting -> "已确认发送"
                    else -> "手动发送"
                },
                rawResponse = rec?.rawResponse.orEmpty(),
                usage = rec?.usage,
                imageSuspect = rec?.imageSuspect == true,
                imageKb = rec?.imageKb ?: 0,
            )
            if (rec == null) HistoryStore.add(context, newRecord) else HistoryStore.update(context, newRecord)
            existingRecord = newRecord
            if (sent) {
                onBack()
            } else {
                snackbarHostState.newestSnackbarData()?.dismiss()
                snackbarHostState.showSnackbar(
                    message = "唤起钱迹失败，请确认已安装并登录钱迹",
                    duration = SnackbarDuration.Short,
                )
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(state = snackbarHostState) },
        topBar = {
            GlassTopAppBar(
                title = if (isEditingExisting) "账单详情" else "手动记账",
                expandable = false,
                progressiveBlur = true,
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (isEditingExisting) {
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
        floatingActionButton = {
            AnimatedVisibility(
                visible = loaded,
                enter = scaleIn(animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) + fadeIn(tween(180)),
                exit = scaleOut(targetScale = 0.7f, animationSpec = tween(140)) + fadeOut(tween(140)),
            ) {
                GlassFloatingActionButton(
                    onClick = ::submitBill,
                    backdrop = backdrop,
                ) {
                    Icon(
                        imageVector = sendIcon,
                        tint = MiuixTheme.colorScheme.onPrimary,
                        contentDescription = "发送到钱迹",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        if (!loaded) return@Scaffold
        val colors = MiuixTheme.colorScheme
        val thumbPath = existingRecord?.thumbPath?.takeIf { it.isNotBlank() }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop)
                .background(colors.surface)
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .imePadding(),
            overscrollEffect = null,
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 88.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // —— Hero 卡片（由 miuix-nav Expansion 从首页卡片平滑展开） ——
            item(key = "hero") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 顶行：状态徽标 + 识别时间
                        existingRecord?.let { rec ->
                            val (statusText, statusColor) = when (rec.status) {
                                RecordStatus.SENT -> "已发送" to Color(AppColors.SUCCESS)
                                RecordStatus.PENDING -> "待确认" to Color(AppColors.WARNING)
                                RecordStatus.PROCESSING -> "识别中" to colors.primary
                                else -> "识别失败" to colors.error
                            }
                            val createdText = remember(rec.createdAt) {
                                SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(rec.createdAt))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (thumbPath == null) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(colors.surfaceVariant),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = Bill.nameOf(currentType).take(1),
                                                style = MiuixTheme.textStyles.footnote1,
                                                fontWeight = FontWeight.Medium,
                                                color = colors.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(statusColor.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = statusText,
                                            style = MiuixTheme.textStyles.footnote2,
                                            color = statusColor,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                                Text(
                                    text = createdText,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = colors.onSurfaceVariantSummary,
                                )
                            }
                            if (imageSuspect) {
                                Text(
                                    text = "图片疑似未被模型接收，请核对下方字段或更换视觉模型重试",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = colors.error,
                                )
                            } else if (rec.status == RecordStatus.FAILED && rec.detail.isNotBlank()) {
                                Text(
                                    text = rec.detail,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = colors.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // 截图预览
                        if (thumbPath != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.surfaceVariant)
                                    .clickable { showImagePreview = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                AsyncImage(
                                    model = File(thumbPath),
                                    contentDescription = "账单截图，点击放大",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 220.dp),
                                    contentScale = ContentScale.Fit,
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.55f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = "点击放大",
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        // 等宽分段类型切换：5 项完整显示不裁切
                        TabRowWithContour(
                            tabs = Bill.TAB_NAMES,
                            selectedTabIndex = typeIndex,
                            onTabSelected = { typeIndex = it },
                            minWidth = 48.dp,
                            maxWidth = 120.dp,
                            itemSpacing = 2.dp,
                            colors = TabRowDefaults.tabRowColors(
                                backgroundColor = colors.onSurface.copy(alpha = 0.06f),
                                contentColor = colors.onSurfaceVariantSummary,
                                selectedBackgroundColor = colors.surfaceContainer,
                                selectedContentColor = colors.onSurface,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // 大号金额输入行
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "¥",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (currentType == Bill.TYPE_INCOME) Color(AppColors.SUCCESS) else colors.onSurface,
                                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
                            )
                            TextField(
                                state = moneyState,
                                label = "0.00",
                                useLabelAsPlaceholder = true,
                                lineLimits = TextFieldLineLimits.SingleLine,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = TextStyle(
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (currentType == Bill.TYPE_INCOME) Color(AppColors.SUCCESS) else colors.onSurface,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // —— 明细分组 ——
            item(key = "detailTitle") {
                SectionTitle(text = "明细", topPadding = 2.dp, bottomPadding = 0.dp)
            }
            item(key = "detailFields") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Field(
                            state = cateState,
                            label = "分类（一二级用 · 分隔）",
                            modifier = Modifier.weight(1f),
                        )
                        if (savedCategories.isNotEmpty()) {
                            QuickActionChip(
                                text = "选择",
                                onClick = { showCategoryPicker = true },
                            )
                        }
                    }
                    Field(state = remarkState, label = "备注")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Field(
                            state = timeState,
                            label = "时间（留空取当前）",
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionChip(
                            text = "现在",
                            onClick = {
                                val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                                timeState.initWith(now)
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Field(state = bookState, label = "账本", modifier = Modifier.weight(1f))
                        if (recognizeCoupon) {
                            Field(
                                state = couponState,
                                label = "优惠券抵扣",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // —— 资产 / 转账信息 ——
            if (Bill.needsSecondAccount(currentType)) {
                item(key = "transferTitle") {
                    SectionTitle(text = "转账信息", topPadding = 2.dp, bottomPadding = 0.dp)
                }
                item(key = "transferFields") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(state = accountState, label = "转出账户")
                        Field(state = account2State, label = "转入账户")
                        if (savedAccounts.isNotEmpty()) {
                            QuickChipRow(
                                items = savedAccounts,
                                selected = accountState.text.toString().trim(),
                                onSelect = { picked ->
                                    if (accountState.text.isBlank()) {
                                        accountState.initWith(picked)
                                    } else {
                                        account2State.initWith(picked)
                                    }
                                },
                            )
                        }
                        Field(state = feeState, label = "手续费", keyboardType = KeyboardType.Decimal)
                    }
                }
            } else {
                item(key = "accountTitle") {
                    SectionTitle(text = "资产账户", topPadding = 2.dp, bottomPadding = 0.dp)
                }
                item(key = "accountField") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Field(state = accountState, label = "账户名称")
                        if (savedAccounts.isNotEmpty()) {
                            QuickChipRow(
                                items = savedAccounts,
                                selected = accountState.text.toString().trim(),
                                onSelect = { accountState.initWith(it) },
                            )
                        }
                    }
                }
            }

            // —— 标签 ——
            item(key = "tagsTitle") {
                SectionTitle(text = "标签", topPadding = 2.dp, bottomPadding = 0.dp)
            }
            item(key = "tagsField") {
                Field(state = tagsState, label = "逗号分隔（需已存在于钱迹）")
            }

            // —— AI 识别详情卡片：分栏指标 + 整行点击展开 ——
            if (rawResponse.isNotBlank()) {
                item(key = "aiTitle") {
                    SectionTitle(text = "AI 识别详情", topPadding = 2.dp, bottomPadding = 0.dp)
                }
                item(key = "aiCard") {
                    AiDetailCard(
                        imageKb = existingRecord?.imageKb ?: 0,
                        usage = tokenUsage,
                        rawResponse = rawResponse,
                        expanded = showRaw,
                        onToggle = { showRaw = !showRaw },
                    )
                }
            }
        }

        // —— 分组可搜索分类选择器（GlassBottomSheet） ——
        CategoryPickerSheet(
            show = showCategoryPicker,
            backdrop = backdrop,
            categories = savedCategories,
            selected = cateState.text.toString().trim(),
            onDismiss = { showCategoryPicker = false },
            onSelect = { display ->
                cateState.initWith(display)
                showCategoryPicker = false
            },
        )

        // —— 截图放大预览（始终保持组合） ——
        OverlayDialog(
            title = "账单截图",
            show = showImagePreview && thumbPath != null,
            motion = DialogMotion.Glass,
            surface = glassDialogSurface(backdrop),
            onDismissRequest = { showImagePreview = false },
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (thumbPath != null) {
                    AsyncImage(
                        model = File(thumbPath),
                        contentDescription = "账单截图",
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.FillWidth,
                    )
                }
                Spacer(Modifier.height(12.dp))
                TextButton(
                    text = "关闭",
                    onClick = { showImagePreview = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // —— 删除确认（玻璃对话框） ——
        OverlayDialog(
            title = "删除记录",
            show = showDeleteConfirm,
            onDismissRequest = { showDeleteConfirm = false },
            motion = DialogMotion.Glass,
            surface = glassDialogSurface(backdrop),
        ) {
            Column {
                Text(
                    text = "删除后无法恢复，确定删除这条记录吗？",
                    style = MiuixTheme.textStyles.main,
                    color = colors.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                existingRecord?.thumbPath?.let { p ->
                                    val deleted = File(p).delete()
                                    if (!deleted) Unit
                                }
                                HistoryStore.remove(context, id)
                                onBack()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColors(
                            color = Color.Transparent,
                            textColor = colors.error,
                        ),
                    )
                }
            }
        }
    }
}

/** AI 识别详情卡片：分栏展示图片与 token 指标 + 整行点击平滑展开原始返回 */
@Composable
private fun AiDetailCard(
    imageKb: Int,
    usage: TokenUsage?,
    rawResponse: String,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Card(insideMargin = PaddingValues(0.dp)) {
        Column {
            if (imageKb > 0 || usage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (imageKb > 0) {
                        AiMetricCell(label = "图片", value = "${imageKb}KB", modifier = Modifier.weight(1f))
                    }
                    if (usage != null) {
                        if (imageKb > 0) AiMetricDivider()
                        AiMetricCell(label = "输入", value = "${usage.promptTokens}", modifier = Modifier.weight(1f))
                        AiMetricDivider()
                        AiMetricCell(label = "输出", value = "${usage.completionTokens}", modifier = Modifier.weight(1f))
                        AiMetricDivider()
                        AiMetricCell(label = "总计", value = "${usage.totalTokens}", modifier = Modifier.weight(1f))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .height(0.5.dp)
                        .background(colors.dividerLine),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "原始返回内容",
                    style = MiuixTheme.textStyles.main,
                    color = colors.onSurface,
                )
                val chevronRotation by animateFloatAsState(
                    targetValue = if (expanded) -90f else 90f,
                    label = "aiChevron",
                )
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = colors.onSurfaceVariantSummary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation },
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f)) + fadeOut(tween(140)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.onSurface.copy(alpha = 0.05f))
                        .padding(10.dp)
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = rawResponse,
                        style = MiuixTheme.textStyles.footnote2,
                        color = colors.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AiMetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MiuixTheme.textStyles.subtitle,
            fontWeight = FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}

@Composable
private fun AiMetricDivider() {
    Box(
        modifier = Modifier
            .width(0.5.dp)
            .height(24.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

/** 分组可搜索分类选择器（GlassBottomSheet） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryPickerSheet(
    show: Boolean,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    categories: List<String>,
    selected: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var query by remember(show) { mutableStateOf("") }
    val sheetMaxHeight = (LocalConfiguration.current.screenHeightDp * 0.68f).dp.coerceIn(340.dp, 560.dp)

    // 按一级分类分组：Pair(分组名, List<Pair(展示全名, 芯片短名)>)
    val groups = remember(categories, query) {
        val q = query.trim()
        val filtered = categories.filter { raw ->
            val display = raw.replace("/::/", " · ")
            q.isEmpty() || raw.contains(q, ignoreCase = true) || display.contains(q, ignoreCase = true)
        }
        val map = LinkedHashMap<String, MutableList<Pair<String, String>>>()
        filtered.forEach { raw ->
            if (raw.contains("/::/")) {
                val (parent, child) = raw.split("/::/", limit = 2)
                map.getOrPut(parent.trim()) { mutableListOf() }.add("$parent · $child" to child.trim())
            } else {
                map.getOrPut("其他分类") { mutableListOf() }.add(raw to raw)
            }
        }
        map.entries.map { it.key to it.value }
    }

    GlassBottomSheet(
        show = show,
        backdrop = backdrop,
        title = "选择分类",
        onDismissRequest = onDismiss,
        endAction = {
            GlassIconButton(onClick = onDismiss) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                    contentDescription = "关闭",
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .imePadding()
                .padding(innerPadding),
        ) {
            BasicInputField(
                query = query,
                onQueryChange = { query = it },
                label = "搜索分类",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            val colors = MiuixTheme.colorScheme
            if (groups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "没有匹配的分类",
                        style = MiuixTheme.textStyles.main,
                        color = colors.onSurfaceVariantSummary,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    groups.forEach { (groupName, entries) ->
                        item(key = "cat-group-$groupName") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SectionTitle(text = groupName, topPadding = 4.dp, bottomPadding = 0.dp)
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    entries.forEach { (fullDisplay, chipLabel) ->
                                        val active = fullDisplay == selected
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (active) colors.primary.copy(alpha = 0.14f)
                                                    else colors.onSurface.copy(alpha = 0.06f),
                                                )
                                                .clickable { onSelect(fullDisplay) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            if (active) {
                                                Icon(
                                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                                                    contentDescription = null,
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                            Text(
                                                text = chipLabel,
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = if (active) colors.primary else colors.onSurface,
                                                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                                                maxLines = 1,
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
    }
}

@Composable
private fun Field(
    state: TextFieldState,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
) {
    TextField(
        state = state,
        label = label,
        useLabelAsPlaceholder = true,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
    )
}

/** 快捷标签横向选择条（用于数量较少的资产账户） */
@Composable
private fun QuickChipRow(
    items: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            val active = item == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) colors.primary.copy(alpha = 0.14f) else colors.surfaceContainer)
                    .clickable { onSelect(item) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = item,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (active) colors.primary else colors.onSurfaceVariantSummary,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 轻操作小标签（如「现在」一键填入时间、「选择」打开分类弹层） */
@Composable
private fun QuickActionChip(text: String, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.primary.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.button,
            color = colors.primary,
            maxLines = 1,
        )
    }
}
