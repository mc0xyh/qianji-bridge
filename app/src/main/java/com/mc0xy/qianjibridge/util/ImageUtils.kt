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

/** 压缩后的图片载荷：base64 连同实际尺寸/大小，用于记录传输证据 */
data class LoadedImage(
    val base64: String,
    val width: Int,
    val height: Int,
    val jpegBytes: Int,
) {
    /** 实际发送的 KB 数（base64 解码后的字节近似值） */
    val kb: Int get() = (jpegBytes + 1023) / 1024
}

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

    /**
     * 读取本地图片并压缩为 base64 JPEG，供 AI 视觉接口使用。
     * 压缩策略按【面积】而非单边缩放：账单/聊天截图多为纵向长图，
     * 若按单边 1024 缩放，宽度会只剩 ~500px，文字小到模型看不清而开始编造。
     * 面积上限 1.35M 像素 + 单边上限 1568（主流视觉模型高细节阈值），保证文字可读。
     * 失败抛异常并带原因。
     */
    fun loadBase64Jpeg(
        file: File,
        maxArea: Int = 1_350_000,
        maxDim: Int = 1568,
        quality: Int = 85,
    ): LoadedImage {
        val bitmap = decodeForVision(file, maxArea, maxDim)
            ?: throw IllegalStateException("图片解码失败（格式不受支持或文件已损坏）")
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        val w = bitmap.width
        val h = bitmap.height
        bitmap.recycle()
        return LoadedImage(
            base64 = Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP),
            width = w,
            height = h,
            jpegBytes = bos.size(),
        )
    }

    /** 保存小尺寸缩略图到目标目录，返回文件路径；用于历史记录展示（可选步骤，失败返回 null） */
    /** 保存缩略图到目标目录（1024px，编辑页与放大预览都清晰），返回文件路径；失败返回 null */
    fun saveThumbnail(source: File, targetDir: File, id: String, size: Int = 1024): String? {
        val bitmap = decodeScaled(source, size) ?: return null
        return runCatching {
            targetDir.mkdirs()
            val f = File(targetDir, "$id.jpg")
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            f.absolutePath
        }.getOrNull()
    }

    /** 原始图片直传信息：不做任何压缩，仅探测 MIME 与尺寸 */
    data class RawImage(val mime: String, val base64: String, val kb: Int, val width: Int, val height: Int)

    /**
     * 读取本地图片原样编码为 base64（不缩放、不重编码、不降质量），供 AI 视觉接口使用。
     * 仅做魔数探测 MIME 与读取尺寸（inJustDecodeBounds），像素数据一字节不动。
     * 失败抛异常并带原因。
     */
    fun loadBase64Raw(file: File): RawImage {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("分享的图片内容为空")
        }
        val bytes = file.readBytes()
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            FileInputStream(file).use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        val kb = (bytes.size / 1024).coerceAtLeast(1)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            // 平台解不了的格式（如部分 HEIC）也照样直传，尺寸记 0
            return RawImage(detectImageMime(bytes), Base64.encodeToString(bytes, Base64.NO_WRAP), kb, 0, 0)
        }
        return RawImage(
            mime = detectImageMime(bytes),
            base64 = Base64.encodeToString(bytes, Base64.NO_WRAP),
            kb = kb,
            width = bounds.outWidth,
            height = bounds.outHeight,
        )
    }

    /** 魔数探测图片 MIME：PNG / JPEG / WebP / HEIC，其余按 JPEG 处理 */
    private fun detectImageMime(bytes: ByteArray): String = when {
        bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "image/png"
        bytes.size > 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte() -> "image/jpeg"
        bytes.size > 12 && bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte() -> "image/webp"
        bytes.size > 12 && bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() &&
            bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte() -> "image/heic"
        else -> "image/jpeg"
    }

    /** 清理超过 24 小时的分享缓存 */
    fun cleanStaleCache(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, "shared")
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }

    /** 视觉识别用解码：粗采样 + 精确缩放双阶段，最终满足面积与单边上限 */
    private fun decodeForVision(file: File, maxArea: Int, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        FileInputStream(file).use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

        // 粗采样：步进 2 直到预估面积进入上限
        var sample = 1
        var w = bounds.outWidth
        var h = bounds.outHeight
        while ((w / 2) * (h / 2) > maxArea) {
            sample *= 2
            w /= 2
            h /= 2
        }

        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = FileInputStream(file).use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return@runCatching null

        // 精确缩放：面积与单边双约束
        var scale = 1f
        val area = bitmap.width.toLong() * bitmap.height
        if (area > maxArea) scale = kotlin.math.sqrt(maxArea.toDouble() / area).toFloat()
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide * scale > maxDim) scale = min(scale, maxDim.toFloat() / maxSide)
        if (scale < 1f) {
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
            inPreferredConfig = Bitmap.Config.ARGB_8888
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
