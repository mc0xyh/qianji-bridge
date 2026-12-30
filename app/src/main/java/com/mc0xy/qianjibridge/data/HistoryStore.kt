package com.mc0xy.qianjibridge.data

import android.content.Context
import com.mc0xy.qianjibridge.qianji.Bill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** 历史记录状态 */
object RecordStatus {
    const val SENT = 0        // 已发送给钱迹
    const val FAILED = 1      // 识别或发送失败
    const val PENDING = 2     // 待人工确认
    const val PROCESSING = 3  // 识别进行中（分享后即建卡，随进度更新）
}

/** AI 调用 token 用量（OpenAI 兼容 usage 字段） */
@Serializable
data class TokenUsage(
    val promptTokens: Int = 0,
    val completionTokens: Int = 0,
    val totalTokens: Int = 0,
)

@Serializable
data class HistoryRecord(
    val id: String,
    val createdAt: Long,
    val thumbPath: String? = null,
    val bill: Bill,
    val deeplink: String = "",
    val status: Int = RecordStatus.FAILED,
    val detail: String = "",
    /** AI 原始返回内容（识别类记录保留，手动记账为空） */
    val rawResponse: String = "",
    /** 本次 AI 调用的 token 用量 */
    val usage: TokenUsage? = null,
    /** 图片疑似未被模型接收（用量异常偏低），识别结果不可信 */
    val imageSuspect: Boolean = false,
    /** 实际发送给 AI 的图片大小（KB），0=未知。与 usage 对照可判断图片是否被模型接收 */
    val imageKb: Int = 0,
)

object HistoryStore {

    private const val MAX_RECORDS = 200
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    private fun file(context: Context) = File(context.filesDir, "history.json")

    private suspend fun read(context: Context): List<HistoryRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val f = file(context)
            if (!f.exists()) return@runCatching emptyList()
            json.decodeFromString(ListSerializer(HistoryRecord.serializer()), f.readText())
        }.getOrDefault(emptyList())
    }

    private suspend fun write(context: Context, records: List<HistoryRecord>) = withContext(Dispatchers.IO) {
        runCatching {
            val target = file(context)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            val content = json.encodeToString(ListSerializer(HistoryRecord.serializer()), records)
            tmp.outputStream().use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                // 部分文件系统在目标已存在时 renameTo 会返回 false，兜底覆盖
                target.writeText(content, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    suspend fun list(context: Context): List<HistoryRecord> = mutex.withLock { read(context) }

    suspend fun get(context: Context, id: String): HistoryRecord? =
        list(context).firstOrNull { it.id == id }

    /** 新增记录（插到最前），超出上限裁剪 */
    suspend fun add(context: Context, record: HistoryRecord) = mutex.withLock {
        val list = read(context).toMutableList()
        list.removeAll { it.id == record.id }
        list.add(0, record)
        write(context, list.take(MAX_RECORDS))
    }

    suspend fun update(context: Context, record: HistoryRecord) = mutex.withLock {
        val list = read(context).toMutableList()
        val idx = list.indexOfFirst { it.id == record.id }
        if (idx >= 0) list[idx] = record else list.add(0, record)
        write(context, list.take(MAX_RECORDS))
    }

    /** 删除指定记录 */
    suspend fun remove(context: Context, id: String) = mutex.withLock {
        val list = read(context).toMutableList()
        list.removeAll { it.id == id }
        write(context, list)
    }

    suspend fun clear(context: Context) = mutex.withLock { write(context, emptyList()) }

    /**
     * 把所有 PROCESSING 记录标记为失败（识别中断）。
     * 同一时刻只应有一个识别任务，服务启动时调用可清理上次被杀留下的孤儿记录；
     * exceptId 用于豁免本次识别刚写入的记录（分享 Activity 先建卡、后启服务）。
     */
    suspend fun failAllProcessing(context: Context, reason: String = "识别中断", exceptId: String? = null) = mutex.withLock {
        val list = read(context).toMutableList()
        var changed = false
        for (i in list.indices) {
            if (list[i].status == RecordStatus.PROCESSING && list[i].id != exceptId) {
                list[i] = list[i].copy(status = RecordStatus.FAILED, detail = reason)
                changed = true
            }
        }
        if (changed) write(context, list)
    }
}
