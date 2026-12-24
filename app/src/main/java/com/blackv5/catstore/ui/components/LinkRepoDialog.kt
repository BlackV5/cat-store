package com.blackv5.catstore.ui.components

import com.blackv5.catstore.ui.theme.CatShape

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel

/**
 * Shared dialog used to attach a GitHub repository to an app that was imported without one.
 * Accepts `owner/repo`, a GitHub URL, or a keyword that is searched on GitHub.
 */
@Composable
fun LinkRepoDialog(state: StoreUiState, viewModel: StoreViewModel) {
    val importState = state.importState
    val target = importState.linkTarget ?: return
    val app = state.library.firstOrNull { it.packageName == target }
    val error = importState.linkError

    Dialog(onDismissRequest = viewModel::closeLink) {
        CompositionLocalProvider(LocalCatBackdrop provides null) {
        Surface(
            shape = CatShape.alert,
            color = catFloatingBarColor(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "关联 GitHub 仓库",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = app?.displayName ?: target,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        onClick = viewModel::closeLink,
                    )
                }

                CatTextField(
                    value = importState.linkInput,
                    onValueChange = viewModel::setLinkInput,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    placeholder = "owner/repo 或 GitHub 链接",
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    supportingText = "粘贴 owner/repo 或 GitHub 链接，也可以输入名称检索",
                    isError = error != null,
                )

                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatPrimaryButton(
                        text = "检索",
                        onClick = viewModel::searchLink,
                        enabled = !importState.linkSearching && !importState.linking,
                        loading = importState.linkSearching || importState.linking,
                    )
                    CatTextButton(text = "取消", onClick = viewModel::closeLink)
                }

                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                if (importState.linkResults.isNotEmpty()) {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp).padding(top = 8.dp)) {
                        items(items = importState.linkResults, key = { it.fullName }) { repo ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.applyLink(repo.owner, repo.name) }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = repo.fullName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = repo.description ?: "${repo.stars}★",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "${repo.stars}★",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
