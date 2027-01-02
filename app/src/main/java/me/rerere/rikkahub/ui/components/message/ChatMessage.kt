package me.rerere.rikkahub.ui.components.message

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.core.net.toUri
import kotlinx.coroutines.delay
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toJavaLocalDateTime
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.File02
import me.rerere.hugeicons.stroke.MusicNote03
import me.rerere.hugeicons.stroke.Video01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.normalizedReplyBubbleSpacing
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.AssistantAffectScope
import me.rerere.rikkahub.data.model.MessageNode
import me.rerere.rikkahub.data.model.replaceRegexes
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock
import me.rerere.rikkahub.ui.components.richtext.ZoomableAsyncImage
import me.rerere.rikkahub.ui.components.richtext.buildMarkdownPreviewHtml
import me.rerere.rikkahub.ui.components.webview.WebViewContentCache
import me.rerere.rikkahub.utils.toMessageTimeString
import me.rerere.rikkahub.ui.components.ui.ChainOfThought
import me.rerere.rikkahub.ui.components.ui.Favicon
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.modifier.shimmer
import me.rerere.rikkahub.ui.context.LocalSettings
import me.rerere.rikkahub.ui.theme.LocalChatFontFamily
import me.rerere.rikkahub.ui.theme.rememberChatFontFamily
import me.rerere.rikkahub.ui.theme.extendColors
import me.rerere.rikkahub.utils.JsonInstant
import me.rerere.rikkahub.utils.BubbleSplit
import me.rerere.rikkahub.utils.StickerContentBlock
import me.rerere.rikkahub.utils.StickerRef
import me.rerere.rikkahub.utils.StickerTags
import me.rerere.rikkahub.utils.TranslationLineSplitter
import me.rerere.rikkahub.utils.openUrl
import me.rerere.rikkahub.utils.urlDecode
import me.rerere.rikkahub.utils.writeClipboardText
import me.rerere.rikkahub.utils.copyMessageToClipboard
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.BorderStroke
import coil3.compose.AsyncImage
import me.rerere.rikkahub.data.model.QuickMessage
import me.rerere.rikkahub.data.model.BubbleSide
import me.rerere.rikkahub.data.model.BubbleStickerConfig
import me.rerere.rikkahub.data.model.effectiveAiBorderColor
import me.rerere.rikkahub.data.model.effectiveAiSticker
import me.rerere.rikkahub.data.model.effectiveUserBorderColor
import me.rerere.rikkahub.data.model.effectiveUserSticker
import androidx.compose.ui.layout.ContentScale
import me.rerere.rikkahub.utils.VoiceBlockUtils
import me.rerere.rikkahub.data.voice.VoiceCacheManager
import me.rerere.rikkahub.ui.pages.chat.LocalOfflineChat
import me.rerere.rikkahub.ui.theme.OfflineRosePalette

/**
 * 把长按菜单放在被长按气泡的上方或下方（按气泡在屏幕中的位置选择），并保证不超出窗口边界。
 * [bubbleRect] 是气泡在窗口坐标系里的矩形。
 */
private class BubbleActionsMenuPositionProvider(
    private val bubbleRect: Rect,
    private val gapPx: Int,
    private val marginPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val margin = marginPx.coerceAtLeast(0)
        val maxX = (windowSize.width - popupContentSize.width - margin).coerceAtLeast(margin)
        val x = ((bubbleRect.left + bubbleRect.right) / 2f - popupContentSize.width / 2f)
            .roundToInt()
            .coerceIn(margin, maxX)

        val maxY = (windowSize.height - popupContentSize.height - margin).coerceAtLeast(margin)
        val spaceAbove = bubbleRect.top - gapPx - margin
        val spaceBelow = windowSize.height - bubbleRect.bottom - gapPx - margin
        val preferAbove = (bubbleRect.top + bubbleRect.bottom) / 2f > windowSize.height / 2f
        val fitsAbove = spaceAbove >= popupContentSize.height
        val fitsBelow = spaceBelow >= popupContentSize.height
        val placeAbove = when {
            preferAbove && fitsAbove -> true
            !preferAbove && fitsBelow -> false
            fitsAbove -> true
            fitsBelow -> false
            else -> spaceAbove > spaceBelow
        }
        val idealY = if (placeAbove) {
            bubbleRect.top.roundToInt() - gapPx - popupContentSize.height
        } else {
            bubbleRect.bottom.roundToInt() + gapPx
        }
        return IntOffset(x, idealY.coerceIn(margin, maxY))
    }
}

@Composable
fun ChatMessage(
    node: MessageNode,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    model: Model? = null,
    assistant: Assistant? = null,
    lastMessage: Boolean = false,
    onFork: () -> Unit,
    onRegenerate: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onUpdate: (MessageNode) -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onTranslate: ((UIMessage, Locale) -> Unit)? = null,
    onClearTranslation: (UIMessage) -> Unit = {},
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    readOnly: Boolean = false,
) {
    val message = node.messages[node.selectIndex]
    val settings = LocalSettings.current.displaySetting
    val offlineChat = LocalOfflineChat.current
    val chatFontFamily = LocalChatFontFamily.current ?: rememberChatFontFamily(settings)
    val textStyle = LocalTextStyle.current.copy(
        fontSize = LocalTextStyle.current.fontSize * settings.fontSizeRatio,
        lineHeight = LocalTextStyle.current.lineHeight * settings.fontSizeRatio,
        fontFamily = chatFontFamily
    )
    var showActionsSheet by remember { mutableStateOf(false) }
    var showSelectCopySheet by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }
    var bubbleBounce by remember { mutableStateOf<BubbleBounce?>(null) }
    var bounceNonce by remember { mutableIntStateOf(0) }
    val bubbleBounds = remember { mutableMapOf<Int, Rect>() }
    val bubbleContents = remember { mutableMapOf<Int, String>() }
    var pressedBubbleText by remember { mutableStateOf<String?>(null) }
    var menuAnchor by remember { mutableStateOf<Rect?>(null) }
    var chatCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val navController = LocalNavController.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val showActions = if (lastMessage) {
        !loading
    } else {
        message.parts.isEmptyUIMessage().not()
    }

    // 把操作菜单锚定到被长按的气泡附近：靠上时弹在气泡下方，靠下时弹在上方
    fun openMessageActions(bubbleKey: Int?, pressOffset: Offset?) {
        val coordinates = chatCoordinates
        val bounds = bubbleKey?.let { bubbleBounds[it] }
        menuAnchor = if (bounds != null && coordinates != null) {
            // bubbleBounds 存的是 root 坐标，而 Popup 的位置用窗口坐标。
            val rootOrigin = coordinates.positionInRoot()
            val windowOrigin = coordinates.positionInWindow()
            bounds.translate(
                windowOrigin.x - rootOrigin.x,
                windowOrigin.y - rootOrigin.y,
            )
        } else if (pressOffset != null && coordinates != null) {
            val point = coordinates.localToWindow(pressOffset)
            Rect(point.x, point.y, point.x, point.y)
        } else if (pressOffset != null) {
            Rect(pressOffset.x, pressOffset.y, pressOffset.x, pressOffset.y)
        } else {
            Rect(24f, 160f, 24f, 160f)
        }
        pressedBubbleText = bubbleKey?.let { bubbleContents[it] }
        showActionsMenu = true
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { chatCoordinates = it }
            .pointerInput(message, readOnly) {
                detectTapGestures(onLongPress = { pressOffset ->
                    if (!readOnly) {
                        // 长按落在哪个气泡上，就只让那一个气泡回弹
                        val rootPoint = chatCoordinates?.localToRoot(pressOffset)
                        val hitKey = rootPoint?.let { point ->
                            bubbleBounds.entries.lastOrNull { it.value.contains(point) }?.key
                        }
                        openMessageActions(hitKey, pressOffset)
                        if (hitKey != null) {
                            bounceNonce += 1
                            bubbleBounce = BubbleBounce(hitKey, bounceNonce)
                        }
                    }
                })
            }
    ) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.role == MessageRole.USER) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (!message.parts.isEmptyUIMessage()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                ChatMessageAssistantAvatar(
                    message = message,
                    model = model,
                    assistant = assistant,
                    loading = loading,
                    modifier = Modifier.weight(1f)
                )
                ChatMessageUserAvatar(
                    message = message,
                    avatar = settings.userAvatar,
                    nickname = settings.userNickname,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        ProvideTextStyle(textStyle) {
            MessagePartsBlock(
                assistant = assistant,
                role = message.role,
                parts = message.parts,
                annotations = message.annotations,
                loading = loading,
                model = model,
                lastMessage = lastMessage,
                messageCreatedAtMs = message.createdAt
                    .toInstant(TimeZone.currentSystemDefault())
                    .toEpochMilliseconds(),
                // 翻译分离模式：译文跟随气泡一起渲染（微信语音转文字那种「原文+译文」排版）
                translationText = message.translation,
                onToolApproval = if (readOnly) null else onToolApproval,
                onToolAnswer = if (readOnly) null else onToolAnswer,
                onUserMessageClick = if (message.role == MessageRole.USER && !readOnly) onEdit else null,
                onLongPressMessage = if (readOnly) null else ({ bubbleKey ->
                    openMessageActions(bubbleKey, null)
                }),
                bubbleBounce = bubbleBounce,
                onBubbleBoundsChanged = { bubbleKey, bounds -> bubbleBounds[bubbleKey] = bounds },
                onBubbleDisposed = { bubbleKey ->
                    bubbleBounds.remove(bubbleKey)
                    bubbleContents.remove(bubbleKey)
                },
                onBubbleContentChanged = { bubbleKey, text -> bubbleContents[bubbleKey] = text },
            )


        }

        // 时间：贴在最底下那条气泡的右下角外侧，跟气泡底部平齐
        if (settings.showDateTimeInMessage) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp, start = 6.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(
                    text = message.createdAt.toJavaLocalDateTime().toMessageTimeString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (offlineChat) {
                        OfflineRosePalette.MetaText
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    maxLines = 1,
                )
            }
        }

        EditedFilesList(
            parts = message.parts,
            assistant = assistant,
        )

        ProvideTextStyle(textStyle) {
            ChatMessageNerdLine(message = message)
        }

    }
    val anchor = menuAnchor
    if (anchor != null && !readOnly && showActions && showActionsMenu) {
        val density = LocalDensity.current
        Popup(
            popupPositionProvider = BubbleActionsMenuPositionProvider(
                bubbleRect = anchor,
                gapPx = with(density) { 8.dp.roundToPx() },
                marginPx = with(density) { 12.dp.roundToPx() },
            ),
            onDismissRequest = { showActionsMenu = false },
            properties = PopupProperties(focusable = true),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
            ) {
                Column(modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)) {
                    ChatMessageActionButtons(
                        message = message,
                        onRegenerate = onRegenerate,
                        node = node,
                        onUpdate = onUpdate,
                        onEdit = onEdit,
                        onOpenActionSheet = {
                            showActionsMenu = false
                            showActionsSheet = true
                        },
                        isFavorite = isFavorite,
                        onToggleFavorite = onToggleFavorite,
                        onCopyBubble = {
                            val bubbleText = pressedBubbleText
                            if (!bubbleText.isNullOrEmpty()) {
                                context.writeClipboardText(bubbleText)
                            } else {
                                context.copyMessageToClipboard(message)
                            }
                        },
                    )
                }
            }
        }
    }
    }
    if (showActionsSheet) {
        ChatMessageActionsSheet(
            message = message,
            onEdit = onEdit,
            onDelete = onDelete,
            onShare = onShare,
            onFork = onFork,
            model = model,
            onSelectAndCopy = {
                showSelectCopySheet = true
            },
            isFavorite = isFavorite,
            onToggleFavorite = onToggleFavorite,
            onWebViewPreview = {
                val textContent = message.parts
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString("\n\n") { it.text }
                    .trim()
                if (textContent.isNotBlank()) {
                    val htmlContent = buildMarkdownPreviewHtml(
                        context = context,
                        markdown = textContent,
                        colorScheme = colorScheme
                    )
                    val contentId = WebViewContentCache.store(context.cacheDir, htmlContent)
                    navController.navigate(Screen.WebView(contentId = contentId))
                }
            },
            onDismissRequest = {
                showActionsSheet = false
            }
        )
    }

    if (showSelectCopySheet) {
        ChatMessageCopySheet(
            message = message,
            onDismissRequest = {
                showSelectCopySheet = false
            }
        )
    }
}

@OptIn(FlowPreview::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MessagePartsBlock(
    assistant: Assistant?,
    role: MessageRole,
    model: Model?,
    parts: List<UIMessagePart>,
    annotations: List<UIMessageAnnotation>,
    loading: Boolean,
    lastMessage: Boolean = false,
    messageCreatedAtMs: Long = 0L,
    translationText: String? = null,
    onToolApproval: ((toolCallId: String, approved: Boolean, reason: String) -> Unit)? = null,
    onToolAnswer: ((toolCallId: String, answer: String) -> Unit)? = null,
    onUserMessageClick: (() -> Unit)? = null,
    onLongPressMessage: ((Int?) -> Unit)? = null,
    bubbleBounce: BubbleBounce? = null,
    onBubbleBoundsChanged: (Int, Rect) -> Unit = { _, _ -> },
    onBubbleDisposed: (Int) -> Unit = {},
    onBubbleContentChanged: (Int, String) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val offlineChat = LocalOfflineChat.current
    val contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)

    // 消息输出HapticFeedback
    val hapticFeedback = LocalHapticFeedback.current
    val settings = LocalSettings.current
    val partsState by rememberUpdatedState(parts)

    val handleClickCitation: (String) -> Unit = remember {
        handler@{ citationId ->
            partsState.forEach { part ->
                if (part is UIMessagePart.Tool && part.toolName == "search_web" && part.isExecuted) {
                    val outputText = part.output.filterIsInstance<UIMessagePart.Text>().joinToString("\n") { it.text }
                    val items =
                        runCatching { JsonInstant.parseToJsonElement(outputText).jsonObject["items"]?.jsonArray }.getOrNull()
                            ?: return@forEach
                    items.forEach { item ->
                        val id = item.jsonObject["id"]?.jsonPrimitive?.content ?: return@forEach
                        val url = item.jsonObject["url"]?.jsonPrimitive?.content ?: return@forEach
                        if (citationId == id) {
                            context.openUrl(url)
                            return@handler
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(settings.displaySetting) {
        snapshotFlow { partsState }
            .debounce(50.milliseconds)
            .collect { parts ->
                if (parts.isNotEmpty() && loading && settings.displaySetting.enableMessageGenerationHapticEffect) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                }
            }
    }

    // Render parts in original order (group thinking/tool as chain-of-thought)
    val groupedParts = remember(parts) { parts.groupMessageParts() }
    groupedParts.fastForEach { block ->
        when (block) {
            is MessagePartBlock.ThinkingBlock -> {
                if (block.steps.isNotEmpty()) {
                    val isReasoningOnlyBlock = block.steps.fastAll { it is ThinkingStep.ReasoningStep }
                    ChainOfThought(
                        modifier = Modifier.animateContentSize(),
                        steps = block.steps,
                        collapsedAdaptiveWidth = isReasoningOnlyBlock,
                        cardColors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = settings.displaySetting.bubbleOpacity),
                        ),
                    ) { step ->
                        when (step) {
                            is ThinkingStep.ReasoningStep -> {
                                key(step.reasoning.createdAt) {
                                    ChatMessageReasoningStep(
                                        reasoning = step.reasoning,
                                        model = model,
                                        assistant = assistant,
                                        collapsedAdaptiveWidth = isReasoningOnlyBlock,
                                    )
                                }
                            }

                            is ThinkingStep.ToolStep -> {
                                key(step.tool.toolCallId.ifBlank { step.hashCode().toString() }) {
                                    ChatMessageToolStep(
                                        tool = step.tool,
                                        loading = loading && !step.tool.isExecuted,
                                        onToolApproval = onToolApproval,
                                        onToolAnswer = onToolAnswer,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is MessagePartBlock.ContentBlock -> key(block.index) {
                when (val part = block.part) {
                    is UIMessagePart.Text -> {
                        val bubbleConfig = settings.displaySetting.bubbleColorConfig
                        val hiddenSticker = BubbleStickerConfig.HIDDEN
                        val userSticker = if (offlineChat || !bubbleConfig.enabled) {
                            hiddenSticker
                        } else {
                            bubbleConfig.effectiveUserSticker
                        }
                        val aiSticker = if (offlineChat || !bubbleConfig.enabled) {
                            hiddenSticker
                        } else {
                            bubbleConfig.effectiveAiSticker
                        }
                        val cornerRadius = if (offlineChat) {
                            22.dp
                        } else if (bubbleConfig.enabled) {
                            bubbleConfig.cornerRadius.dp
                        } else {
                            16.dp
                        }
                        val userBubbleShape = RoundedCornerShape(
                            cornerRadius
                        )
                        val aiBubbleShape = RoundedCornerShape(
                            cornerRadius
                        )
                        val userBubbleColor = if (offlineChat) {
                            OfflineRosePalette.UserBubble
                        } else if (bubbleConfig.enabled) {
                            Color(bubbleConfig.userBubbleColor.toInt()).copy(alpha = settings.displaySetting.bubbleOpacity)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = settings.displaySetting.bubbleOpacity)
                        }
                        val aiBubbleColor = if (offlineChat) {
                            OfflineRosePalette.AiBubble
                        } else if (bubbleConfig.enabled) {
                            Color(bubbleConfig.aiBubbleColor.toInt()).copy(alpha = settings.displaySetting.bubbleOpacity)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = settings.displaySetting.bubbleOpacity)
                        }
                        val userTextStyle = if (offlineChat) {
                            LocalTextStyle.current.copy(color = OfflineRosePalette.UserText)
                        } else if (bubbleConfig.enabled) {
                            LocalTextStyle.current.copy(color = Color(bubbleConfig.userTextColor.toInt()))
                        } else {
                            LocalTextStyle.current
                        }
                        val aiTextStyle = if (offlineChat) {
                            LocalTextStyle.current.copy(color = OfflineRosePalette.AiText)
                        } else if (bubbleConfig.enabled) {
                            LocalTextStyle.current.copy(color = Color(bubbleConfig.aiTextColor.toInt()))
                        } else {
                            LocalTextStyle.current
                        }
                        val userBubbleBorder = if (offlineChat) {
                            BorderStroke(1.dp, OfflineRosePalette.UserBorder)
                        } else if (bubbleConfig.enabled && bubbleConfig.effectiveUserBorderColor != 0L) {
                            BorderStroke(1.dp, Color(bubbleConfig.effectiveUserBorderColor.toInt()))
                        } else {
                            null
                        }
                        val aiBubbleBorder = if (offlineChat) {
                            BorderStroke(1.dp, OfflineRosePalette.AiBorder)
                        } else if (bubbleConfig.enabled && bubbleConfig.effectiveAiBorderColor != 0L) {
                            BorderStroke(1.dp, Color(bubbleConfig.effectiveAiBorderColor.toInt()))
                        } else {
                            null
                        }
                        val textContent = @Composable {
                            if (role == MessageRole.USER) {
                                val userBubbleKey = block.index * 1000
                                SideEffect { onBubbleContentChanged(userBubbleKey, part.text) }
                                BubbleJelly(
                                    bubbleKey = userBubbleKey,
                                    bounce = bubbleBounce,
                                    onBoundsChanged = onBubbleBoundsChanged,
                                    onDisposed = onBubbleDisposed,
                                ) {
                                    UserMessageTextBubble(
                                        text = part.text,
                                        assistant = assistant,
                                        quickMessages = settings.quickMessages,
                                        sticker = userSticker,
                                        bubbleShape = userBubbleShape,
                                        bubbleColor = userBubbleColor,
                                        bubbleBorder = userBubbleBorder,
                                        textStyle = userTextStyle,
                                        handleClickCitation = handleClickCitation,
                                        onClick = { onUserMessageClick?.invoke() },
                                        onLongClick = { onLongPressMessage?.invoke(userBubbleKey) },
                                    )
                                }
                            } else {
                                // Extract voice block if present and enabled
                                val voiceContent = if (settings.enableVoiceBlock) VoiceBlockUtils.extractVoiceContent(part.text) else null
                                val textAfterVoiceStrip = if (voiceContent != null) VoiceBlockUtils.stripVoiceBlock(part.text) else part.text
                                // Strip time_reminder tags from display
                                val textCleanRaw = stripTimeReminder(textAfterVoiceStrip)
                                // 老消息兜底：只对开启了「译文分离」的助手做行级拆解，
                                // 避免把正常日/中交替的聊天记录误拆。
                                val splitFromBody = remember(textCleanRaw, assistant?.enableTranslationSplit) {
                                    if (assistant?.enableTranslationSplit == true) {
                                        TranslationLineSplitter.split(textCleanRaw)
                                    } else {
                                        null
                                    }
                                }
                                val textClean = splitFromBody?.original ?: textCleanRaw
                                val effectiveTranslation = when {
                                    splitFromBody == null -> translationText
                                    translationText.isNullOrBlank() -> splitFromBody.translation
                                    else -> "${splitFromBody.translation}\n$translationText"
                                }
                                val resolvedTextColor = if (aiTextStyle.color != Color.Unspecified) {
                                    aiTextStyle.color
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                                val translationColor = if (offlineChat) {
                                    OfflineRosePalette.TranslationText
                                } else {
                                    resolvedTextColor.copy(alpha = 0.78f)
                                }
                                val canSplit = settings.displaySetting.replyBubbleSplitEnabled &&
                                    BubbleSplit.isEligible(
                                        messageCreatedAtMs = messageCreatedAtMs,
                                        enabledSinceMs = settings.displaySetting.replyBubbleSplitSinceMs,
                                    )
                                val bubbleSegments = remember(textClean, effectiveTranslation, canSplit) {
                                    if (canSplit) {
                                        BubbleSplit.splitWithTranslation(textClean, effectiveTranslation)
                                    } else {
                                        listOf(
                                            BubbleSplit.Segment(
                                                original = textClean,
                                                translation = effectiveTranslation?.takeIf { it.isNotBlank() },
                                            )
                                        )
                                    }
                                }
                                // 流式生成中、或刚刚到达的消息才逐个「跳出来」；往上翻旧消息不重播
                                val popAnimate = loading || (
                                    messageCreatedAtMs > 0L &&
                                        System.currentTimeMillis() - messageCreatedAtMs < 8_000L
                                    )

                                // 每个分条气泡各自渲染、各自回弹；语音块排在它们下面
                                val replyBubbleSpacing = settings.displaySetting.normalizedReplyBubbleSpacing()
                                val narrationSegments = remember(bubbleSegments, offlineChat) {
                                    bubbleSegments.map { offlineChat && BubbleSplit.isNarrationSegment(it) }
                                }
                                Column {
                                    bubbleSegments.forEachIndexed { segmentIndex, segment ->
                                        if (segmentIndex > 0) {
                                            val narrationNearby = offlineChat && (
                                                narrationSegments[segmentIndex] ||
                                                    narrationSegments[segmentIndex - 1]
                                                )
                                            val gap = if (narrationNearby) {
                                                (replyBubbleSpacing * 0.5f).coerceAtLeast(2f)
                                            } else {
                                                replyBubbleSpacing.toFloat()
                                            }
                                            Spacer(modifier = Modifier.height(gap.dp))
                                        }
                                        val bubbleKey = block.index * 1000 + segmentIndex
                                        val bubbleCopyText = if (segment.translation.isNullOrBlank()) {
                                            segment.original
                                        } else {
                                            segment.original + "\n\n" + segment.translation
                                        }
                                        SideEffect { onBubbleContentChanged(bubbleKey, bubbleCopyText) }
                                        BubblePopIn(
                                            index = segmentIndex,
                                            animate = popAnimate,
                                        ) {
                                            BubbleJelly(
                                                bubbleKey = bubbleKey,
                                                bounce = bubbleBounce,
                                                onBoundsChanged = onBubbleBoundsChanged,
                                                onDisposed = onBubbleDisposed,
                                            ) {
                                                RenderAiTextSegment(
                                                    text = segment.original,
                                                    bubbleShape = aiBubbleShape,
                                                    bubbleColor = aiBubbleColor,
                                                    bubbleBorder = aiBubbleBorder,
                                                    textStyle = aiTextStyle,
                                                    sticker = aiSticker,
                                                    assistant = assistant,
                                                    quickMessages = settings.quickMessages,
                                                    handleClickCitation = handleClickCitation,
                                                    translation = segment.translation,
                                                    dividerColor = if (offlineChat) {
                                                        OfflineRosePalette.BubbleDivider
                                                    } else {
                                                        Color.Unspecified
                                                    },
                                                    translationColor = translationColor,
                                                    loading = loading,
                                                    narration = narrationSegments[segmentIndex],
                                                )
                                            }
                                        }
                                    }

                                    // Render voice bubble below the main bubble if voice block exists
                                    if (voiceContent != null) {
                                        Spacer(modifier = Modifier.height(replyBubbleSpacing.dp))
                                        val voiceCacheManager = remember { VoiceCacheManager(context) }
                                        // Use same color as AI bubble but with bubbleOpacity for background
                                        val voiceBubbleColor = aiBubbleColor
                                        val voiceTextColor = if (offlineChat) {
                                            OfflineRosePalette.AiText
                                        } else if (bubbleConfig.enabled) {
                                            Color(bubbleConfig.aiTextColor.toInt())
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                        VoiceBubble(
                                            voiceText = voiceContent,
                                            voiceCacheManager = voiceCacheManager,
                                            bubbleShape = aiBubbleShape,
                                            bubbleColor = voiceBubbleColor,
                                            bubbleBorder = aiBubbleBorder,
                                            textColor = voiceTextColor,
                                            textStyle = aiTextStyle,
                                            sticker = aiSticker,
                                        )
                                    }
                                } // end Column wrapper for voice block ordering
                            }
                        }

                        // 长按不再选中文本（长按=直接弹操作栏），复制走操作栏的「复制」；
                        // 也因此不需要 SelectionContainer（它还会和长按手势抢事件）。
                        textContent()
                    }

                    is UIMessagePart.Video -> {
                        Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                intent.data = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    part.url.toUri().toFile()
                                )
                                val chooserIndent = Intent.createChooser(intent, null)
                                context.startActivity(chooserIndent)
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                                Icon(HugeIcons.Video01, null)
                            }
                        }
                    }

                    is UIMessagePart.Audio -> {
                        Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                intent.data = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    part.url.toUri().toFile()
                                )
                                val chooserIndent = Intent.createChooser(intent, null)
                                context.startActivity(chooserIndent)
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = HugeIcons.MusicNote03,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    is UIMessagePart.Image -> {
                        val isImageLoading =
                            part.url.isBlank() || part.url.matches(Regex("^data:image/[^;]*;base64,\\s*$"))
                        if (isImageLoading) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .shimmer(isLoading = true)
                            )
                        } else {
                            ZoomableAsyncImage(
                                model = part.url,
                                contentDescription = null,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .height(72.dp)
                            )
                        }
                    }

                    is UIMessagePart.Document -> {
                        Surface(
                            tonalElevation = 2.dp,
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW)
                                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                intent.data = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    part.url.toUri().toFile()
                                )
                                val chooserIndent = Intent.createChooser(intent, null)
                                context.startActivity(chooserIndent)
                            },
                            modifier = Modifier,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            ProvideTextStyle(MaterialTheme.typography.labelSmall) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    when (part.mime) {
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> {
                                            Icon(
                                                painter = painterResource(R.drawable.docx),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        "application/pdf" -> {
                                            Icon(
                                                painter = painterResource(R.drawable.pdf),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        else -> {
                                            Icon(
                                                imageVector = HugeIcons.File02,
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = part.fileName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 200.dp)
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        // Skip unknown part types (e.g., deprecated ToolCall, ToolResult, Search)
                    }
                }
            }
        }
    }

    // Annotations (always rendered at the end)
    if (annotations.isNotEmpty()) {
        Column(
            modifier = Modifier.animateContentSize(),
        ) {
            var expand by remember { mutableStateOf(false) }
            if (expand) {
                ProvideTextStyle(
                    MaterialTheme.typography.labelMedium.copy(
                        color = MaterialTheme.extendColors.gray8.copy(alpha = 0.65f)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .drawWithContent {
                                drawContent()
                                drawRoundRect(
                                    color = contentColor.copy(alpha = 0.2f),
                                    size = Size(width = 10f, height = size.height),
                                )
                            }
                            .padding(start = 16.dp)
                            .padding(4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        annotations.fastForEachIndexed { index, annotation ->
                            when (annotation) {
                                is UIMessageAnnotation.UrlCitation -> {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Favicon(annotation.url, modifier = Modifier.size(20.dp))
                                        Text(
                                            text = buildAnnotatedString {
                                                append("${index + 1}. ")
                                                withLink(LinkAnnotation.Url(annotation.url)) {
                                                    append(annotation.title.urlDecode())
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(
                onClick = {
                    expand = !expand
                }
            ) {
                Text(stringResource(R.string.citations_count, annotations.size))
            }
        }
    }
}

/**
 * 渲染 AI 文本内容。
 *
 * 一个气泡内按原始顺序渲染文本块/表情包块（一条回复可能被 BubbleSplit 分成多个气泡，每个气泡各自调用它）：
 * - 文本块用 MarkdownBlock，连续表情包合成一个横排，位置保持在标签原本出现的位置
 * - 译文固定放在同一气泡内部最下方：原文/表情 → 分隔线 → 译文（小一号、浅一点）
 */
@Composable
internal fun RenderAiTextSegment(
    text: String,
    sticker: BubbleStickerConfig,
    bubbleShape: Shape,
    bubbleColor: Color,
    bubbleBorder: BorderStroke?,
    textStyle: TextStyle,
    assistant: Assistant?,
    quickMessages: List<QuickMessage>,
    handleClickCitation: (String) -> Unit,
    translation: String? = null,
    dividerColor: Color = Color.Unspecified,
    translationColor: Color = Color.Unspecified,
    loading: Boolean = false,
    narration: Boolean = false,
) {
    val displayText = remember(text, loading) {
        if (loading) StickerTags.stripIncompleteTail(text) else text
    }
    val blocks = remember(displayText) { StickerTags.blocks(displayText) }
    if (blocks.isEmpty()) return

    val resolvedTranslationColor = if (translationColor != Color.Unspecified) {
        translationColor
    } else if (textStyle.color != Color.Unspecified) {
        textStyle.color.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
    }
    val resolvedDividerColor = if (dividerColor != Color.Unspecified) {
        dividerColor
    } else {
        resolvedTranslationColor.copy(alpha = resolvedTranslationColor.alpha * 0.35f)
    }
    val segmentTextStyle = if (narration) {
        textStyle.copy(
            color = OfflineRosePalette.NarrationText,
            fontSize = textStyle.fontSize * 0.92f,
        )
    } else {
        textStyle
    }

    var translationDividerY by remember { mutableStateOf<Float?>(null) }
    val content: @Composable () -> Unit = {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            // 分隔线画在 Column 自己身上：宽度跟着内容走，不再用 fillMaxWidth 把短气泡撑满。
            modifier = Modifier.drawBehind {
                if (!translation.isNullOrBlank()) {
                    val lineY = translationDividerY ?: return@drawBehind
                    drawLine(
                        color = resolvedDividerColor,
                        start = Offset(0f, lineY + 3.5.dp.toPx()),
                        end = Offset(size.width, lineY + 3.5.dp.toPx()),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
        ) {
            blocks.forEach { block ->
                when (block) {
                    is StickerContentBlock.Text -> MarkdownBlock(
                        content = block.text.replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.ASSISTANT,
                            visual = true,
                        ),
                        style = segmentTextStyle,
                        onClickCitation = handleClickCitation,
                    )

                    is StickerContentBlock.Stickers -> StickerRunRow(
                        refs = block.refs,
                        quickMessages = quickMessages,
                        imageSize = 100.dp,
                    )
                }
            }
            if (!translation.isNullOrBlank()) {
                AiTranslationContent(
                    translation = translation,
                    textStyle = textStyle,
                    translationColor = resolvedTranslationColor,
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        translationDividerY = coordinates.positionInParent().y
                    },
                )
            }
        }
    }
    if (narration) {
        // 线下旁白：只留一层轻底，不用竖线或对话气泡的边框，和正式对白区分开。
        Box(
            modifier = Modifier
                .animateContentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(OfflineRosePalette.NarrationFill)
                .padding(horizontal = 11.dp, vertical = 7.dp),
        ) {
            content()
        }
    } else {
        BubbleStickerFrame(
            sticker = sticker,
            side = BubbleSide.AI,
        ) {
            Surface(
                modifier = Modifier.animateContentSize(),
                shape = bubbleShape,
                color = bubbleColor,
                border = bubbleBorder,
            ) {
                Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    content()
                }
            }
        }
    }
}

/**
 * 用户侧文本气泡（文本块 + 表情包）。
 *
 * 从聊天消息里单独抽出，气泡工坊预览复用同一套渲染，保证预览与真实聊天一致。
 */
@Composable
internal fun UserMessageTextBubble(
    text: String,
    assistant: Assistant?,
    quickMessages: List<QuickMessage>,
    sticker: BubbleStickerConfig,
    bubbleShape: Shape,
    bubbleColor: Color,
    bubbleBorder: BorderStroke?,
    textStyle: TextStyle,
    handleClickCitation: (String) -> Unit,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
) {
    val blocks = remember(text) { StickerTags.blocks(text) }
    BubbleStickerFrame(
        sticker = sticker,
        side = BubbleSide.USER,
    ) {
        Surface(
            modifier = Modifier
                .animateContentSize()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
            shape = bubbleShape,
            color = bubbleColor,
            border = bubbleBorder,
        ) {
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                blocks.forEach { block ->
                    when (block) {
                        is StickerContentBlock.Text -> MarkdownBlock(
                            content = block.text.replaceRegexes(
                                assistant = assistant,
                                scope = AssistantAffectScope.USER,
                                visual = true,
                            ),
                            style = textStyle,
                            onClickCitation = handleClickCitation,
                        )

                        is StickerContentBlock.Stickers -> StickerRunRow(
                            refs = block.refs,
                            quickMessages = quickMessages,
                            imageSize = 100.dp,
                        )
                    }
                }
            }
        }
    }
}

/** 气泡内的译文（原文在上，译文在下）；分隔线由外层 Column 按实际内容宽度绘制。 */
@Composable
private fun AiTranslationContent(
    translation: String,
    textStyle: TextStyle,
    translationColor: Color,
    modifier: Modifier = Modifier,
) {
    // 外层 Column 会在原文和译文之间留 4dp，再在分隔线上下各留约 7dp，保持原来的呼吸感。
    Box(modifier = modifier.padding(top = 11.dp)) {
        MarkdownBlock(
            content = translation,
            // 译文字号 0.9em、不透明度 0.78，比原文小一号浅一点
            style = textStyle.copy(
                fontSize = textStyle.fontSize * 0.9f,
                color = translationColor,
            ),
            onClickCitation = {},
        )
    }
}

// ==================== Inline Sticker Rendering ====================

private val timeReminderPattern = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")

/**
 * Strip <time_reminder>...</time_reminder> tags from display text.
 */
private fun stripTimeReminder(text: String): String {
    return timeReminderPattern.replace(text, "").trim()
}

/**
 * 根据表情包引用查找对应的图片来源：
 * 1. 优先查找快捷消息里的 localImagePath
 * 2. 其次使用标签里的自定义 URL（【表情包:名字|URL】）
 * 3. 其次匹配快捷消息配置的自定义 URL
 * 4. 最后回退到 GitHub stickers 仓库的 URL
 */
private fun resolveStickerImageModel(ref: StickerRef, quickMessages: List<QuickMessage>): Any? {
    val matchedQuickMessage = quickMessages.firstOrNull { qm ->
        qm.title.trim() == ref.id.trim() || StickerTags.allRefs(qm.content).any { it.id == ref.id }
    } ?: quickMessages.firstOrNull { qm -> qm.content.contains(ref.id) }
    if (matchedQuickMessage?.localImagePath != null) {
        return java.io.File(matchedQuickMessage.localImagePath)
    }
    if (!ref.customUrl.isNullOrBlank()) {
        return ref.customUrl
    }
    val customUrlFromQuickMessage = matchedQuickMessage?.let { StickerTags.firstRef(it.content)?.customUrl }
    if (!customUrlFromQuickMessage.isNullOrBlank()) {
        return customUrlFromQuickMessage
    }
    val encoded = java.net.URLEncoder.encode(ref.id, "UTF-8").replace("+", "%20")
    return "https://raw.githubusercontent.com/K0UN1NMASC0/stickers/main/$encoded.png"
}

/**
 * 表情包内联渲染组件（纯表情包消息用）。
 * 返回true表示成功渲染为图片。
 */
@Composable
fun StickerInlineContent(
    text: String,
    quickMessages: List<QuickMessage>,
    modifier: Modifier = Modifier,
    imageSize: androidx.compose.ui.unit.Dp = 100.dp,
): Boolean {
    if (!StickerTags.isPureSticker(text)) return false
    val refs = StickerTags.allRefs(text)
    if (refs.isEmpty()) return false
    StickerRunRow(
        refs = refs,
        quickMessages = quickMessages,
        imageSize = imageSize,
        modifier = modifier,
    )
    return true
}

/** 连续表情包的横排渲染，供纯表情消息与混合内容共用。 */
@Composable
private fun StickerRunRow(
    refs: List<StickerRef>,
    quickMessages: List<QuickMessage>,
    imageSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    if (refs.isEmpty()) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        refs.forEach { ref ->
            StickerAppendedImage(
                stickerRef = ref,
                quickMessages = quickMessages,
                imageSize = imageSize,
            )
        }
    }
}

/** 单张表情包图片渲染（纯表情与混合内容共用，只由调用方决定尺寸）。 */
@Composable
private fun StickerAppendedImage(
    stickerRef: StickerRef,
    quickMessages: List<QuickMessage>,
    modifier: Modifier = Modifier,
    imageSize: androidx.compose.ui.unit.Dp = 100.dp,
) {
    val imageModel = resolveStickerImageModel(stickerRef, quickMessages)
    var useFallbackGif by remember(stickerRef) { mutableStateOf(false) }
    val finalModel = if (useFallbackGif && imageModel is String) {
        imageModel.replace(".png", ".gif")
    } else {
        imageModel
    }

    AsyncImage(
        model = finalModel,
        contentDescription = stickerRef.id,
        modifier = modifier
            .size(imageSize)
            .clip(RoundedCornerShape(12.dp)),
        contentScale = ContentScale.Fit,
        onError = {
            if (!useFallbackGif && imageModel is String) {
                useFallbackGif = true
            }
        },
    )
}
