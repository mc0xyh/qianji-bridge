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
    const val SENT = 0      // 已发送给钱迹
    const val FAILED = 1    // 识别或发送失败
    const val PENDING = 2   // 待人工确认
}

@Serializable
data class HistoryRecord(
    val id: String,
    val createdAt: Long,
    val thumbPath: String? = null,
    val bill: Bill,
    val deeplink: String = "",
    val status: Int = RecordStatus.FAILED,
    val detail: String = "",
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
            file(context).writeText(json.encodeToString(ListSerializer(HistoryRecord.serializer()), records))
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

    suspend fun clear(context: Context) = mutex.withLock { write(context, emptyList()) }
}
