package com.blackv5.catstore.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.BuildConfig
import com.blackv5.catstore.CatStoreInfo
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAvatar
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.components.formatDate

private data class Library(val name: String, val license: String, val url: String)

private val thirdParty = listOf(
    Library("AndroidX / Jetpack Compose", "Apache-2.0", "https://developer.android.com/jetpack/androidx"),
    Library("Kotlin", "Apache-2.0", "https://kotlinlang.org/docs/home.html"),
    Library("kotlinx.coroutines", "Apache-2.0", "https://github.com/Kotlin/kotlinx.coroutines"),
    Library("kotlinx.serialization", "Apache-2.0", "https://github.com/Kotlin/kotlinx.serialization"),
    Library("OkHttp", "Apache-2.0", "https://square.github.io/okhttp/"),
    Library("Coil", "Apache-2.0", "https://coil-kt.github.io/coil/"),
)

@Composable
fun AboutScreen(state: StoreUiState, viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }

    val context = LocalContext.current
    val openUrl: (String) -> Unit = { url ->
        if (url.isNotBlank()) {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        }
    }

    val update = state.selfUpdate
    val latest = update?.latestVersion
    val htmlUrl = update?.htmlUrl
    val updateError = update?.error
    // 已经确认（查到了最新 tag）且不比当前版本新时，按钮本身就是状态，不再提示一次「已是最新」。
    val upToDate = update?.newer == false && update?.latestVersion != null && updateError == null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CatOverlayHeader(
                title = "关于",
                onBack = viewModel::closeOverlay,
            )
        }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CatAvatar(url = null, name = "Cat Store", size = 56.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Cat Store",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "版本 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "一个精简的 GitHub 应用商店：检索仓库、锁定 Release 文件、按镜像下载并校验签名安装，不做账号、评论或推荐流。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "检查更新",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "发布仓库 ${CatStoreInfo.REPO_LABEL}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (latest != null && update?.newer == true) {
                            StatusPill(
                                text = "有新版 $latest",
                                container = MaterialTheme.colorScheme.primaryContainer,
                                content = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    val published = formatDate(update?.publishedAt)
                    if (published.isNotEmpty()) {
                        Text(
                            text = "最新版本 $latest · $published",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    if (updateError != null) {
                        Text(
                            text = updateError,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }

                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CatPrimaryButton(
                            text = if (upToDate) "已是最新" else "检查更新",
                            onClick = viewModel::checkSelfUpdate,
                            enabled = update?.checking != true && !upToDate,
                            loading = update?.checking == true,
                            icon = if (upToDate) Icons.Rounded.CheckCircle else Icons.Rounded.Refresh,
                        )
                        if (!htmlUrl.isNullOrBlank()) {
                            CatSecondaryButton(
                                text = "打开发布页",
                                onClick = { openUrl(htmlUrl) },
                            )
                        }
                    }
                }
            }
        }

        item {
            CatCard(modifier = Modifier.clickable { openUrl(CatStoreInfo.PROJECT_URL) }) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "项目主页",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = CatStoreInfo.PROJECT_URL,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "在浏览器打开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "使用的第三方库",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        items(items = thirdParty, key = { it.name }) { library ->
            CatCard(modifier = Modifier.clickable { openUrl(library.url) }) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = library.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${library.license} · ${library.url}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "在浏览器打开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
