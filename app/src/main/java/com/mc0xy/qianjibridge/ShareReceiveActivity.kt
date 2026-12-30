package com.mc0xy.qianjibridge

import android.content.Intent
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.ai.finalizeBill
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.recognize.RecognitionService
import com.mc0xy.qianjibridge.ui.theme.AppColors
import com.mc0xy.qianjibridge.ui.theme.AppTheme
import com.mc0xy.qianjibridge.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.util.UUID

private enum class Phase { ANALYZING, SUCCESS, FAILED }

private data class ShareUi(
    val phase: Phase = Phase.ANALYZING,
    val message: String = "",
    val recordId: String? = null,
)

class ShareReceiveActivity : ComponentActivity() {

    private val uiState = mutableStateOf<ShareUi?>(null)
    private var imageUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        imageUri = intent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        when {
            imageUri == null -> startForegroundRecognition(null, presetError = "未获取到图片分享内容")
            else -> dispatchBackground(imageUri!!)
        }
    }

    /**
     * 应用切入后台，Live Update 通知实时反馈识别进度。
     * 关键：必须在 Activity 存活期间把图片拷贝到私有目录——
     * 发送方授予的临时 URI 读权限会随本 Activity 结束被回收，
     * 后台服务直接读原始 URI 会抛 SecurityException 导致“图片读取失败”。
     * 拷贝在 IO 协程执行（大图不卡主线程），完成后立即 finish 回到发送方。
     */
    private fun dispatchBackground(uri: Uri) {
        // 分享瞬间立即出通知与 Status Chip，不等拷贝与服务启动
        RecognitionService.showInitialNotification(this)
        // 拷贝期间给一个极轻的视觉反馈（通常几百毫秒，几乎一闪而过）
        uiState.value = ShareUi(Phase.ANALYZING, "正在接收图片…")
        setContent {
            AppTheme {
                uiState.value?.let { state -> ShareOverlay(state = state, onRetry = {}, onOpenApp = {}, onClose = {}) }
            }
        }
        lifecycleScope.launch {
            val local = try {
                withContext(Dispatchers.IO) { ImageUtils.copyToCache(this@ShareReceiveActivity, uri) }
            } catch (e: IllegalStateException) {
                // 拷贝失败：保留在前台，把真实原因展示给用户
                startForegroundRecognition(uri, presetError = e.message)
                return@launch
            }
            // 分享瞬间立即写入「识别中」历史卡：用户马上打开 App 也能在历史页看到
            val recordId = UUID.randomUUID().toString()
            HistoryStore.add(
                this@ShareReceiveActivity,
                HistoryRecord(
                    id = recordId,
                    createdAt = System.currentTimeMillis(),
                    bill = Bill(),
                    status = RecordStatus.PROCESSING,
                    detail = "正在识别…",
                ),
            )
            RecognitionService.createChannel(this@ShareReceiveActivity)
            val service = Intent(this@ShareReceiveActivity, RecognitionService::class.java)
                .putExtra(RecognitionService.EXTRA_FILE, local.absolutePath)
                .putExtra(RecognitionService.EXTRA_RECORD_ID, recordId)
            if (Build.VERSION.SDK_INT >= 26) {
                startForegroundService(service)
            } else {
                startService(service)
            }
            // 立即切后台返回发送方，进度由通知与历史记录承载
            finish()
        }
    }

    /** 前台兜底（无通知权限或拷贝失败时）：保留透明加载页流程 */
    private fun startForegroundRecognition(uri: Uri?, presetError: String?) {
        uiState.value = when {
            presetError != null -> ShareUi(Phase.FAILED, presetError)
            else -> ShareUi(Phase.ANALYZING, "正在识别图片…")
        }
        setContent {
            AppTheme {
                uiState.value?.let { state ->
                    ShareOverlay(
                        state = state,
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
        }
        if (uri != null && presetError == null) {
            process(uri)
        }
    }

    private fun process(uri: Uri) {
        val recordId = UUID.randomUUID().toString()
        lifecycleScope.launch {
            try {
                HistoryStore.failAllProcessing(this@ShareReceiveActivity, "识别中断（应用被结束）")
                HistoryStore.add(
                    this@ShareReceiveActivity,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        bill = Bill(),
                        status = RecordStatus.PROCESSING,
                        detail = "正在识别…",
                    ),
                )
                val local = withContext(Dispatchers.IO) { ImageUtils.copyToCache(this@ShareReceiveActivity, uri) }
                val thumbPath = withContext(Dispatchers.IO) {
                    ImageUtils.saveThumbnail(local, File(filesDir, "thumbs"), recordId)
                }
                val image = withContext(Dispatchers.IO) { ImageUtils.loadBase64Raw(local) }
                HistoryStore.add(
                    this@ShareReceiveActivity,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        thumbPath = thumbPath,
                        bill = Bill(),
                        status = RecordStatus.PROCESSING,
                        detail = "AI 分析中 · 原图 ${image.kb}KB ${image.width}×${image.height} 直传（未压缩）",
                    ),
                )

                val settings = SettingsStore.load(this@ShareReceiveActivity)
                if (settings.apiKey.isBlank() || settings.baseUrl.isBlank() || settings.model.isBlank()) {
                    throw IllegalStateException("尚未完成 AI 配置，请先打开应用设置")
                }
                // 视觉能力预检：已知不支持图片的模型直接失败，避免编造数据
                ModelsDevRepository.nonVisionReason(this@ShareReceiveActivity, settings.model)?.let {
                    throw IllegalStateException(it)
                }

                uiState.value = ShareUi(Phase.ANALYZING, "AI 正在分析账单…")
                val analysis = AiClient.analyzeBill(
                    settings.baseUrl,
                    settings.apiKey,
                    settings.model,
                    image.base64,
                    systemPrompt = AiClient.buildSystemPrompt(settings),
                    reasoningEffort = settings.reasoningEffort.ifBlank { null },
                    imageKb = image.kb,
                    imageMime = image.mime,
                ).getOrElse { throw IllegalStateException("AI 识别失败：${it.message}") }
                val raw = analysis.bill
                val suspectWarning = if (analysis.imageSuspect) {
                    "⚠️ 图片疑似未被模型接收（用量仅 ${analysis.usage?.promptTokens} tokens），结果不可信，请确认模型支持视觉"
                } else ""

                val bill = finalizeBill(raw, settings)
                val errors = QianjiDeeplink.validate(bill)
                if (errors.isNotEmpty()) throw IllegalArgumentException(errors.first())
                val deeplink = QianjiDeeplink.build(bill, settings.showQianjiResult)

                HistoryStore.add(
                    this@ShareReceiveActivity,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        thumbPath = thumbPath,
                        bill = bill,
                        deeplink = deeplink,
                        status = RecordStatus.PENDING,
                        detail = if (suspectWarning.isEmpty()) "识别完成" else suspectWarning,
                        rawResponse = analysis.rawContent,
                        usage = analysis.usage,
                        imageSuspect = analysis.imageSuspect,
                        imageKb = image.kb,
                    ),
                )

                if (settings.autoSend) {
                    val sent = QianjiDeeplink.send(this@ShareReceiveActivity, deeplink)
                    HistoryStore.update(
                        this@ShareReceiveActivity,
                        HistoryRecord(
                            id = recordId,
                            createdAt = System.currentTimeMillis(),
                            thumbPath = thumbPath,
                            bill = bill,
                            deeplink = deeplink,
                            status = if (sent) RecordStatus.SENT else RecordStatus.FAILED,
                            detail = if (sent) suspectWarning else "唤起钱迹失败，请确认已安装并登录钱迹",
                            rawResponse = analysis.rawContent,
                            usage = analysis.usage,
                            imageSuspect = analysis.imageSuspect,
                            imageKb = image.kb,
                        ),
                    )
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
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e.message ?: "未知错误", recordId)
            }
        }
    }

    private fun failWith(message: String, recordId: String?) {
        if (recordId != null) {
            lifecycleScope.launch {
                // 失败时保留已有字段（缩略图等），编辑页仍可展示截图供手动补录
                val prev = HistoryStore.get(this@ShareReceiveActivity, recordId)
                HistoryStore.update(
                    this@ShareReceiveActivity,
                    (prev ?: HistoryRecord(id = recordId, createdAt = System.currentTimeMillis(), bill = Bill()))
                        .copy(status = RecordStatus.FAILED, detail = message),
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
                        InfiniteProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text(text = state.message, style = MiuixTheme.textStyles.main)
                    }
                    Phase.SUCCESS -> {
                        Icon(
                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Ok),
                            contentDescription = "成功",
                            tint = Color(AppColors.SUCCESS),
                            modifier = Modifier.size(40.dp),
                        )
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
