package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.displayCatename
import com.mc0xy.qianjibridge.ui.Screen
import com.mc0xy.qianjibridge.ui.components.SectionTitle
import com.mc0xy.qianjibridge.ui.theme.AppColors
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.verticalScrollBar
import top.yukonga.miuix.kmp.interfaces.ExperimentalScrollBarApi
import top.yukonga.miuix.kmp.nav.transition.navTransitionSource
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 按自然日分组后的历史数据 */
private data class HistoryDayGroup(
    val key: String,
    val label: String,
    val records: List<HistoryRecord>,
)

@OptIn(ExperimentalScrollBarApi::class)
@Composable
fun HistoryPage(
    topPadding: Dp,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    isVisible: Boolean,
    onEdit: (HistoryRecord) -> Unit,
) {
    val context = LocalContext.current
    // 仅在页面可见且处于 RESUMED 时刷新/轮询，避免切到「设置」页或后台空转读盘
    var isResumed by remember { mutableStateOf(true) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val active = isVisible && isResumed
    val records by produceState(emptyList<HistoryRecord>(), active) {
        value = HistoryStore.list(context)
        if (!active) return@produceState
        // 存在「识别中」记录时每 2 秒轮询，识别完成后自动停止
        while (value.any { it.status == RecordStatus.PROCESSING }) {
            delay(2000)
            value = HistoryStore.list(context)
        }
    }

    if (records.isEmpty()) {
        // 空态同样挂载 Miuix 阻尼回弹与 nestedScroll，保证顶栏折叠态与弹性一致
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            overscrollEffect = null,
            contentPadding = PaddingValues(
                start = 24.dp, end = 24.dp,
                top = topPadding + 96.dp, bottom = 12.dp + bottomPadding,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "empty", contentType = "empty") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MiuixTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "¥",
                            style = MiuixTheme.textStyles.title2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("还没有记账记录", style = MiuixTheme.textStyles.title3)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "把支付截图或小票通过系统「分享」\n发送到钱迹桥，即可自动识别并记账",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        return
    }

    // 概览统计与按天分组缓存于 remember，避免滚动重组时反复遍历
    val summary = remember(records) { computeSummary(records) }
    val dayGroups = remember(records) { groupByDay(records) }
    val listState = rememberLazyListState()
    val scrollTrackPadding = PaddingValues(top = topPadding, bottom = bottomPadding)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEndHaptic()
            .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScrollBar(
                state = listState,
                trackPadding = scrollTrackPadding,
                interactive = false,
            ),
        overscrollEffect = null,
        contentPadding = PaddingValues(
            start = 12.dp, end = 12.dp,
            top = topPadding + 4.dp, bottom = 12.dp + bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "summary", contentType = "summary") {
            HistorySummaryCard(summary = summary)
        }

        dayGroups.forEach { group ->
            item(key = "day-${group.key}", contentType = "header") {
                SectionTitle(
                    text = group.label,
                    topPadding = 6.dp,
                    bottomPadding = 0.dp,
                )
            }
            items(group.records, key = { it.id }, contentType = { "record" }) { record ->
                HistoryCard(
                    record = record,
                    onClick = if (record.status == RecordStatus.PROCESSING) null else ({ onEdit(record) }),
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

private data class HistorySummary(
    val todayExpense: String,
    val totalCount: Int,
    val attentionCount: Int,
)

private fun computeSummary(records: List<HistoryRecord>): HistorySummary {
    val todayKey = dayKeyOf(System.currentTimeMillis())
    var expense = BigDecimal.ZERO
    var attention = 0
    records.forEach { r ->
        if (r.status == RecordStatus.PENDING || r.status == RecordStatus.FAILED) attention++
        if (r.status != RecordStatus.PROCESSING &&
            r.bill.type == Bill.TYPE_EXPENSE &&
            dayKeyOf(r.createdAt) == todayKey
        ) {
            r.bill.money.replace(",", "").toBigDecimalOrNull()?.let { expense = expense.add(it) }
        }
    }
    val expenseText = expense.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    return HistorySummary(
        todayExpense = expenseText,
        totalCount = records.size,
        attentionCount = attention,
    )
}

private fun dayKeyOf(timeMillis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timeMillis }
    return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}"
}

private fun groupByDay(records: List<HistoryRecord>): List<HistoryDayGroup> {
    val now = Calendar.getInstance()
    val todayKey = "${now.get(Calendar.YEAR)}-${now.get(Calendar.DAY_OF_YEAR)}"
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayKey = "${yesterday.get(Calendar.YEAR)}-${yesterday.get(Calendar.DAY_OF_YEAR)}"
    val labelFmt = SimpleDateFormat("MM月dd日", Locale.getDefault())
    val yearLabelFmt = SimpleDateFormat("yyyy年MM月dd日", Locale.getDefault())
    val currentYear = now.get(Calendar.YEAR)

    return records.groupBy { dayKeyOf(it.createdAt) }.map { (key, list) ->
        val sample = list.first().createdAt
        val sampleCal = Calendar.getInstance().apply { timeInMillis = sample }
        val label = when (key) {
            todayKey -> "今天"
            yesterdayKey -> "昨天"
            else -> if (sampleCal.get(Calendar.YEAR) == currentYear) {
                labelFmt.format(Date(sample))
            } else {
                yearLabelFmt.format(Date(sample))
            }
        }
        HistoryDayGroup(key = key, label = label, records = list)
    }
}

@Composable
private fun HistorySummaryCard(summary: HistorySummary) {
    val colors = MiuixTheme.colorScheme
    Card(insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SummaryMetric(
                label = "今日支出",
                value = "¥${summary.todayExpense}",
                valueColor = colors.onSurface,
                modifier = Modifier.weight(1.3f),
            )
            SummaryDivider()
            SummaryMetric(
                label = "累计记录",
                value = "${summary.totalCount}",
                valueColor = colors.onSurface,
                modifier = Modifier.weight(1f),
            )
            SummaryDivider()
            SummaryMetric(
                label = "待处理",
                value = "${summary.attentionCount}",
                valueColor = if (summary.attentionCount > 0) Color(AppColors.WARNING) else colors.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MiuixTheme.textStyles.title3,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
private fun SummaryDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MiuixTheme.colorScheme.dividerLine),
    )
}

@Composable
private fun HistoryCard(record: HistoryRecord, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val timeText = remember(record.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(record.createdAt))
    }
    val (statusText, statusColor) = when (record.status) {
        RecordStatus.SENT -> "已发送" to Color(AppColors.SUCCESS)
        RecordStatus.PENDING -> "待确认" to Color(AppColors.WARNING)
        RecordStatus.PROCESSING -> "识别中" to colors.primary
        else -> "失败" to colors.error
    }
    val processing = record.status == RecordStatus.PROCESSING

    val titleText = when {
        processing -> "正在识别账单…"
        record.bill.displayCatename.isNotBlank() -> record.bill.displayCatename
        else -> Bill.nameOf(record.bill.type)
    }

    val subtitleText = remember(record, timeText, processing) {
        if (processing) {
            record.detail.ifBlank { "AI 正在分析图片 · $timeText" }
        } else {
            val parts = mutableListOf<String>()
            if (record.imageSuspect) {
                parts.add("图片疑似未接收")
            } else {
                record.bill.remark?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
                    ?: record.bill.accountname?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
                    ?: if (record.status == RecordStatus.FAILED && record.detail.isNotBlank()) {
                        parts.add(record.detail)
                    } else {
                        parts.add(Bill.nameOf(record.bill.type))
                    }
            }
            parts.add(timeText)
            parts.joinToString(" · ")
        }
    }

    val amountText = when {
        processing -> ""
        record.bill.money.isBlank() -> "--"
        record.bill.type == Bill.TYPE_INCOME -> "+¥${record.bill.money}"
        record.bill.type == Bill.TYPE_EXPENSE -> "-¥${record.bill.money}"
        else -> "¥${record.bill.money}"
    }
    val amountColor = when {
        record.bill.type == Bill.TYPE_INCOME && !processing -> Color(AppColors.SUCCESS)
        record.status == RecordStatus.FAILED -> colors.onSurfaceVariantSummary
        else -> colors.onSurface
    }

    Card(
        modifier = modifier.then(
            if (onClick != null) {
                Modifier.navTransitionSource(
                    route = Screen.Edit(record.id),
                    cornerRadius = CardDefaults.CornerRadius,
                    containerColor = colors.surfaceContainer,
                )
            } else {
                Modifier
            },
        ),
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        // 使用 navTransitionSource 时按规范禁用 Sink 缩放，避免采集初始 bounds 偏移
        pressFeedbackType = PressFeedbackType.None,
        showIndication = onClick != null,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 左侧缩略图：有截图显示圆角截图，无截图显示账单类型首字底衬
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (!record.thumbPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(record.thumbPath),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Text(
                        text = Bill.nameOf(record.bill.type).take(1),
                        style = MiuixTheme.textStyles.headline1,
                        color = colors.onSurfaceVariantSummary,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            // 中间两行：分类主标题 + 备注/时间副信息
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MiuixTheme.textStyles.main,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitleText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (record.imageSuspect || record.status == RecordStatus.FAILED) {
                        colors.error
                    } else {
                        colors.onSurfaceVariantSummary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(10.dp))

            // 右侧：金额 + 柔和状态胶囊
            Column(horizontalAlignment = Alignment.End) {
                if (processing) {
                    InfiniteProgressIndicator()
                } else {
                    Text(
                        text = amountText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
                StatusPill(text = statusText, color = statusColor)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote2,
            color = color,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
