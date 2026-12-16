package com.blackv5.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.RepoSummary
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAvatar
import com.blackv5.catstore.ui.components.CatBanner
import com.blackv5.catstore.ui.components.CatBannerTone
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatFilterChip
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryIconButton
import com.blackv5.catstore.ui.components.CatSecondaryIconButton
import com.blackv5.catstore.ui.components.CatTextField
import com.blackv5.catstore.ui.components.CatTopBar
import com.blackv5.catstore.ui.components.EmptyState

/** 发现页快捷主题：label 给用户看，query 是真正发给 GitHub 的检索式。 */
private val suggestions = listOf(
    "热门 Android" to "topic:android stars:>100",
    "开发工具" to "android tool in:name,description stars:>300",
    "启动器" to "launcher android in:name,description stars:>200",
    "阅读器" to "reader android in:name,description stars:>100",
)

/**
 * 横向滚动隔离：栏内横向拖动在两端用尽后，剩余位移由这里吃掉，不再冒泡给外层
 * `HorizontalPager`，否则轻扫「开发工具 / 启动器」栏会误触发切页。竖向位移不拦截，
 * 页面本身仍可正常上下滚动；切页手势在栏外照常工作。
 */
private object CatHorizontalScrollGuard : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        return if (available.x != 0f) Offset(available.x, 0f) else Offset.Zero
    }
}

/**
 * 发现页。
 *
 * 「独立搜索页」开关打开时（默认），顶部只保留标题和一个搜索入口按钮，不在页面上常驻搜索栏；
 * 点搜索进入 [DiscoverSearchScreen] 独立二级页完成输入与检索。关闭时回退为页内搜索栏。
 * 无论哪种模式，快捷主题 chips 都可以在页内直接触发搜索，列表展示当前结果。
 */
@Composable
fun DiscoverScreen(state: StoreUiState, viewModel: StoreViewModel) {
    val independentSearch = state.settings.discoverIndependentSearch

    LaunchedEffect(Unit) {
        if (state.searchResults.isEmpty() && !state.searching && state.searchError == null) {
            viewModel.search()
        }
    }

    CatGlassScreen(
        header = {
            CatTopBar(title = "发现", subtitle = "检索 GitHub 上的 Android 应用") {
                if (independentSearch) {
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Search,
                        contentDescription = "搜索",
                        onClick = viewModel::openDiscoverSearch,
                    )
                }
            }
        },
        bottomPadding = 150.dp,
    ) {
        if (!independentSearch) {
            item { SearchFieldRow(state = state, viewModel = viewModel) }
        }
        item { SuggestionRow(state = state, viewModel = viewModel) }
        searchResultItems(state = state, viewModel = viewModel)
    }
}

/**
 * 独立搜索页：从发现页顶栏的搜索按钮进入。
 *
 * 搜索输入放在页面内容区里（顶栏只保留返回与标题），不再占住发现页；输入框自动聚焦，
 * 下方复用同一套快捷主题与结果列表。
 */
@Composable
fun DiscoverSearchScreen(state: StoreUiState, viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (state.searchResults.isEmpty() && !state.searching && state.searchError == null) {
            viewModel.search()
        }
        // 等首帧布局完成再抢焦点，避免在 AnimatedContent 入场时 FocusRequester 尚未 attach。
        withFrameNanos { }
        focusRequester.requestFocus()
    }

    CatGlassScreen(
        header = {
            CatOverlayHeader(
                title = "搜索",
                subtitle = "检索 GitHub 上的 Android 应用",
                onBack = viewModel::closeOverlay,
            )
        },
        bottomPadding = 48.dp,
    ) {
        item { SearchFieldRow(state = state, viewModel = viewModel, focusRequester = focusRequester) }
        item { SuggestionRow(state = state, viewModel = viewModel) }
        searchResultItems(state = state, viewModel = viewModel)
    }
}

@Composable
private fun SearchFieldRow(
    state: StoreUiState,
    viewModel: StoreViewModel,
    focusRequester: FocusRequester? = null,
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatTextField(
            value = state.query,
            onValueChange = viewModel::setQuery,
            modifier = Modifier
                .weight(1f)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
            placeholder = "搜索仓库或 owner/repo",
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(19.dp))
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable { viewModel.setQuery("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "清空",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    focusManager.clearFocus()
                    viewModel.search()
                },
            ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        CatPrimaryIconButton(
            icon = Icons.Outlined.Search,
            contentDescription = "搜索",
            onClick = {
                focusManager.clearFocus()
                viewModel.search()
            },
            enabled = !state.searching,
        )
    }
}

@Composable
private fun SuggestionRow(state: StoreUiState, viewModel: StoreViewModel) {
    val defaultQuery = suggestions.first().second
    LazyRow(
        // 栏内横向滚动不再把残余位移交给外层 Pager，避免与页面切换互相误触。
        modifier = Modifier
            .fillMaxWidth()
            .nestedScroll(CatHorizontalScrollGuard),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items = suggestions, key = { it.first }) { (label, query) ->
            // 空输入时默认展示的正是「热门 Android」，芯片也保持选中，和列表内容一致。
            val selected = state.query == query || (state.query.isEmpty() && query == defaultQuery)
            CatFilterChip(
                label = label,
                selected = selected,
                onClick = { viewModel.searchWith(query) },
            )
        }
    }
}

/** 搜索状态与结果列表：发现页与独立搜索页共用，保证两处交互与空态文案一致。 */
private fun LazyListScope.searchResultItems(state: StoreUiState, viewModel: StoreViewModel) {
    if (state.searching) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            }
        }
    }

    val searchError = state.searchError
    if (searchError != null && !state.searching) {
        item {
            CatBanner(
                text = searchError,
                tone = CatBannerTone.Error,
                actionText = "重试",
                onAction = viewModel::search,
            )
        }
    }

    if (!state.searching && state.searchError == null && state.searchResults.isEmpty()) {
        item {
            EmptyState(
                icon = Icons.Outlined.Search,
                title = "没有找到仓库",
                body = "换一个关键词，或直接输入 owner/repo 后前往仓库详情。",
            )
        }
    }

    items(items = state.searchResults, key = { it.fullName }) { repo ->
        RepoCard(repo = repo, onClick = { viewModel.openRepo(repo.owner, repo.name) })
    }
}

@Composable
private fun RepoCard(repo: RepoSummary, onClick: () -> Unit) {
    CatCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(modifier = Modifier.padding(16.dp)) {
            CatAvatar(url = repo.avatarUrl, name = repo.owner, size = 46.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = repo.fullName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!repo.description.isNullOrBlank()) {
                    Text(
                        text = repo.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${repo.stars}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!repo.language.isNullOrBlank()) {
                        Text(
                            text = "· ${repo.language}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
