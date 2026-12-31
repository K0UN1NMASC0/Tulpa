package me.rerere.rikkahub.ui.components.message

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Download01
import me.rerere.rikkahub.data.model.BubbleSide
import me.rerere.rikkahub.data.model.BubbleStickerConfig
import me.rerere.rikkahub.data.voice.VoiceCacheManager
import me.rerere.rikkahub.data.voice.VoiceFilePlayer
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.pages.chat.LocalOfflineChat
import me.rerere.rikkahub.ui.theme.OfflineRosePalette
import me.rerere.rikkahub.utils.VoiceBlockUtils
import me.rerere.tts.provider.TTSManager
import org.koin.compose.koinInject
import java.util.Locale
import kotlin.math.roundToInt

/** 语音条的静态波形：高度错落，播放时才轻微律动。 */
private val VoiceWaveBars = listOf(7f, 11f, 17f, 9f, 15f, 12f, 18f, 8f, 14f, 10f, 16f, 7f)

/**
 * A voice playback bubble rendered below the main chat bubble.
 * Uses the same bubble shape/color/border/sticker as the AI chat bubble.
 *
 * 排版仿微信/QQ：上半区是播放键 + 波形 + 时长 + 收藏/保存，分隔线下是台词文本。
 */
@Composable
fun VoiceBubble(
    voiceText: String,
    voiceCacheManager: VoiceCacheManager,
    modifier: Modifier = Modifier,
    bubbleShape: RoundedCornerShape = RoundedCornerShape(16.dp),
    bubbleColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    bubbleBorder: BorderStroke? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodySmall,
    sticker: BubbleStickerConfig = BubbleStickerConfig.HIDDEN,
) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val offlineChat = LocalOfflineChat.current
    val ttsManager = koinInject<TTSManager>()
    val scope = rememberCoroutineScope()

    val hash = remember(voiceText) { VoiceBlockUtils.contentHash(voiceText) }
    var isPlaying by remember(hash) { mutableStateOf(false) }
    var isLoading by remember(hash) { mutableStateOf(false) }
    var isFavorite by remember(hash) { mutableStateOf(voiceCacheManager.isFavorite(voiceText)) }

    // Strip audio tags for display, keep them for TTS synthesis
    val displayText = remember(voiceText) {
        voiceText
            .replace(Regex("""\[.*?]"""), "")
            .replace("\n", " ")
            .trim()
            .ifEmpty { voiceText.trim() }
    }

    // 语音缓存没有时长字段：按台词字符数估一个稳定的展示时长（不参与实际播放）。
    val durationText = remember(displayText) {
        val spokenChars = displayText.count { !it.isWhitespace() }
        val seconds = (spokenChars / 4.2f).roundToInt().coerceIn(2, 599)
        String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    }

    val handlePlay = {
        if (isLoading) {
            // Do nothing while synthesizing
        } else if (isPlaying) {
            VoiceFilePlayer.stop()
            isPlaying = false
        } else {
            scope.launch {
                isLoading = true
                try {
                    val audioFile = voiceCacheManager.getOrSynthesizeAudio(
                        voiceText = voiceText,
                        settings = settings,
                        ttsManager = ttsManager,
                    )
                    isLoading = false
                    VoiceFilePlayer.playOrStop(context, hash, audioFile) { playingHash, playing ->
                        isPlaying = (playingHash == hash && playing)
                    }
                } catch (e: Exception) {
                    isLoading = false
                    Toast.makeText(
                        context,
                        "语音生成失败: ${e.message ?: "请检查TTS设置"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val playFill = if (offlineChat) OfflineRosePalette.VoiceButtonFill else MaterialTheme.colorScheme.primaryContainer
    val playIcon = if (offlineChat) OfflineRosePalette.VoiceButtonIcon else MaterialTheme.colorScheme.onPrimaryContainer
    val actionColor = if (offlineChat) OfflineRosePalette.VoiceAction else textColor.copy(alpha = 0.78f)
    val favoriteColor = if (offlineChat) OfflineRosePalette.VoiceFavorite else MaterialTheme.colorScheme.primary
    val dividerColor = if (offlineChat) OfflineRosePalette.BubbleDivider else textColor.copy(alpha = 0.27f)
    val lowerTextColor = if (offlineChat) OfflineRosePalette.TranslationText else textColor.copy(alpha = 0.78f)
    val lowerTextStyle = textStyle.copy(
        fontSize = textStyle.fontSize * 0.86f,
        lineHeight = textStyle.fontSize * 0.86f * 1.6f,
        color = lowerTextColor,
    )

    BubbleStickerFrame(
        sticker = sticker,
        side = BubbleSide.AI,
        modifier = modifier.padding(top = 6.dp),
    ) {
        Surface(
            modifier = Modifier
                .clip(bubbleShape)
                .clickable { handlePlay() }
                .animateContentSize(),
            shape = bubbleShape,
            color = bubbleColor,
            border = bubbleBorder,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(playFill)
                            .border(1.dp, playIcon.copy(alpha = 0.22f), CircleShape)
                            .clickable { handlePlay() }
                            .semantics {
                                contentDescription = when {
                                    isLoading -> "正在生成语音"
                                    isPlaying -> "停止语音"
                                    else -> "播放语音"
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = playIcon,
                            )
                        } else {
                            VoicePlayGlyph(
                                isPlaying = isPlaying,
                                color = playIcon,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    VoiceWaveform(
                        active = isPlaying,
                        color = actionColor,
                        modifier = Modifier.weight(1f).height(22.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = durationText,
                        color = textColor.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.width(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        if (voiceCacheManager.getCachedFile(voiceText) == null) {
                                            runCatching {
                                                voiceCacheManager.getOrSynthesizeAudio(voiceText, settings, ttsManager)
                                            }
                                        }
                                        isFavorite = voiceCacheManager.toggleFavorite(voiceText)
                                        Toast.makeText(
                                            context,
                                            if (isFavorite) "已加入语音收藏♡" else "已取消收藏",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .semantics {
                                    contentDescription = if (isFavorite) "已收藏语音，点击取消" else "收藏语音"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            VoiceBookmarkGlyph(
                                filled = isFavorite,
                                color = if (isFavorite) favoriteColor else actionColor,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable {
                                    scope.launch {
                                        val success = voiceCacheManager.saveToDownloads(
                                            voiceText = voiceText,
                                            settings = settings,
                                            ttsManager = ttsManager,
                                        )
                                        Toast.makeText(
                                            context,
                                            if (success) "已保存到 Download/Koun语音" else "保存失败，请先播放或检查TTS配置",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                                .semantics { contentDescription = "保存语音" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = HugeIcons.Download01,
                                contentDescription = null,
                                tint = actionColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                if (displayText.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(dividerColor),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = displayText,
                        style = lowerTextStyle,
                    )
                }
            }
        }
    }
}

/** 圆润的实心播放三角；播放中变为圆角停止方块。 */
@Composable
private fun VoicePlayGlyph(
    isPlaying: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (isPlaying) {
            val side = size.minDimension * 0.60f
            drawRoundRect(
                color = color,
                topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f),
                size = Size(side, side),
                cornerRadius = CornerRadius(side * 0.22f, side * 0.22f),
            )
        } else {
            val triangle = Path().apply {
                moveTo(size.width * 0.30f, size.height * 0.18f)
                lineTo(size.width * 0.80f, size.height * 0.50f)
                lineTo(size.width * 0.30f, size.height * 0.82f)
                close()
            }
            drawPath(triangle, color = color)
            drawPath(
                path = triangle,
                color = color,
                style = Stroke(width = size.minDimension * 0.18f, join = StrokeJoin.Round),
            )
        }
    }
}

/** 半透明胶囊内的细线书签：收藏后实心填充。 */
@Composable
private fun VoiceBookmarkGlyph(
    filled: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val bookmark = Path().apply {
            moveTo(size.width * 0.23f, size.height * 0.10f)
            lineTo(size.width * 0.77f, size.height * 0.10f)
            lineTo(size.width * 0.77f, size.height * 0.91f)
            lineTo(size.width * 0.50f, size.height * 0.72f)
            lineTo(size.width * 0.23f, size.height * 0.91f)
            close()
        }
        if (filled) {
            drawPath(bookmark, color = color)
        } else {
            drawPath(
                path = bookmark,
                color = color,
                style = Stroke(
                    width = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

/** 静态错落的 12 根小圆条，播放时轻微起伏；极窄宽度自动减少条数。 */
@Composable
private fun VoiceWaveform(
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart,
    ) {
        val barCount = ((maxWidth.value + 3f) / 6f).toInt().coerceIn(4, VoiceWaveBars.size)
        val bars = VoiceWaveBars.take(barCount)
        val transition = rememberInfiniteTransition(label = "voice-wave")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            bars.forEachIndexed { index, baseHeight ->
                val factor by transition.animateFloat(
                    initialValue = 0.55f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 360 + (index % 4) * 70),
                        repeatMode = RepeatMode.Reverse,
                    ),
                    label = "voice-wave-$index",
                )
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height((if (active) baseHeight * factor else baseHeight).dp)
                        .clip(RoundedCornerShape(50))
                        .background(color),
                )
            }
        }
    }
}
