package me.rerere.rikkahub.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface StickerImportResult {
    data class Success(val imagePath: String) : StickerImportResult
    data class Failure(val message: String) : StickerImportResult
}

/**
 * 把用户选中的贴纸复制到应用私有目录。系统文件选择器给的临时 URI 不能长期保存，
 * 复制后的路径才能被聊天界面和已保存的预设反复读取；不申请存储权限。
 */
object BubbleStickerStorage {
    private const val MAX_BYTES = 20L * 1024 * 1024
    private val SUPPORTED = setOf("png", "jpg", "webp", "gif")

    suspend fun importImage(context: Context, uri: Uri): StickerImportResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri)
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        val extension = stickerExtensionFor(mimeType, displayName)
            ?: return@withContext StickerImportResult.Failure("只支持 PNG / JPG / WebP / GIF 图片")

        val directory = File(context.applicationContext.filesDir, "bubble_stickers")
        if (!directory.exists() && !directory.mkdirs()) {
            return@withContext StickerImportResult.Failure("贴纸保存失败，请重试")
        }
        val target = File(directory, "sticker_${UUID.randomUUID()}.$extension")
        try {
            val input = resolver.openInputStream(uri)
                ?: return@withContext StickerImportResult.Failure("无法读取这张图片")
            input.use { source ->
                target.outputStream().use { sink ->
                    val buffer = ByteArray(8 * 1024)
                    var total = 0L
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) {
                            target.delete()
                            return@withContext StickerImportResult.Failure("图片太大（最大 20MB）")
                        }
                        sink.write(buffer, 0, read)
                    }
                }
            }
            if (target.length() <= 0L) {
                target.delete()
                StickerImportResult.Failure("无法读取这张图片")
            } else {
                StickerImportResult.Success(target.absolutePath)
            }
        } catch (e: CancellationException) {
            target.delete()
            throw e
        } catch (e: Exception) {
            target.delete()
            StickerImportResult.Failure("贴纸保存失败，请重试")
        }
    }

    internal fun stickerExtensionFor(mimeType: String?, displayName: String?): String? {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        val fromMime = when (mime) {
            "image/png" -> "png"
            "image/jpeg", "image/jpg" -> "jpg"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> null
        }
        if (fromMime != null) return fromMime
        val extension = displayName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
        return extension?.takeIf { it in SUPPORTED }
    }
}
