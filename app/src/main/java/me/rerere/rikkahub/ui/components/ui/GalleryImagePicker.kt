package me.rerere.rikkahub.ui.components.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * 图片入口统一走系统相册：新系统使用照片选择器，旧系统退回到 ACTION_PICK 的图库列表。
 * 不使用 OpenDocument / GetContent，避免把文件管理器、下载目录或任意文件当图片来选。
 */
@Composable
fun rememberGalleryImagePicker(onResult: (Uri?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latestOnResult by rememberUpdatedState(onResult)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri -> latestOnResult(uri) }
    val legacyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        latestOnResult(if (result.resultCode == Activity.RESULT_OK) result.data?.data else null)
    }
    val canUsePhotoPicker = remember(context) {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ||
            ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
    }
    return remember(photoPicker, legacyPicker, canUsePhotoPicker) {
        {
            if (canUsePhotoPicker) {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            } else {
                val intent = Intent(
                    Intent.ACTION_PICK,
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                ).setType("image/*")
                legacyPicker.launch(intent)
            }
        }
    }
}
