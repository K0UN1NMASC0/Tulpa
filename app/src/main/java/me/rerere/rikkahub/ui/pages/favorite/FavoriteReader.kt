package me.rerere.rikkahub.ui.pages.favorite

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rerere.rikkahub.data.model.FavoriteContentFormatter
import me.rerere.rikkahub.data.model.hasReadableContent
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.components.richtext.MarkdownBlock

private val placeholderPreviews = setOf(
    "[User Message]",
    "[Assistant Message]",
    "[System Message]",
    "[Tool Message]",
)

@Composable
internal fun FavoriteReaderScreen(
    item: NodeFavoriteListItem,
    openingOriginal: Boolean,
    onBack: () -> Unit,
    onOpenOriginal: () -> Unit,
    modifier: Modifier = Modifier,
    recoveringLegacy: Boolean = false,
) {
    val snapshot = item.snapshot
    val snapshotText = snapshot?.message?.text.orEmpty().trim()
    val snapshotTranslation = snapshot?.message?.translation.orEmpty().trim()
    val attachments = snapshot?.message?.attachments.orEmpty()
    val hasFullSnapshot = snapshot?.hasReadableContent() == true
    val rawText = if (hasFullSnapshot) snapshotText else item.preview
    val display = remember(rawText) { FavoriteContentFormatter.display(rawText) }
    val legacyPlain = remember(item.preview) {
        FavoriteContentFormatter.markdownToPlainText(item.preview).trim()
    }
    val hasLegacyText = !hasFullSnapshot && legacyPlain.isNotBlank() && legacyPlain !in placeholderPreviews
    val windowName = item.conversationTitle.trim().ifBlank { "未命名窗口" }
    val date = remember(item.createdAt) { FavoriteContentFormatter.formatDate(item.createdAt) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavoriteRoundIconButton(
                icon = TablerIcons.ArrowLeft,
                contentDescription = "返回收藏列表",
                onClick = onBack,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "收藏阅读",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Sans,
                fontSize = 11.5.sp,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.weight(1f))
            BackToOriginalButton(opening = openingOriginal, onClick = onOpenOriginal)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 660.dp)
                    .fillMaxWidth()
                    .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 64.dp),
            ) {
                ReaderMeta(windowName = windowName, date = date)
                Spacer(Modifier.height(30.dp))

                if (recoveringLegacy) {
                    LegacyRecoveryLoadingState()
                } else if (hasFullSnapshot) {
                    if (display.title != null) {
                        ReaderTitle(display.title)
                    }
                    if (display.body.isNotBlank()) {
                        MarkdownBlock(
                            content = display.body,
                            modifier = Modifier.fillMaxWidth(),
                            style = readerBodyStyle(),
                        )
                    }
                    if (snapshotTranslation.isNotEmpty()) {
                        if (display.body.isNotBlank()) {
                            ReaderDivider(top = 26.dp, bottom = 20.dp)
                        }
                        ReaderTranslationLabel()
                        MarkdownBlock(
                            content = snapshotTranslation,
                            modifier = Modifier.fillMaxWidth(),
                            style = readerTranslationStyle(),
                        )
                    }
                    if (attachments.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = attachments.joinToString(" · ") { "〔$it〕" },
                            color = FavoriteLook.InkFaint,
                            fontFamily = FavoriteLook.Sans,
                            fontSize = 12.sp,
                        )
                    }
                } else if (hasLegacyText) {
                    if (display.title != null) {
                        ReaderTitle(display.title)
                    }
                    Text(
                        text = display.excerpt.ifBlank { display.plainText },
                        modifier = Modifier.fillMaxWidth(),
                        color = FavoriteLook.Ink,
                        fontFamily = FavoriteLook.Serif,
                        fontSize = 17.5.sp,
                        lineHeight = 30.sp,
                    )
                    Spacer(Modifier.height(26.dp))
                    Text(
                        text = "原消息已归档，当前仅保留旧版摘要",
                        color = FavoriteLook.InkFaint,
                        fontFamily = FavoriteLook.Sans,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                    )
                }

                if (!recoveringLegacy && !hasFullSnapshot && !hasLegacyText) {
                    EmptySnapshotState(isLegacy = snapshot == null)
                }
            }
        }
    }
}

@Composable
private fun ReaderTranslationLabel() {
    Text(
        text = "译 文",
        color = FavoriteLook.Accent,
        fontFamily = FavoriteLook.Sans,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 2.sp,
    )
    Spacer(Modifier.height(10.dp))
}

private fun readerBodyStyle(): TextStyle = TextStyle(
    color = FavoriteLook.Ink,
    fontFamily = FavoriteLook.Serif,
    fontSize = 17.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 29.5.sp,
    letterSpacing = 0.1.sp,
)

private fun readerTranslationStyle(): TextStyle = TextStyle(
    color = FavoriteLook.InkSoft,
    fontFamily = FavoriteLook.Serif,
    fontSize = 15.5.sp,
    fontWeight = FontWeight.Normal,
    lineHeight = 27.sp,
    letterSpacing = 0.1.sp,
)

@Composable
private fun ReaderMeta(windowName: String, date: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "FROM THE CONVERSATION",
            color = FavoriteLook.Accent.copy(alpha = 0.72f),
            fontFamily = FavoriteLook.Mono,
            fontSize = 9.sp,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = windowName,
            color = FavoriteLook.InkSoft,
            fontFamily = FavoriteLook.Sans,
            fontSize = 13.sp,
            lineHeight = 21.sp,
            letterSpacing = 0.2.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(0.7.dp)
                    .background(FavoriteLook.Border)
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = date,
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Mono,
                fontSize = 11.sp,
                letterSpacing = 0.4.sp,
            )
            Spacer(Modifier.width(9.dp))
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .height(0.7.dp)
                    .background(FavoriteLook.Border)
            )
        }
    }
}

@Composable
private fun ReaderTitle(title: String) {
    Text(
        text = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 18.dp),
        color = FavoriteLook.Ink,
        fontFamily = FavoriteLook.Serif,
        fontSize = 29.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 40.sp,
        letterSpacing = 0.3.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ReaderDivider(top: androidx.compose.ui.unit.Dp, bottom: androidx.compose.ui.unit.Dp) {
    Spacer(Modifier.height(top))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(0.7.dp)
            .background(FavoriteLook.Hairline)
    )
    Spacer(Modifier.height(bottom))
}

@Composable
private fun LegacyRecoveryLoadingState() {
    Text(
        text = "正在查找原消息…",
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 30.dp),
        color = FavoriteLook.InkFaint,
        fontFamily = FavoriteLook.Sans,
        fontSize = 12.5.sp,
        lineHeight = 22.sp,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun EmptySnapshotState(isLegacy: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 46.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "—",
            color = FavoriteLook.Border,
            fontFamily = FavoriteLook.Serif,
            fontSize = 30.sp,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "这条收藏没有可显示的正文",
            color = FavoriteLook.Ink,
            fontFamily = FavoriteLook.Serif,
            fontSize = 21.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (isLegacy) {
                "旧版收藏可能只留下了已失效的窗口链接。\n如果原对话还在，可以点右上角的「回到原对话」查看。"
            } else {
                "这条消息可能只包含图片或表情，快照中没有可显示的文本。\n如果原对话还在，可以点右上角的「回到原对话」查看。"
            },
            color = FavoriteLook.InkFaint,
            fontFamily = FavoriteLook.Sans,
            fontSize = 12.5.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun BackToOriginalButton(opening: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(100.dp)
    Row(
        modifier = Modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(FavoriteLook.Card.copy(alpha = 0.72f))
            .border(BorderStroke(0.8.dp, FavoriteLook.Border), shape)
            .clickable(enabled = !opening, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (opening) "查找中…" else "回到原对话",
            color = FavoriteLook.AccentDeep,
            fontFamily = FavoriteLook.Sans,
            fontSize = 11.5.sp,
            letterSpacing = 0.2.sp,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = TablerIcons.ArrowUpRight,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = FavoriteLook.AccentDeep,
        )
    }
}
