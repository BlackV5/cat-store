package com.blackv5.catstore.ui.screens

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.blackv5.catstore.ui.components.CatPrimaryIconButton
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
 * 发现页：页内搜索栏 + 快捷主题 chips + 结果列表。
 *
 * 快捷主题被点击时直接按对应检索式发起搜索，不会把 `topic:android ...` 这类检索式写进输入框；
 * 输入框始终是用户自己输入的内容，chip 高亮跟随最近一次实际搜索的检索式。
 */
@Composable
fun DiscoverScreen(state: StoreUiState, viewModel: StoreViewModel) {
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) {
        if (state.searchResults.isEmpty() && !state.searching && state.searchError == null) {
            viewModel.search()
        }
    }

    CatGlassScreen(
        header = { CatTopBar(title = "发现", subtitle = "检索 GitHub 上的 Android 应用") },
        bottomPadding = 150.dp,
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatTextField(
                    value = state.query,
                    onValueChange = viewModel::setQuery,
                    modifier = Modifier.weight(1f),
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

        item {
            LazyRow(
                // 栏内横向滚动不再把残余位移交给外层 Pager，避免与页面切换互相误触。
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(CatHorizontalScrollGuard),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items = suggestions, key = { it.first }) { (label, query) ->
                    CatFilterChip(
                        label = label,
                        selected = state.searchedQuery == query,
                        // 直接搜索，不把检索式填进搜索框。
                        onClick = { viewModel.searchQuick(query) },
                    )
                }
            }
        }

        searchResultItems(state = state, viewModel = viewModel)
    }
}

/** 搜索状态与结果列表。 */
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
