package me.rerere.rikkahub.ui.pages.favorite

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.model.FavoriteCategory
import me.rerere.rikkahub.data.model.FavoriteContentFormatter
import me.rerere.rikkahub.data.model.FavoriteDisplayContent
import me.rerere.rikkahub.data.model.FavoriteMessageSnapshot
import me.rerere.rikkahub.ui.components.ai.TablerIcons
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import kotlin.random.Random

private val favoriteCategories = listOf(
    "全部" to null,
    "长文番外" to FavoriteCategory.LONG_FORM,
    "日常对话" to FavoriteCategory.DAILY,
)

private data class FavoriteRecord(
    val item: NodeFavoriteListItem,
    val display: FavoriteDisplayContent,
    val searchable: String,
)

private fun NodeFavoriteListItem.toFavoriteRecord(): FavoriteRecord {
    val snapshot = snapshot
    val mainText = snapshot?.message?.text?.takeIf { it.isNotBlank() } ?: preview
    val display = FavoriteContentFormatter.display(mainText)
    val searchable = buildString {
        append(conversationTitle).append('\n').append(display.plainText)
        snapshot?.message?.translation?.takeIf { it.isNotBlank() }?.let {
            append('\n').append(FavoriteContentFormatter.markdownToPlainText(it))
        }
        snapshot?.previousMessage?.text?.takeIf { it.isNotBlank() }?.let {
            append('\n').append(FavoriteContentFormatter.markdownToPlainText(it))
        }
        snapshot?.previousMessage?.translation?.takeIf { it.isNotBlank() }?.let {
            append('\n').append(FavoriteContentFormatter.markdownToPlainText(it))
        }
        snapshot?.conversationMessages?.forEach { message ->
            message.text.takeIf { it.isNotBlank() }?.let {
                append('\n').append(FavoriteContentFormatter.markdownToPlainText(it))
            }
            message.translation?.takeIf { it.isNotBlank() }?.let {
                append('\n').append(FavoriteContentFormatter.markdownToPlainText(it))
            }
        }
    }.lowercase()
    return FavoriteRecord(item = this, display = display, searchable = searchable)
}

@Composable
fun FavoritePage(vm: FavoriteVM = koinViewModel()) {
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val favorites by vm.nodeFavorites.collectAsStateWithLifecycle()
    val removedText = stringResource(R.string.favorite_page_removed)
    val undoText = stringResource(R.string.history_page_undo)

    var query by rememberSaveable { mutableStateOf("") }
    var newestFirst by rememberSaveable { mutableStateOf(true) }
    var filterIndex by rememberSaveable { mutableStateOf(0) }
    var grouped by rememberSaveable { mutableStateOf(false) }
    var readingRefKey by rememberSaveable { mutableStateOf<String?>(null) }
    var openingOriginal by remember { mutableStateOf(false) }

    val readingItem = readingRefKey?.let { key -> favorites.firstOrNull { it.refKey == key } }
    var readerMessages by remember(readingRefKey) {
        mutableStateOf(readingItem?.snapshot?.conversationMessages.orEmpty())
    }
    var readerLoading by remember(readingRefKey) { mutableStateOf(readingRefKey != null) }

    fun removeFavorite(item: NodeFavoriteListItem) {
        scope.launch {
            val entity = vm.getEntityByRefKey(item.refKey) ?: return@launch
            vm.removeFavorite(item.refKey)
            val result = snackbarHostState.showSnackbar(
                message = removedText,
                actionLabel = undoText,
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) {
                vm.restoreFavorite(entity)
            }
        }
    }

    LaunchedEffect(readingRefKey, readingItem) {
        if (readingRefKey != null && readingItem == null) {
            readingRefKey = null
        }
    }

    LaunchedEffect(readingItem?.refKey) {
        val current = readingItem
        if (current == null) {
            readerLoading = false
        } else {
            readerLoading = true
            readerMessages = current.snapshot?.conversationMessages.orEmpty()
            readerMessages = vm.loadConversationMessages(current)
            readerLoading = false
        }
    }

    BackHandler(enabled = readingItem != null) {
        readingRefKey = null
    }

    FavoriteTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Transparent,
            contentColor = FavoriteLook.Ink,
        ) {
            Box(modifier = Modifier.fillMaxSize().favoritePaperBackground()) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    contentColor = FavoriteLook.Ink,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                ) { innerPadding ->
                    val reader = readingItem
                    if (reader != null) {
                        FavoriteReaderScreen(
                            item = reader,
                            conversationMessages = readerMessages,
                            loadingConversation = readerLoading,
                            openingOriginal = openingOriginal,
                            onBack = {
                                readingRefKey = null
                                openingOriginal = false
                            },
                            onOpenOriginal = {
                                if (!openingOriginal) {
                                    openingOriginal = true
                                    scope.launch {
                                        val target = vm.resolveOriginalTarget(reader)
                                        openingOriginal = false
                                        when (target) {
                                            is FavoriteOriginalTarget.Open -> navigateToChatPage(
                                                navController,
                                                chatId = reader.conversationId,
                                                nodeId = target.nodeId,
                                            )

                                            FavoriteOriginalTarget.Missing ->
                                                snackbarHostState.showSnackbar(
                                                    "原对话已不在本地，当前展示的是收藏快照"
                                                )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        )
                    } else {
                        FavoriteListScreen(
                            favorites = favorites,
                            query = query,
                            onQueryChange = { query = it },
                            selectedCategory = favoriteCategories.getOrNull(filterIndex)?.second,
                            onCategoryChange = { category ->
                                filterIndex = favoriteCategories.indexOfFirst { it.second == category }
                                    .coerceAtLeast(0)
                            },
                            newestFirst = newestFirst,
                            onNewestFirstChange = { newestFirst = it },
                            grouped = grouped,
                            onGroupedChange = { grouped = it },
                            onBack = { navController.popBackStack() },
                            onOpenFavorite = { readingRefKey = it.refKey },
                            onDeleteFavorite = ::removeFavorite,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                                .imePadding(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteListScreen(
    favorites: List<NodeFavoriteListItem>,
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: FavoriteCategory?,
    onCategoryChange: (FavoriteCategory?) -> Unit,
    newestFirst: Boolean,
    onNewestFirstChange: (Boolean) -> Unit,
    grouped: Boolean,
    onGroupedChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onOpenFavorite: (NodeFavoriteListItem) -> Unit,
    onDeleteFavorite: (NodeFavoriteListItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val records = remember(favorites) { favorites.map { it.toFavoriteRecord() } }
    val visible = remember(records, query, selectedCategory, newestFirst) {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val filtered = records.asSequence()
            .filter { selectedCategory == null || it.display.category == selectedCategory }
            .filter { record -> tokens.all { it in record.searchable } }
            .toList()
        val score: (FavoriteRecord) -> Long = { it.item.createdAt }
        if (newestFirst) filtered.sortedByDescending(score) else filtered.sortedBy(score)
    }
    val groups = remember(visible, grouped) {
        if (!grouped) {
            emptyList()
        } else {
            val byWindow = LinkedHashMap<String, MutableList<FavoriteRecord>>()
            visible.forEach { record ->
                val windowName = record.item.conversationTitle.trim().ifBlank { "未命名窗口" }
                byWindow.getOrPut(windowName) { mutableListOf() }.add(record)
            }
            byWindow.entries.map { it.key to it.value.toList() }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "favorite_header") {
                FavoriteHeader(
                    count = favorites.size,
                    onBack = onBack,
                )
            }
            if (favorites.isEmpty()) {
                item(key = "favorite_empty") {
                    EmptyFavoritesState()
                }
            } else {
                item(key = "favorite_tools") {
                    FavoriteTools(
                        query = query,
                        onQueryChange = onQueryChange,
                        selectedCategory = selectedCategory,
                        onCategoryChange = onCategoryChange,
                        newestFirst = newestFirst,
                        onNewestFirstChange = onNewestFirstChange,
                        grouped = grouped,
                        onGroupedChange = onGroupedChange,
                        visibleCount = visible.size,
                        onShuffle = {
                            if (visible.isNotEmpty()) {
                                onOpenFavorite(visible[Random.nextInt(visible.size)].item)
                            }
                        },
                    )
                }
                when {
                    visible.isEmpty() -> {
                        item(key = "favorite_no_result") {
                            NoResultState(
                                onClear = {
                                    onQueryChange("")
                                    onCategoryChange(null)
                                },
                            )
                        }
                    }

                    grouped -> {
                        groups.forEach { (windowName, group) ->
                            item(key = "group_header_$windowName") {
                                GroupHeader(windowName = windowName, count = group.size)
                            }
                            items(group, key = { it.item.id }) { record ->
                                FavoriteCard(
                                    record = record,
                                    showWindowLabel = false,
                                    onClick = { onOpenFavorite(record.item) },
                                    onDelete = { onDeleteFavorite(record.item) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }

                    else -> {
                        items(visible, key = { it.item.id }) { record ->
                            FavoriteCard(
                                record = record,
                                showWindowLabel = true,
                                onClick = { onOpenFavorite(record.item) },
                                onDelete = { onDeleteFavorite(record.item) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteHeader(count: Int, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FavoriteRoundIconButton(
            icon = TablerIcons.ArrowLeft,
            contentDescription = "返回",
            onClick = onBack,
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "对话收藏",
                color = FavoriteLook.Ink,
                fontFamily = FavoriteLook.Serif,
                fontSize = 30.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 38.sp,
                letterSpacing = 0.7.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "A SMALL PRIVATE ANTHOLOGY",
                color = FavoriteLook.Accent.copy(alpha = 0.72f),
                fontFamily = FavoriteLook.Mono,
                fontSize = 9.sp,
                letterSpacing = 1.9.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "已收藏 $count 条 · 只与你分享",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Sans,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.2.sp,
            )
        }
    }
}

@Composable
private fun FavoriteTools(
    query: String,
    onQueryChange: (String) -> Unit,
    selectedCategory: FavoriteCategory?,
    onCategoryChange: (FavoriteCategory?) -> Unit,
    newestFirst: Boolean,
    onNewestFirstChange: (Boolean) -> Unit,
    grouped: Boolean,
    onGroupedChange: (Boolean) -> Unit,
    visibleCount: Int,
    onShuffle: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        FavoriteSearchField(value = query, onValueChange = onQueryChange)
        Spacer(Modifier.height(13.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                favoriteCategories.forEach { (label, category) ->
                    FavoritePill(
                        text = label,
                        selected = selectedCategory == category,
                        onClick = { onCategoryChange(category) },
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            FavoritePill(
                text = if (grouped) "按窗口" else "单列",
                icon = if (grouped) TablerIcons.LayoutGrid else TablerIcons.LayoutList,
                onClick = { onGroupedChange(!grouped) },
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FavoritePill(
                text = if (newestFirst) "最新在前" else "最早在前",
                icon = TablerIcons.ArrowsUpDown,
                onClick = { onNewestFirstChange(!newestFirst) },
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "$visibleCount 条",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Mono,
                fontSize = 10.5.sp,
                letterSpacing = 0.3.sp,
            )
            Spacer(Modifier.width(9.dp))
            FavoritePill(
                text = "随机翻阅",
                icon = TablerIcons.ArrowsShuffle,
                enabled = visibleCount > 0,
                onClick = onShuffle,
            )
        }
    }
}

@Composable
private fun FavoriteSearchField(
    value: String,
    onValueChange: (String) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(17.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        singleLine = true,
        textStyle = TextStyle(
            color = FavoriteLook.Ink,
            fontFamily = FavoriteLook.Sans,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        ),
        cursorBrush = SolidColor(FavoriteLook.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(
                        FavoriteLook.Card.copy(alpha = if (focused) 0.95f else 0.78f)
                    )
                    .border(
                        width = if (focused) 1.dp else 0.8.dp,
                        color = if (focused) FavoriteLook.Accent.copy(alpha = 0.55f) else FavoriteLook.Border,
                        shape = shape,
                    )
                    .padding(start = 15.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = TablerIcons.Search,
                    contentDescription = null,
                    tint = if (focused) FavoriteLook.Accent else FavoriteLook.InkFaint,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = "搜索窗口名、标题或正文",
                            color = FavoriteLook.InkFaint.copy(alpha = 0.82f),
                            fontFamily = FavoriteLook.Sans,
                            fontSize = 13.5.sp,
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable {
                                onValueChange("")
                                focusManager.clearFocus()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = TablerIcons.X,
                            contentDescription = "清除搜索",
                            tint = FavoriteLook.InkFaint,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else {
                    Spacer(Modifier.width(8.dp))
                }
            }
        },
    )
}

@Composable
private fun FavoritePill(
    text: String,
    selected: Boolean = false,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(100.dp)
    val container = if (selected) FavoriteLook.AccentSoft else FavoriteLook.Card.copy(alpha = 0.76f)
    val content = when {
        !enabled -> FavoriteLook.InkFaint.copy(alpha = 0.45f)
        selected -> FavoriteLook.AccentDeep
        else -> FavoriteLook.InkSoft
    }
    val borderColor = if (selected) FavoriteLook.Accent.copy(alpha = 0.32f) else FavoriteLook.Border
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = 0.40f))
            .border(BorderStroke(0.7.dp, if (enabled) borderColor else FavoriteLook.Hairline), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = content,
            fontFamily = FavoriteLook.Sans,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = 0.2.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun GroupHeader(windowName: String, count: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 1.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .width(18.dp)
                    .height(1.5.dp)
                    .background(FavoriteLook.Accent.copy(alpha = 0.42f))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = windowName,
                modifier = Modifier.weight(1f),
                color = FavoriteLook.Ink,
                fontFamily = FavoriteLook.Serif,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 26.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "$count 篇",
                color = FavoriteLook.InkFaint,
                fontFamily = FavoriteLook.Mono,
                fontSize = 10.5.sp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.7.dp)
                .background(FavoriteLook.Hairline)
        )
    }
}

@Composable
private fun FavoriteCard(
    record: FavoriteRecord,
    showWindowLabel: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    val item = record.item
    val display = record.display
    val dateText = remember(item.createdAt) { FavoriteContentFormatter.formatDate(item.createdAt) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = FavoriteLook.Card.copy(alpha = 0.93f),
        contentColor = FavoriteLook.Ink,
        border = BorderStroke(0.8.dp, FavoriteLook.Border),
        shadowElevation = 1.5.dp,
        tonalElevation = 0.dp,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable(onClick = onClick)
                    .padding(start = 21.dp, end = 17.dp, top = 19.dp, bottom = 16.dp),
            ) {
                val title = display.title
                if (title != null) {
                    Text(
                        text = title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 26.dp),
                        color = FavoriteLook.Ink,
                        fontFamily = FavoriteLook.Serif,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 30.sp,
                        letterSpacing = 0.3.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                val excerpt = display.excerpt
                if (excerpt.isNotBlank()) {
                    Text(
                        text = excerpt,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = if (title == null) 24.dp else 0.dp),
                        color = if (title == null) FavoriteLook.Ink else FavoriteLook.InkSoft,
                        fontFamily = FavoriteLook.Serif,
                        fontSize = if (title == null) 18.sp else 15.5.sp,
                        lineHeight = if (title == null) 29.sp else 26.sp,
                        letterSpacing = 0.15.sp,
                        maxLines = if (title == null) 4 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (title == null) {
                    Text(
                        text = "这条收藏没有可显示的正文",
                        modifier = Modifier.padding(end = 24.dp),
                        color = FavoriteLook.InkFaint,
                        fontFamily = FavoriteLook.Serif,
                        fontSize = 15.sp,
                        lineHeight = 24.sp,
                    )
                }
                Spacer(Modifier.height(17.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dateText,
                        color = FavoriteLook.InkFaint,
                        fontFamily = FavoriteLook.Mono,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(10.dp)
                            .background(FavoriteLook.Hairline)
                    )
                    Spacer(Modifier.width(10.dp))
                    if (showWindowLabel) {
                        WindowTag(
                            text = item.conversationTitle,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp),
            ) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = TablerIcons.Dots,
                        contentDescription = "更多操作",
                        tint = FavoriteLook.InkFaint,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "取消收藏",
                                color = FavoriteLook.AccentDeep,
                                fontFamily = FavoriteLook.Sans,
                                fontSize = 13.sp,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = TablerIcons.Trash,
                                contentDescription = null,
                                tint = FavoriteLook.AccentDeep,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WindowTag(text: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(100.dp)
    Text(
        text = text.trim().ifBlank { "未命名窗口" },
        modifier = modifier
            .clip(shape)
            .background(FavoriteLook.WindowTagBackground)
            .border(BorderStroke(0.6.dp, FavoriteLook.Border.copy(alpha = 0.82f)), shape)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        color = FavoriteLook.InkSoft,
        fontFamily = FavoriteLook.Sans,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun EmptyFavoritesState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 68.dp, bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "·  ·  ·",
            color = FavoriteLook.Accent.copy(alpha = 0.65f),
            fontFamily = FavoriteLook.Serif,
            fontSize = 18.sp,
            letterSpacing = 2.sp,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "这里还没有收藏",
            color = FavoriteLook.Ink,
            fontFamily = FavoriteLook.Serif,
            fontSize = 22.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 34.sp,
            letterSpacing = 0.6.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "在对话里收藏喜欢的消息，\n它们会安静地收进这里。",
            color = FavoriteLook.InkFaint,
            fontFamily = FavoriteLook.Sans,
            fontSize = 12.5.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(30.dp))
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(0.7.dp)
                .background(FavoriteLook.Border)
        )
    }
}

@Composable
private fun NoResultState(onClear: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 40.dp, bottom = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "没有找到相符的收藏",
            color = FavoriteLook.Ink,
            fontFamily = FavoriteLook.Serif,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 32.sp,
            letterSpacing = 0.4.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "试试更短的关键词，或换一个分类。",
            color = FavoriteLook.InkFaint,
            fontFamily = FavoriteLook.Sans,
            fontSize = 12.5.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        FavoritePill(
            text = "清除搜索与筛选",
            icon = TablerIcons.X,
            selected = true,
            onClick = onClear,
        )
    }
}
