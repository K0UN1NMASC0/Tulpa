package me.rerere.rikkahub.utils

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.net.toUri
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface DrawerAssetImportResult {
    data class Success(val imagePath: String) : DrawerAssetImportResult
    data class Failure(val message: String) : DrawerAssetImportResult
}

/** 侧栏卡片背景图和贴纸的私有目录存储，避免系统选择器的临时 URI 过期后失效。 */
object DrawerAssetStorage {
    private const val MAX_BYTES = 20L * 1024 * 1024
    private val SUPPORTED = setOf("png", "jpg", "jpeg", "webp", "gif")

    suspend fun importImage(context: Context, uri: Uri): DrawerAssetImportResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        val extension = extensionFor(mimeType, displayName)
            ?: return@withContext DrawerAssetImportResult.Failure("只支持 PNG / JPG / WebP / GIF 图片")
        try {
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) return@withContext DrawerAssetImportResult.Failure("图片太大（最大 20MB）")
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            } ?: return@withContext DrawerAssetImportResult.Failure("无法读取这张图片")
            importBytes(context, bytes, extension)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DrawerAssetImportResult.Failure("图片保存失败，请重试")
        }
    }

    suspend fun importBytes(
        context: Context,
        bytes: ByteArray,
        extension: String,
    ): DrawerAssetImportResult = withContext(Dispatchers.IO) {
        if (bytes.isEmpty()) return@withContext DrawerAssetImportResult.Failure("图片内容为空")
        if (bytes.size > MAX_BYTES) return@withContext DrawerAssetImportResult.Failure("图片太大（最大 20MB）")
        val normalizedExtension = extension.lowercase(Locale.ROOT).let { if (it == "jpeg") "jpg" else it }
        if (normalizedExtension !in SUPPORTED) {
            return@withContext DrawerAssetImportResult.Failure("不支持的图片格式")
        }
        val directory = File(context.applicationContext.filesDir, "drawer_assets")
        if (!directory.exists() && !directory.mkdirs()) {
            return@withContext DrawerAssetImportResult.Failure("图片保存失败，请重试")
        }
        val target = File(directory, "drawer_${UUID.randomUUID()}.$normalizedExtension")
        try {
            target.outputStream().use { it.write(bytes) }
            DrawerAssetImportResult.Success(target.absolutePath)
        } catch (_: Exception) {
            target.delete()
            DrawerAssetImportResult.Failure("图片保存失败，请重试")
        }
    }

    /** 读取用于导出 JSON 的图片字节；也兼容旧的 content:// / file:// 背景地址。 */
    fun readBytes(context: Context, path: String): ByteArray? = runCatching {
        if (path.startsWith("content:") || path.startsWith("file:")) {
            context.contentResolver.openInputStream(path.toUri())?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_BYTES) return@runCatching null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } else {
            val file = File(path)
            if (!file.isFile || file.length() > MAX_BYTES) null else file.readBytes()
        }
    }.getOrNull()

    fun extensionForPath(path: String): String? =
        path.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
            .takeIf { it.isNotBlank() && it in SUPPORTED }
            ?.let { if (it == "jpeg") "jpg" else it }

    internal fun extensionFor(mimeType: String?, displayName: String?): String? {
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
        return extension?.takeIf { it in SUPPORTED }?.let { if (it == "jpeg") "jpg" else it }
    }
}
