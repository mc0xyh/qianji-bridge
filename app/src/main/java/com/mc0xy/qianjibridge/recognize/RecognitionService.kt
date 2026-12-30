package com.mc0xy.qianjibridge.recognize

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import com.mc0xy.qianjibridge.MainActivity
import com.mc0xy.qianjibridge.R
import com.mc0xy.qianjibridge.ai.AiClient
import com.mc0xy.qianjibridge.ai.finalizeBill
import com.mc0xy.qianjibridge.data.HistoryRecord
import com.mc0xy.qianjibridge.data.HistoryStore
import com.mc0xy.qianjibridge.data.ModelsDevRepository
import com.mc0xy.qianjibridge.data.RecordStatus
import com.mc0xy.qianjibridge.data.SettingsStore
import com.mc0xy.qianjibridge.qianji.Bill
import com.mc0xy.qianjibridge.qianji.displayCatename
import com.mc0xy.qianjibridge.qianji.QianjiDeeplink
import com.mc0xy.qianjibridge.util.ImageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * 后台识别服务：接收分享后应用切后台，由 Live Update 通知实时反馈识别进度。
 * 使用 shortService 前台类型（Android 14+），识别完成即结束。
 */
class RecognitionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val filePath = intent?.getStringExtra(EXTRA_FILE)
        if (filePath.isNullOrEmpty()) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 分享 Activity 已预写入「识别中」历史卡，沿用同一 ID 以便全程更新同一张卡片
        val recordId = intent?.getStringExtra(EXTRA_RECORD_ID) ?: UUID.randomUUID().toString()
        createChannel(this)
        ImageUtils.cleanStaleCache(this)
        // 立即进入前台（shortService 要求尽快 startForeground）
        val start = buildNotification(
            title = "正在识别账单…",
            text = "钱迹桥正在后台分析你分享的图片",
            progress = null,
            ongoing = true,
            editRecordId = null,
            chip = "准备中",
        )
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, start, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } else {
            startForeground(NOTIF_ID, start)
        }

        val file = File(filePath)
        scope.launch {
            try {
                // 清理上次识别被杀留下的孤儿「识别中」记录（豁免本次刚预写入的卡片）
                HistoryStore.failAllProcessing(this@RecognitionService, "识别中断（应用被结束）", exceptId = recordId)
                update("正在读取图片…", 5, ongoing = true, chip = "读取中")
                if (!file.exists() || file.length() <= 0L) {
                    throw IllegalStateException("分享的图片缓存不存在，请重试分享")
                }
                // 识别开始即进入历史（识别中状态），随进度实时更新
                HistoryStore.add(
                    this@RecognitionService,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        bill = Bill(),
                        status = RecordStatus.PROCESSING,
                        detail = "正在识别…",
                    ),
                )
                val thumbPath = withContext(Dispatchers.IO) {
                    ImageUtils.saveThumbnail(file, File(filesDir, "thumbs"), recordId)
                }
                val image = withContext(Dispatchers.IO) { ImageUtils.loadBase64Raw(file) }
                HistoryStore.add(
                    this@RecognitionService,
                    HistoryRecord(
                        id = recordId,
                        createdAt = System.currentTimeMillis(),
                        thumbPath = thumbPath,
                        bill = Bill(),
                        status = RecordStatus.PROCESSING,
                        detail = "AI 分析中 · 原图 ${image.kb}KB ${image.width}×${image.height} 直传（未压缩）",
                    ),
                )

                val settings = SettingsStore.load(this@RecognitionService)
                if (settings.apiKey.isBlank() || settings.baseUrl.isBlank() || settings.model.isBlank()) {
                    throw IllegalStateException("尚未完成 AI 配置，请先打开应用设置")
                }
                // 视觉能力预检：已知不支持图片的模型直接失败，避免纯文本回答产生编造数据
                ModelsDevRepository.nonVisionReason(this@RecognitionService, settings.model)?.let {
                    throw IllegalStateException(it)
                }

                update("AI 正在分析账单…", 35, ongoing = true, chip = "识别中")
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
                // 图片疑似未被接收（用量异常偏低）时，识别结果不可信
                val suspectWarning = if (analysis.imageSuspect) {
                    "⚠️ 图片疑似未被模型接收（用量仅 ${analysis.usage?.promptTokens} tokens），结果不可信，请确认模型支持视觉"
                } else ""

                val bill = finalizeBill(raw, settings)
                val errors = QianjiDeeplink.validate(bill)
                if (errors.isNotEmpty()) throw IllegalArgumentException(errors.first())
                val deeplink = QianjiDeeplink.build(bill, settings.showQianjiResult)

                HistoryStore.add(
                    this@RecognitionService,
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

                update("正在发送到钱迹…", 85, ongoing = true, chip = "发送中")
                if (settings.autoSend && !analysis.imageSuspect) {
                    // Android 10+ 限制后台直接唤起其他应用（拦截无异常、静默失败）：
                    // 先把状态保持为 PENDING，由 MainActivity 真正调用 QianjiDeeplink.send() 后再回写 SENT/FAILED，
                    // 避免历史页出现「实际未发送却显示已发送」的假状态。
                    val routed = runCatching {
                        startActivity(
                            Intent(this@RecognitionService, MainActivity::class.java)
                                .putExtra(MainActivity.EXTRA_SEND_DEEPLINK, deeplink)
                                .putExtra(MainActivity.EXTRA_SEND_RECORD_ID, recordId)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }.isSuccess
                    updateRecord(
                        recordId, bill, deeplink, thumbPath, RecordStatus.PENDING,
                        if (routed) "识别完成 · 等待跳转钱迹" else "识别完成 · 请点按通知发送到钱迹",
                        analysis.rawContent, analysis.usage, analysis.imageSuspect, image.kb,
                    )
                    finishNotification(
                        title = "识别完成",
                        text = "¥${bill.money}　${bill.displayCatename} · 点按通知发送到钱迹",
                        chip = "待发送",
                        editRecordId = null,
                        keepOngoing = routed,
                        tapDeeplink = deeplink,
                        tapRecordId = recordId,
                    )
                } else {
                    val reasonText = if (analysis.imageSuspect) {
                        "疑似未收到图片，请点击人工核对"
                    } else {
                        "¥${bill.money}　${bill.displayCatename} · 点击手动编辑"
                    }
                    finishNotification(
                        title = if (analysis.imageSuspect) "结果待核对" else "识别完成，待确认",
                        text = reasonText,
                        chip = "待确认",
                        editRecordId = recordId,
                        keepOngoing = false,
                    )
                    if (!analysis.imageSuspect) {
                        runCatching {
                            startActivity(
                                Intent(this@RecognitionService, MainActivity::class.java)
                                    .putExtra(MainActivity.EXTRA_EDIT_RECORD_ID, recordId)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 失败时保留已有字段（缩略图/传输证据），编辑页仍可展示截图供手动补录
                val prev = HistoryStore.get(this@RecognitionService, recordId)
                HistoryStore.update(
                    this@RecognitionService,
                    (prev ?: HistoryRecord(id = recordId, createdAt = System.currentTimeMillis(), bill = Bill()))
                        .copy(status = RecordStatus.FAILED, detail = e.message ?: "未知错误"),
                )
                finishNotification(
                    title = "识别失败",
                    text = (e.message ?: "未知错误") + " · 点击手动编辑",
                    chip = "失败",
                    editRecordId = recordId,
                    keepOngoing = false,
                )
            } finally {
                // 识别结束后立即清理临时分享原图，避免占用 cacheDir
                if (file.exists()) {
                    val deleted = file.delete()
                    if (!deleted) Unit
                }
                // DETACH：保留最终结果通知
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun updateRecord(
        id: String,
        bill: Bill,
        deeplink: String,
        thumbPath: String?,
        status: Int,
        detail: String,
        rawResponse: String = "",
        usage: com.mc0xy.qianjibridge.data.TokenUsage? = null,
        imageSuspect: Boolean = false,
        imageKb: Int = 0,
    ) {
        HistoryStore.update(
            this@RecognitionService,
            HistoryRecord(
                id = id,
                createdAt = System.currentTimeMillis(),
                thumbPath = thumbPath,
                bill = bill,
                deeplink = deeplink,
                status = status,
                detail = detail,
                rawResponse = rawResponse,
                usage = usage,
                imageSuspect = imageSuspect,
                imageKb = imageKb,
            ),
        )
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun update(text: String, progress: Int, ongoing: Boolean, chip: String) {
        notifyInternal(
            title = "正在识别账单…",
            text = text,
            progress = progress,
            ongoing = ongoing,
            editRecordId = null,
            chip = chip,
        )
    }

    private fun finishNotification(
        title: String,
        text: String,
        chip: String,
        editRecordId: String?,
        keepOngoing: Boolean,
        tapDeeplink: String? = null,
        tapRecordId: String? = null,
    ) {
        notifyInternal(
            title = title,
            text = text,
            progress = 100,
            ongoing = keepOngoing,
            editRecordId = editRecordId,
            chip = chip,
            tapDeeplink = tapDeeplink,
            tapRecordId = tapRecordId,
        )
        if (keepOngoing) {
            // 使用 applicationContext，避免 stopSelf() 后 Handler 持有 Service 引用泄漏
            val appCtx = applicationContext
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching { NotificationManagerCompat.from(appCtx).cancel(NOTIF_ID) }
            }, 6000L)
        }
    }

    private fun notifyInternal(
        title: String,
        text: String,
        progress: Int?,
        ongoing: Boolean,
        editRecordId: String?,
        chip: String?,
        tapDeeplink: String? = null,
        tapRecordId: String? = null,
    ) {
        runCatching {
            NotificationManagerCompat.from(this).notify(
                NOTIF_ID,
                buildNotification(title, text, progress, ongoing, editRecordId, chip, tapDeeplink, tapRecordId),
            )
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        progress: Int?,
        ongoing: Boolean,
        editRecordId: String?,
        chip: String?,
        tapDeeplink: String? = null,
        tapRecordId: String? = null,
    ): Notification {
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setAutoCancel(!ongoing)
        if (text.isNotBlank()) {
            builder.setStyle(Notification.BigTextStyle().bigText(text))
        }
        if (progress != null) {
            builder.setProgress(100, progress, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        if (Build.VERSION.SDK_INT >= 36) {
            // Live Update 促升：Android 16+ 状态栏/锁屏实时卡片
            builder.setRequestPromotedOngoing(true)
            // 状态条状标签：用阶段短文本承载关键状态（≤7 字符完整显示）
            builder.setShortCriticalText(chip ?: title.take(6))
        }
        // 点击意图：优先手动编辑；否则支持「点按通知 → 主界面转发 deeplink 给钱迹」兜底
        val tapIntent = when {
            editRecordId != null -> Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_EDIT_RECORD_ID, editRecordId)
            tapDeeplink != null -> Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SEND_DEEPLINK, tapDeeplink)
                .apply {
                    tapRecordId?.let { putExtra(MainActivity.EXTRA_SEND_RECORD_ID, it) }
                }
            else -> null
        }
        tapIntent?.let { intent ->
            val pi = PendingIntent.getActivity(
                this, 0,
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.setContentIntent(pi)
        }
        return builder.build()
    }

    companion object {
        const val EXTRA_FILE = "extra_file"
        const val EXTRA_RECORD_ID = "extra_record_id"
        private const val CHANNEL_ID = "recognition"
        private const val NOTIF_ID = 1001

        fun createChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "账单识别进度",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = "分享图片后后台 AI 识别的实时进度" }
            NotificationManagerCompat.from(context).createNotificationChannel(channel)
        }

        /**
         * 分享瞬间立即 posting 初始进度通知（含状态条状标签），不等图片拷贝与服务启动——
         * 否则拷贝大图期间通知栏没有任何反馈，Live Update 卡片出现明显延迟。
         * 服务启动后以同一 NOTIF_ID 接管更新。
         */
        fun showInitialNotification(context: Context) {
            createChannel(context)
            runCatching {
                val builder = Notification.Builder(context, CHANNEL_ID)
                    .setContentTitle("正在识别账单…")
                    .setContentText("钱迹桥正在后台分析你分享的图片")
                    .setSmallIcon(R.drawable.ic_notification)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setProgress(0, 0, true)
                if (Build.VERSION.SDK_INT >= 36) {
                    builder.setRequestPromotedOngoing(true)
                    builder.setShortCriticalText("准备中")
                }
                NotificationManagerCompat.from(context).notify(NOTIF_ID, builder.build())
            }
        }
    }
}
