package me.rerere.rikkahub.ui.components.message

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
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
import me.rerere.rikkahub.utils.openUrl
import me.rerere.rikkahub.utils.urlDecode
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.BorderStroke
import coil3.compose.AsyncImage
import me.rerere.rikkahub.data.model.QuickMessage
import androidx.compose.ui.layout.ContentScale
import me.rerere.rikkahub.utils.VoiceBlockUtils
import me.rerere.rikkahub.utils.BubbleSplit
import me.rerere.rikkahub.data.voice.VoiceCacheManager
import me.rerere.rikkahub.ui.context.LocalSettings
import androidx.compose.material3.HorizontalDivider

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
) {
    val message = node.messages[node.selectIndex]
    val settings = LocalSettings.current.displaySetting
    val chatFontFamily = LocalChatFontFamily.current ?: rememberChatFontFamily(settings)
    val textStyle = LocalTextStyle.current.copy(
        fontSize = LocalTextStyle.current.fontSize * settings.fontSizeRatio,
        lineHeight = LocalTextStyle.current.lineHeight * settings.fontSizeRatio,
        fontFamily = chatFontFamily
    )
    var showActionsSheet by remember { mutableStateOf(false) }
    var showSelectCopySheet by remember { mutableStateOf(false) }
    var showActionsMenu by remember { mutableStateOf(false) }
    // 长按气泡的果冻回弹：先压扁，再弹回并略微过冲
    val jellyScale = remember { Animatable(1f) }
    LaunchedEffect(showActionsMenu) {
        if (showActionsMenu) {
            jellyScale.animateTo(0.97f, tween(durationMillis = 70))
            jellyScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
        }
    }
    val navController = LocalNavController.current
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = jellyScale.value
                scaleY = jellyScale.value
            }
            .pointerInput(message) {
                detectTapGestures(onLongPress = { showActionsMenu = true })
            },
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
                onToolApproval = onToolApproval,
                onToolAnswer = onToolAnswer,
                onUserMessageClick = if (message.role == MessageRole.USER) onEdit else null,
                onLongPressMessage = { showActionsMenu = true },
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1,
                )
            }
        }

        val showActions = if (lastMessage) {
            !loading
        } else {
            message.parts.isEmptyUIMessage().not()
        }

        DropdownMenu(
            expanded = showActions && showActionsMenu,
            onDismissRequest = { showActionsMenu = false },
            shape = RoundedCornerShape(20.dp),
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
                    onTranslate = onTranslate,
                    onClearTranslation = onClearTranslation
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
    onLongPressMessage: (() -> Unit)? = null,
) {
    val context = LocalContext.current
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
                        val userBubbleShape = RoundedCornerShape(
                            if (bubbleConfig.enabled) bubbleConfig.cornerRadius.dp else 16.dp
                        )
                        val aiBubbleShape = RoundedCornerShape(
                            if (bubbleConfig.enabled) bubbleConfig.cornerRadius.dp else 16.dp
                        )
                        val userBubbleColor = if (bubbleConfig.enabled) {
                            Color(bubbleConfig.userBubbleColor.toInt()).copy(alpha = settings.displaySetting.bubbleOpacity)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = settings.displaySetting.bubbleOpacity)
                        }
                        val aiBubbleColor = if (bubbleConfig.enabled) {
                            Color(bubbleConfig.aiBubbleColor.toInt()).copy(alpha = settings.displaySetting.bubbleOpacity)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = settings.displaySetting.bubbleOpacity)
                        }
                        val userTextStyle = if (bubbleConfig.enabled) {
                            LocalTextStyle.current.copy(color = Color(bubbleConfig.userTextColor.toInt()))
                        } else {
                            LocalTextStyle.current
                        }
                        val aiTextStyle = if (bubbleConfig.enabled) {
                            LocalTextStyle.current.copy(color = Color(bubbleConfig.aiTextColor.toInt()))
                        } else {
                            LocalTextStyle.current
                        }
                        val bubbleBorder = if (bubbleConfig.enabled && bubbleConfig.borderColor != 0L) {
                            BorderStroke(1.dp, Color(bubbleConfig.borderColor.toInt()))
                        } else {
                            null
                        }
                        val textContent = @Composable {
                            if (role == MessageRole.USER) {
                                // Check if this is a pure sticker message
                                val isStickerMsg = isPureStickerMessage(part.text)
                                val mixedStickerIds = if (!isStickerMsg) extractAllStickerIds(part.text) else emptyList()
                                if (isStickerMsg) {
                                    Surface(
                                        modifier = Modifier
                                            .animateContentSize()
                                            .combinedClickable(
                                                onClick = { onUserMessageClick?.invoke() },
                                                onLongClick = { onLongPressMessage?.invoke() },
                                            ),
                                        shape = userBubbleShape,
                                        color = userBubbleColor,
                                        border = bubbleBorder,
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            StickerInlineContent(
                                                text = part.text,
                                                quickMessages = settings.quickMessages,
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        modifier = Modifier
                                            .animateContentSize()
                                            .combinedClickable(
                                                onClick = { onUserMessageClick?.invoke() },
                                                onLongClick = { onLongPressMessage?.invoke() },
                                            ),
                                        shape = userBubbleShape,
                                        color = userBubbleColor,
                                        border = bubbleBorder,
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            MarkdownBlock(
                                                content = (if (mixedStickerIds.isNotEmpty()) stripStickerTag(part.text) else part.text).replaceRegexes(
                                                    assistant = assistant,
                                                    scope = AssistantAffectScope.USER,
                                                    visual = true,
                                                ),
                                                style = userTextStyle,
                                                onClickCitation = handleClickCitation
                                            )
                                            if (mixedStickerIds.isNotEmpty()) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    mixedStickerIds.forEach { sid ->
                                                        StickerAppendedImage(
                                                            stickerId = sid,
                                                            quickMessages = settings.quickMessages,
                                                            modifier = Modifier.padding(top = 4.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Extract voice block if present and enabled
                                val voiceContent = if (settings.enableVoiceBlock) VoiceBlockUtils.extractVoiceContent(part.text) else null
                                val textAfterVoiceStrip = if (voiceContent != null) VoiceBlockUtils.stripVoiceBlock(part.text) else part.text
                                // Strip time_reminder tags from display
                                val textCleanRaw = stripTimeReminder(textAfterVoiceStrip)
                                // 展示时也做一次「日文行 + 中文译文行」的拆分：
                                // 已经存在库里的老消息不会再过转换器，不在这里拆就永远没分隔线
                                val inlineSplit = remember(textCleanRaw) { splitInlineTranslation(textCleanRaw) }
                                val textClean = inlineSplit.first
                                val effectiveTranslation = translationText ?: inlineSplit.second

                                // ===== 多气泡分条（仅对开关打开后新生成的消息生效）=====
                                // 生成过程中也分条：否则流式阶段会把【分】分隔符原样显示出来，
                                // 生成结束再从一整条跳成多条，观感是「从半条气泡开始重画」。
                                val splitSetting = settings.displaySetting
                                val canSplit = splitSetting.bubbleSplitEnabled &&
                                    // 翻译分离模式：原文与译文放在同一条气泡里（微信式），不做分条
                                    assistant?.enableTranslationSplit != true &&
                                    // 已提取出译文的消息也不分条，否则译文会被每个分条重复渲染一遍
                                    effectiveTranslation.isNullOrBlank() &&
                                    BubbleSplit.isEligible(messageCreatedAtMs, splitSetting.bubbleSplitSinceMs)
                                val segments = remember(
                                    textClean,
                                    canSplit,
                                    splitSetting.bubbleSplitEnabled,
                                    splitSetting.bubbleSplitSeparator,
                                    assistant?.enableTranslationSplit,
                                    effectiveTranslation,
                                ) {
                                    when {
                                        canSplit ->
                                            BubbleSplit.splitLines(textClean)

                                        // 开关开着但这次不分（如翻译分离模式）：把分隔符从显示里去掉，
                                        // 别让【分】原样留在气泡里
                                        else -> listOf(textClean.replace(BubbleSplit.LEGACY_SEPARATOR, " "))
                                    }
                                }

                                // Wrap in Column so main bubble renders ABOVE voice bubble
                                Column {
                                    // 是否播放「一个一个跳出来」的入场动画：
                                    // 流式生成中、或者这条消息是刚来的（8 秒内）才播，
                                    // 往上翻历史时不播，否则每次滚动页面都在蹦。
                                    val popAnimate = loading || (
                                        messageCreatedAtMs > 0L &&
                                            System.currentTimeMillis() - messageCreatedAtMs < 8_000L
                                        )
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        segments.forEachIndexed { segmentIndex, segment ->
                                            BubblePopIn(
                                                index = segmentIndex,
                                                animate = popAnimate,
                                            ) {
                                                RenderAiTextSegment(
                                                    text = segment,
                                                    showBubble = splitSetting.showAssistantBubble,
                                                    bubbleShape = aiBubbleShape,
                                                    bubbleColor = aiBubbleColor,
                                                    bubbleBorder = bubbleBorder,
                                                    textStyle = aiTextStyle,
                                                    assistant = assistant,
                                                    quickMessages = settings.quickMessages,
                                                    handleClickCitation = handleClickCitation,
                                                    translation = effectiveTranslation,
                                                    separateTranslationBubble = splitSetting.bubbleSplitEnabled,
                                                )
                                            }
                                        }
                                    }

                                // Render voice bubble below the main bubble if voice block exists
                                if (voiceContent != null) {
                                    val voiceCacheManager = remember { VoiceCacheManager(context) }
                                    // Use same color as AI bubble but with bubbleOpacity for background
                                    val voiceBubbleColor = aiBubbleColor
                                    val voiceTextColor = if (bubbleConfig.enabled) {
                                        Color(bubbleConfig.aiTextColor.toInt())
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                    VoiceBubble(
                                        voiceText = voiceContent,
                                        voiceCacheManager = voiceCacheManager,
                                        bubbleShape = aiBubbleShape,
                                        bubbleColor = voiceBubbleColor,
                                        bubbleBorder = bubbleBorder,
                                        textColor = voiceTextColor,
                                        textStyle = aiTextStyle,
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
 * 渲染单条 AI 文本气泡。
 *
 * 多气泡分条时，每一段各调用一次；不分条时整条调用一次。
 * 三种情形与原「整条文本」渲染完全一致，只是把同一套样式跑 N 遍：
 * 纯表情 → 表情气泡；开启气泡样式 → Surface 包裹；未开启 → 裸 Markdown。
 */
@Composable
private fun RenderAiTextSegment(
    text: String,
    showBubble: Boolean,
    bubbleShape: Shape,
    bubbleColor: Color,
    bubbleBorder: BorderStroke?,
    textStyle: TextStyle,
    assistant: Assistant?,
    quickMessages: List<QuickMessage>,
    handleClickCitation: (String) -> Unit,
    translation: String? = null,
    separateTranslationBubble: Boolean = false,
) {
    val isPureSticker = isPureStickerMessage(text)
    val mixedStickerIds = if (!isPureSticker) extractAllStickerIds(text) else emptyList()

    if (isPureSticker) {
        Surface(
            modifier = Modifier.animateContentSize(),
            shape = bubbleShape,
            color = bubbleColor,
            border = bubbleBorder,
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                StickerInlineContent(
                    text = text,
                    quickMessages = quickMessages,
                    imageSize = 120.dp,
                )
            }
        }
        if (!translation.isNullOrBlank()) {
            if (separateTranslationBubble) {
                AiTranslationBubble(translation, bubbleShape, bubbleColor, bubbleBorder, textStyle)
            } else {
                AiTranslationBubble(translation, bubbleShape, bubbleColor, bubbleBorder, textStyle, asOwnBubble = false)
            }
        }
    } else if (showBubble) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                modifier = Modifier.animateContentSize(),
                shape = bubbleShape,
                color = bubbleColor,
                border = bubbleBorder,
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    MarkdownBlock(
                        content = (if (mixedStickerIds.isNotEmpty()) stripStickerTag(text) else text).replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.ASSISTANT,
                            visual = true,
                        ),
                        style = textStyle,
                        onClickCitation = handleClickCitation,
                    )
                }
            }
            if (!translation.isNullOrBlank()) {
                if (separateTranslationBubble) {
                    AiTranslationBubble(translation, bubbleShape, bubbleColor, bubbleBorder, textStyle)
                } else {
                    AiSegmentTranslation(translation, textStyle)
                }
            }
            // 表情包单独一个气泡，不挤在文字气泡里
            if (mixedStickerIds.isNotEmpty()) {
                AiStickerBubble(mixedStickerIds, bubbleShape, bubbleColor, bubbleBorder, quickMessages)
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Column {
                MarkdownBlock(
                    content = (if (mixedStickerIds.isNotEmpty()) stripStickerTag(text) else text).replaceRegexes(
                        assistant = assistant,
                        scope = AssistantAffectScope.ASSISTANT,
                        visual = true,
                    ),
                    onClickCitation = handleClickCitation,
                    modifier = Modifier.animateContentSize()
                )
                if (!translation.isNullOrBlank()) {
                    if (separateTranslationBubble) {
                        AiTranslationBubble(translation, bubbleShape, bubbleColor, bubbleBorder, textStyle)
                    } else {
                        AiSegmentTranslation(translation, textStyle)
                    }
                }
            }
            if (mixedStickerIds.isNotEmpty()) {
                AiStickerBubble(mixedStickerIds, bubbleShape, bubbleColor, bubbleBorder, quickMessages)
            }
        }
    }
}

/** 表情包独立气泡 */
@Composable
private fun AiStickerBubble(
    stickerIds: List<String>,
    bubbleShape: Shape,
    bubbleColor: Color,
    bubbleBorder: BorderStroke?,
    quickMessages: List<QuickMessage>,
) {
    Surface(
        modifier = Modifier.animateContentSize(),
        shape = bubbleShape,
        color = bubbleColor,
        border = bubbleBorder,
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            stickerIds.forEach { sid ->
                StickerAppendedImage(stickerId = sid, quickMessages = quickMessages)
            }
        }
    }
}

/** 译文自成一条气泡（跟原文分开，可单独长按） */
@Composable
private fun AiTranslationBubble(
    translation: String,
    shape: Shape,
    color: Color,
    border: BorderStroke?,
    textStyle: TextStyle,
    asOwnBubble: Boolean = true,
) {
    val inner: @Composable () -> Unit = {
        Column(modifier = if (asOwnBubble) Modifier.padding(8.dp) else Modifier.padding(top = 2.dp)) {
            MarkdownBlock(
                content = translation,
                style = textStyle.copy(
                    fontSize = textStyle.fontSize * 0.9f,
                    color = textStyle.color.copy(alpha = 0.85f),
                ),
                onClickCitation = {},
            )
        }
    }
}

/** 气泡内的译文（微信语音转文字式：原文在上，译文在下，一条装饰分隔线） */
@Composable
private fun AiSegmentTranslation(translation: String, textStyle: TextStyle) {
    AiTranslationDivider()
    MarkdownBlock(
        content = translation,
        // 译文字号 0.9em、不透明度 0.85（跟小手机2 的 .bilingual-translation 一致）
        style = textStyle.copy(
            fontSize = textStyle.fontSize * 0.9f,
            color = textStyle.color.copy(alpha = 0.85f),
        ),
        onClickCitation = {},
    )
}

/**
 * 原文与译文之间的装饰分隔线：左端起一枚小圆点，细线一路延到气泡右边。
 * （洛卡 2026-12-12 给的样子，替换掉原来的纯 HorizontalDivider）
 */
@Composable
private fun AiTranslationDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
    )
}

/** 单段气泡里附带的表情包（与改造前逐字一致的排版） */
@Composable
private fun AiSegmentStickerRow(
    stickerIds: List<String>,
    quickMessages: List<QuickMessage>,
) {
    if (stickerIds.isEmpty()) return
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        stickerIds.forEach { sid ->
            StickerAppendedImage(
                stickerId = sid,
                quickMessages = quickMessages,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ==================== Inline Sticker Rendering ====================

private val stickerPattern = Regex("""【\s*表情包[:：]\s*(.+?)\s*】""")
private val sendEmojiPattern = Regex("""\[\[\s*SEND_EMOJI\s*[:：]\s*(.+?)\s*\]\]""")

/** 把 [[SEND_EMOJI: 名字]] 归一化成内部格式【表情包:名字】 */
private fun normalizeEmojiTags(text: String): String =
    sendEmojiPattern.replace(text) { "【表情包:${it.groupValues[1].trim()}】" }
private val timeReminderPattern = Regex("""<time_reminder>[\s\S]*?</time_reminder>\n?""")

/**
 * 检测文本是否为纯表情包消息（一个或多个连续表情包，中间允许空白）。
 */
private fun extractPureStickerIdFromText(text: String): String? {
    val normalized = normalizeEmojiTags(text)
    val ids = extractAllStickerIds(normalized)
    if (ids.isEmpty()) return null
    val stripped = stickerPattern.replace(normalized, "").trim()
    return if (stripped.isEmpty()) ids.first() else null
}

private fun extractAllStickerIds(text: String): List<String> {
    return stickerPattern.findAll(normalizeEmojiTags(text)).map { it.groupValues[1] }.toList()
}

private fun isPureStickerMessage(text: String): Boolean {
    val normalized = normalizeEmojiTags(text)
    val ids = extractAllStickerIds(normalized)
    if (ids.isEmpty()) return false
    return stickerPattern.replace(normalized, "").trim().isEmpty()
}

/**
 * 从混合内容中提取表情包ID（如果存在）。
 */
private fun extractMixedStickerId(text: String): String? {
    return stickerPattern.find(normalizeEmojiTags(text))?.groupValues?.get(1)
}

/**
 * 从混合内容中移除表情包标签，返回纯文本部分。
 */
private fun stripStickerTag(text: String): String {
    return stickerPattern.replace(normalizeEmojiTags(text), "").trim()
}

/**
 * Strip <time_reminder>...</time_reminder> tags from display text.
 */
private fun stripTimeReminder(text: String): String {
    return timeReminderPattern.replace(text, "").trim()
}

/**
 * 根据表情包ID查找对应的图片来源：
 * 1. 优先查找quickMessages中的localImagePath
 * 2. 其次尝试GitHub stickers仓库的URL
 */
private fun resolveStickerImageModel(stickerId: String, quickMessages: List<QuickMessage>): Any? {
    val localMatch = quickMessages.firstOrNull { qm ->
        qm.localImagePath != null && stickerPattern.containsMatchIn(qm.content) &&
            (qm.content.contains(stickerId) || qm.title.trim() == stickerId.trim())
    }
    if (localMatch?.localImagePath != null) {
        return java.io.File(localMatch.localImagePath)
    }
    val encoded = java.net.URLEncoder.encode(stickerId, "UTF-8").replace("+", "%20")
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
    imageSize: androidx.compose.ui.unit.Dp = 150.dp,
): Boolean {
    if (!isPureStickerMessage(text)) return false
    val stickerIds = extractAllStickerIds(text)

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (stickerId in stickerIds) {
            val imageModel = resolveStickerImageModel(stickerId, quickMessages)
            var useFallbackGif by remember(stickerId) { mutableStateOf(false) }
            val finalModel = if (useFallbackGif && imageModel is String) {
                imageModel.replace(".png", ".gif")
            } else {
                imageModel
            }
            AsyncImage(
                model = finalModel,
                contentDescription = stickerId,
                modifier = modifier
                    .size(if (stickerIds.size == 1) imageSize else imageSize * 0.8f)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Fit,
                onError = {
                    if (!useFallbackGif && imageModel is String) {
                        useFallbackGif = true
                    }
                },
            )
        }
    }
    return true
}

/**
 * 表情包附带图片渲染（混合内容用）。
 * 在给定的stickerId对应的图片存在时渲染为一张小图。
 */
@Composable
fun StickerAppendedImage(
    stickerId: String,
    quickMessages: List<QuickMessage>,
    modifier: Modifier = Modifier,
) {
    val imageModel = resolveStickerImageModel(stickerId, quickMessages)

    var useFallbackGif by remember(stickerId) { mutableStateOf(false) }
    val finalModel = if (useFallbackGif && imageModel is String) {
        imageModel.replace(".png", ".gif")
    } else {
        imageModel
    }

    AsyncImage(
        model = finalModel,
        contentDescription = stickerId,
        modifier = modifier
            .size(100.dp)
            .clip(RoundedCornerShape(12.dp)),
        contentScale = ContentScale.Fit,
        onError = {
            if (!useFallbackGif && imageModel is String) {
                useFallbackGif = true
            }
        },
    )
}

/** 把「日文原文行（含假名）+ 隔着空行的中文译文行」在展示时拆开（旧消息兜底） */
private val KANA_ONLY_REGEX = Regex("""[\u3040-\u30ff]""")
private val HANZI_REGEX = Regex("""[\u4e00-\u9fff]""")

private fun splitInlineTranslation(text: String): Pair<String, String?> {
    val lines = text.split("\n")
    var end = lines.lastIndex
    while (end >= 0 && lines[end].isBlank()) end--
    if (end < 1) return text to null

    var i = end
    var firstTranslated = -1
    while (i >= 0) {
        val line = lines[i].trim()
        if (line.isEmpty()) { i--; continue }
        val isTranslation = HANZI_REGEX.containsMatchIn(line) && !KANA_ONLY_REGEX.containsMatchIn(line)
        if (isTranslation) { firstTranslated = i; i-- } else break
    }
    if (firstTranslated < 0) return text to null

    var prev = firstTranslated - 1
    while (prev >= 0 && lines[prev].isBlank()) prev--
    if (prev < 0) return text to null
    if (!KANA_ONLY_REGEX.containsMatchIn(lines[prev])) return text to null

    val translation = lines.subList(firstTranslated, end + 1)
        .map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    val body = lines.subList(0, prev + 1).joinToString("\n").trimEnd()
    if (translation.isBlank() || body.isBlank()) return text to null
    return body to translation
}
