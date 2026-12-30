package com.mc0xy.qianjibridge.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.displayCatename
import com.mc0xy.qianjibridge.ui.sharedThumb
import com.mc0xy.qianjibridge.ui.theme.AppColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun HistoryPage(
    topPadding: Dp,
    bottomPadding: Dp,
    scrollBehavior: ScrollBehavior,
    onEdit: (HistoryRecord) -> Unit,
) {
    val context = LocalContext.current
    // 回到前台（ON_RESUME）时强制刷新：分享切后台后马上回 App，识别中卡片立即出现
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val records by produceState(emptyList<HistoryRecord>(), resumeTick) {
        // 存在「识别中」记录时每 2 秒轮询，识别完成后自动停止
        while (true) {
            value = HistoryStore.list(context)
            if (value.none { it.status == RecordStatus.PROCESSING }) break
            kotlinx.coroutines.delay(2000)
        }
    }

    if (records.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding + 64.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("还没有记录", style = MiuixTheme.textStyles.title3)
            Spacer(Modifier.height(8.dp))
            Text(
                "把支付截图或小票通过系统「分享」发送到钱迹桥试试",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(
            start = 12.dp, end = 12.dp,
            top = topPadding + 8.dp, bottom = 24.dp + bottomPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(records, key = { it.id }) { record ->
            // 识别中的记录不可点入编辑（还没有账单数据）
            HistoryCard(
                record = record,
                onClick = if (record.status == RecordStatus.PROCESSING) ({}) else ({ onEdit(record) }),
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun HistoryCard(record: HistoryRecord, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val timeText = remember(record.createdAt) {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(record.createdAt))
    }
    val (statusText, statusColor) = when (record.status) {
        RecordStatus.SENT -> "已发送" to Color(AppColors.SUCCESS)
        RecordStatus.PENDING -> "待确认" to Color(AppColors.WARNING)
        RecordStatus.PROCESSING -> "识别中" to MiuixTheme.colorScheme.primary
        else -> "失败" to colors.error
    }
    val processing = record.status == RecordStatus.PROCESSING

    Card(
        modifier = modifier,
        insideMargin = PaddingValues(12.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = record.thumbPath?.let { File(it) },
                contentDescription = null,
                modifier = Modifier
                    .sharedThumb("thumb-${record.id}")
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (processing) {
                        "正在识别这张图片…"
                    } else {
                        "¥${record.bill.money.ifBlank { "--" }}　${record.bill.displayCatename}"
                    },
                    style = MiuixTheme.textStyles.title3,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${Bill.nameOf(record.bill.type)} · $timeText" +
                        (record.detail.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                    style = MiuixTheme.textStyles.footnote1,
                    color = colors.onSurfaceVariantSummary,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(8.dp))
            if (processing) {
                InfiniteProgressIndicator()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = statusText,
                style = MiuixTheme.textStyles.subtitle,
                color = statusColor,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
