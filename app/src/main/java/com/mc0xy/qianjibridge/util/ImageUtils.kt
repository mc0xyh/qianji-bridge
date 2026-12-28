package com.mc0xy.qianjibridge.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min

object ImageUtils {

    /** 读取图片并压缩为 base64 JPEG，供 AI 视觉接口使用 */
    fun loadBase64Jpeg(context: Context, uri: Uri, maxDim: Int = 1024, quality: Int = 82): String? {
        val bitmap = decodeScaled(context, uri, maxDim) ?: return null
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        bitmap.recycle()
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
    }

    /** 保存小尺寸缩略图，返回文件路径；用于历史记录展示 */
    fun saveThumbnail(context: Context, uri: Uri, id: String, size: Int = 128): String? {
        val bitmap = decodeScaled(context, uri, size) ?: return null
        return runCatching {
            val dir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val f = File(dir, "$id.jpg")
            f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 70, it) }
            bitmap.recycle()
            f.absolutePath
        }.getOrNull()
    }

    private fun decodeScaled(context: Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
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
        var bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return@runCatching null

        // 精确缩放到 maxDim 以内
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
