package com.mc0xy.qianjibridge

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.ai.finalizeBill
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.ui.theme.AppColors
import com.mc0xy.qianjibridge.ui.theme.AppTheme
import com.mc0xy.qianjibridge.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.UUID

private enum class Phase { ANALYZING, SUCCESS, FAILED }

private data class ShareUi(
    val phase: Phase = Phase.ANALYZING,
    val message: String = "",
    val recordId: String? = null,
)

class ShareReceiveActivity : ComponentActivity() {

    private val uiState = mutableStateOf(ShareUi())
    private var imageUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        imageUri = intent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        setContent {
            AppTheme {
                ShareOverlay(
                    state = uiState.value,
                    onRetry = { imageUri?.let { process(it) } },
                    onOpenApp = { recordId ->
                        startActivity(
                            Intent(this, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_EDIT_RECORD_ID, recordId)
                        )
                        finish()
                    },
                    onClose = { finish() },
                )
            }
        }
        val uri = imageUri
        if (uri == null) {
            failWith("未获取到图片分享内容", null)
        } else {
            process(uri)
        }
    }

    private fun process(uri: Uri) {
        uiState.value = ShareUi(Phase.ANALYZING, "正在识别图片…")
        lifecycleScope.launch {
            val recordId = UUID.randomUUID().toString()
            try {
                // 1. 缩略图 + 压缩
                val thumbPath = withContext(Dispatchers.IO) { ImageUtils.saveThumbnail(this@ShareReceiveActivity, uri, recordId) }
                val base64 = withContext(Dispatchers.IO) {
                    ImageUtils.loadBase64Jpeg(this@ShareReceiveActivity, uri)
                } ?: throw IllegalStateException("图片读取失败")

                // 2. 设置检查
                val settings = SettingsStore.load(this@ShareReceiveActivity)
                if (settings.apiKey.isBlank() || settings.baseUrl.isBlank() || settings.model.isBlank()) {
                    throw IllegalStateException("尚未完成 AI 配置，请先打开应用设置")
                }

                // 3. AI 识别
                uiState.value = ShareUi(Phase.ANALYZING, "AI 正在分析账单…")
                val raw = AiClient.analyzeBill(
                    settings.baseUrl,
                    settings.apiKey,
                    settings.model,
                    base64,
                    systemPrompt = AiClient.buildSystemPrompt(settings),
                ).getOrElse { throw IllegalStateException("AI 识别失败：${it.message}") }

                // 4. 映射 + 默认值 + 校验
                val bill = finalizeBill(raw, settings)
                val errors = QianjiDeeplink.validate(bill)
                if (errors.isNotEmpty()) throw IllegalArgumentException(errors.first())
                val deeplink = QianjiDeeplink.build(bill, settings.showQianjiResult)

                // 5. 保存记录
                HistoryStore.add(
                    this@ShareReceiveActivity,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        thumbPath = thumbPath,
                        bill = bill,
                        deeplink = deeplink,
                        status = RecordStatus.PENDING,
                        detail = "识别完成",
                    ),
                )

                // 6. 发送或转人工
                if (settings.autoSend) {
                    val sent = QianjiDeeplink.send(this@ShareReceiveActivity, deeplink)
                    updateRecord(recordId, bill, deeplink, thumbPath, if (sent) RecordStatus.SENT else RecordStatus.FAILED,
                        if (sent) "" else "唤起钱迹失败，请确认已安装并登录钱迹")
                    if (sent) {
                        uiState.value = ShareUi(Phase.SUCCESS, "已发送到钱迹：¥${bill.money}", recordId)
                        delay(1200)
                        finish()
                    } else {
                        throw IllegalStateException("唤起钱迹失败，请确认已安装并登录钱迹")
                    }
                } else {
                    uiState.value = ShareUi(Phase.SUCCESS, "识别成功：¥${bill.money}，正在打开确认页…", recordId)
                    delay(800)
                    startActivity(
                        Intent(this@ShareReceiveActivity, MainActivity::class.java)
                            .putExtra(MainActivity.EXTRA_EDIT_RECORD_ID, recordId)
                    )
                    finish()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e.message ?: "未知错误", recordId)
            }
        }
    }

    private suspend fun updateRecord(
        id: String, bill: Bill, deeplink: String, thumbPath: String?, status: Int, detail: String,
    ) {
        HistoryStore.update(
            this@ShareReceiveActivity,
            HistoryRecord(
                id = id,
                createdAt = System.currentTimeMillis(),
                thumbPath = thumbPath,
                bill = bill,
                deeplink = deeplink,
                status = status,
                detail = detail,
            ),
        )
    }

    private fun failWith(message: String, recordId: String?) {
        if (recordId != null) {
            lifecycleScope.launch {
                HistoryStore.update(
                    this@ShareReceiveActivity,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        bill = Bill(),
                        status = RecordStatus.FAILED,
                        detail = message,
                    ),
                )
            }
        }
        uiState.value = ShareUi(Phase.FAILED, message, recordId)
    }
}

@Composable
private fun ShareOverlay(
    state: ShareUi,
    onRetry: () -> Unit,
    onOpenApp: (String?) -> Unit,
    onClose: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.windowDimming),
        contentAlignment = Alignment.Center,
    ) {
        Card(modifier = Modifier.padding(horizontal = 40.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (state.phase) {
                    Phase.ANALYZING -> {
                        CircularProgressIndicator(modifier = Modifier.height(48.dp))
                        Spacer(Modifier.height(16.dp))
                        Text(text = state.message, style = MiuixTheme.textStyles.main)
                    }
                    Phase.SUCCESS -> {
                        Text(text = "✓", style = MiuixTheme.textStyles.title1, color = Color(AppColors.SUCCESS))
                        Spacer(Modifier.height(12.dp))
                        Text(text = state.message, style = MiuixTheme.textStyles.main, textAlign = TextAlign.Center)
                    }
                    Phase.FAILED -> {
                        Text(text = "识别失败", style = MiuixTheme.textStyles.title3, color = colors.error)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MiuixTheme.textStyles.footnote1,
                            color = colors.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onRetry, modifier = Modifier.weight(1f)) { Text("重试") }
                            state.recordId?.let { id ->
                                Button(onClick = { onOpenApp(id) }, modifier = Modifier.weight(1f)) { Text("手动编辑") }
                            }
                            Button(onClick = onClose, modifier = Modifier.weight(1f)) { Text("关闭") }
                        }
                    }
                }
            }
        }
    }
}
