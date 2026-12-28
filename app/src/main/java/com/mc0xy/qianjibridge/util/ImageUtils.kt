package com.mc0xy.qianjibridge.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import kotlin.math.max
import kotlin.math.min

object ImageUtils {

    /**
     * 把分享来的 URI 原样拷贝到应用私有缓存。
     * 必须在接收分享的 Activity 存活期间调用——发送方授予的临时 URI 读权限
     * 会随该 Activity 结束被回收，后台服务直接读原始 URI 会抛 SecurityException。
     * 失败时抛 IllegalStateException，message 可直接展示给用户。
     */
    fun copyToCache(context: Context, uri: Uri): File =
        try {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val f = File.createTempFile("share_", ".img", dir)
            context.contentResolver.openInputStream(uri)?.use { input ->
                f.outputStream().use { output -> input.copyTo(output) }
            } ?: throw IllegalStateException("无法打开分享的图片（临时读权限不可用）")
            if (f.length() <= 0L) throw IllegalStateException("分享的图片内容为空")
            f
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: SecurityException) {
            throw IllegalStateException("图片读取被拒绝：${e.message ?: "临时 URI 权限已失效"}", e)
        } catch (e: Exception) {
            throw IllegalStateException("图片读取失败：${e.message ?: e.javaClass.simpleName}", e)
        }

    /** 读取本地图片并压缩为 base64 JPEG，供 AI 视觉接口使用；失败抛异常并带原因 */
    fun loadBase64Jpeg(file: File, maxDim: Int = 1024, quality: Int = 82): String {
        val bitmap = decodeScaled(file, maxDim)
            ?: throw IllegalStateException("图片解码失败（格式不受支持或文件已损坏）")
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        bitmap.recycle()
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** 保存小尺寸缩略图到目标目录，返回文件路径；用于历史记录展示（可选步骤，失败返回 null） */
    fun saveThumbnail(source: File, targetDir: File, id: String, size: Int = 128): String? {
        val bitmap = decodeScaled(source, size) ?: return null
        return runCatching {
            targetDir.mkdirs()
            val f = File(targetDir, "$id.jpg")
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
            bitmap.recycle()
            f.absolutePath
        }.getOrNull()
    }

    /** 清理超过 24 小时的分享缓存 */
    fun cleanStaleCache(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "shared")
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }

    private fun decodeScaled(file: File, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        FileInputStream(file).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while (max(w, h) / 2 >= maxDim) {
            sample *= 2
            w /= 2
            h /= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        var bitmap = FileInputStream(file).use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return@runCatching null

        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide > maxDim) {
            val scale = min(1f, maxDim.toFloat() / maxSide)
            val scaled = Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
            if (scaled != bitmap) bitmap.recycle()
            bitmap = scaled
        }
        bitmap
    }.getOrNull()
}
