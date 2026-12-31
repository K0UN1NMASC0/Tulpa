package me.rerere.rikkahub.ui.pages.chat

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.model.DrawerAppearance
import me.rerere.rikkahub.utils.DrawerAssetImportResult
import me.rerere.rikkahub.utils.DrawerAssetStorage

@Serializable
private data class DrawerAppearanceTransfer(
    val schemaVersion: Int = 1,
    val appearance: DrawerAppearance = DrawerAppearance.DEFAULT,
    /** 旧路径 -> data:image/...;base64,...，只包含卡片背景与贴纸。 */
    val assets: Map<String, String> = emptyMap(),
)

/**
 * 卡片工坊的导入/导出格式。只包含卡片自己的背景与贴纸，不包含用户头像、昵称或任何会话内容。
 */
object DrawerAppearanceTransferCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(context: Context, appearance: DrawerAppearance): String {
        val normalized = appearance.normalized()
        val paths = buildList {
            if (normalized.backgroundImage.isNotBlank()) add(normalized.backgroundImage)
            addAll(normalized.stickers.map { it.imagePath })
            addAll(normalized.darkStickers.map { it.imagePath })
        }.distinct()
        val assets = buildMap {
            paths.forEach { path ->
                val bytes = DrawerAssetStorage.readBytes(context, path) ?: return@forEach
                val extension = DrawerAssetStorage.extensionForPath(path) ?: sniffExtension(bytes) ?: return@forEach
                val mime = when (extension) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    "gif" -> "image/gif"
                    else -> "image/jpeg"
                }
                put(path, "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP))
            }
        }
        return json.encodeToString(DrawerAppearanceTransfer(appearance = normalized, assets = assets))
    }

    suspend fun decode(context: Context, text: String): Result<DrawerAppearance> {
        return try {
            val envelope = json.decodeFromString<DrawerAppearanceTransfer>(text.trim())
            require(envelope.schemaVersion == 1) { "不支持的卡片预设版本" }
            val appearance = envelope.appearance.normalized()
            val paths = buildList {
                if (appearance.backgroundImage.isNotBlank()) add(appearance.backgroundImage)
                addAll(appearance.stickers.map { it.imagePath })
                addAll(appearance.darkStickers.map { it.imagePath })
            }.distinct()
            val remapped = mutableMapOf<String, String>()
            for (path in paths) {
                val data = envelope.assets[path] ?: continue
                val bytesAndExtension = decodeDataUri(data) ?: continue
                val (bytes, extension) = bytesAndExtension
                when (val result = DrawerAssetStorage.importBytes(context, bytes, extension)) {
                    is DrawerAssetImportResult.Success -> remapped[path] = result.imagePath
                    is DrawerAssetImportResult.Failure -> error(result.message)
                }
            }
            val stickers = appearance.stickers.map { sticker ->
                sticker.copy(imagePath = remapped[sticker.imagePath] ?: sticker.imagePath)
            }
            val darkStickers = appearance.darkStickers.map { sticker ->
                sticker.copy(imagePath = remapped[sticker.imagePath] ?: sticker.imagePath)
            }
            val background = appearance.backgroundImage.takeIf { it.isNotBlank() }?.let { path ->
                remapped[path] ?: path
            } ?: ""
            Result.success(
                appearance.copy(
                    backgroundImage = background,
                    stickers = stickers,
                    darkStickers = darkStickers,
                    presetId = DrawerAppearance.CUSTOM_PRESET_ID,
                ).normalized()
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun decodeDataUri(value: String): Pair<ByteArray, String>? {
        if (!value.startsWith("data:")) return null
        val comma = value.indexOf(',').takeIf { it > 0 } ?: return null
        val meta = value.substring(5, comma)
        if (!meta.contains(";base64")) return null
        val mime = meta.substringBefore(';').lowercase()
        val extension = when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "image/jpeg", "image/jpg" -> "jpg"
            else -> return null
        }
        return runCatching { Base64.decode(value.substring(comma + 1), Base64.DEFAULT) to extension }.getOrNull()
    }

    private fun sniffExtension(bytes: ByteArray): String? {
        fun startsWith(vararg values: Int): Boolean =
            bytes.size >= values.size && values.indices.all { (bytes[it].toInt() and 0xFF) == values[it] }
        return when {
            startsWith(0x89, 0x50, 0x4E, 0x47) -> "png"
            startsWith(0xFF, 0xD8, 0xFF) -> "jpg"
            startsWith(0x47, 0x49, 0x46) -> "gif"
            bytes.size >= 12 && String(bytes, 0, 4, Charsets.ISO_8859_1) == "RIFF" &&
                String(bytes, 8, 4, Charsets.ISO_8859_1) == "WEBP" -> "webp"
            else -> null
        }
    }
}
