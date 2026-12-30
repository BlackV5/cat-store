package com.blackv5.catstore.ui.screens

import com.blackv5.catstore.ui.theme.CatShape

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.PinState
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.ui.DownloadView
import com.blackv5.catstore.ui.MainTab
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAvatar
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatPrimaryIconButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatSecondaryIconButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTopBar
import com.blackv5.catstore.ui.components.EmptyState
import com.blackv5.catstore.ui.components.PendingLinkRow
import com.blackv5.catstore.ui.components.PendingSelectionBar
import com.blackv5.catstore.ui.components.ProgressBlock
import com.blackv5.catstore.ui.components.SectionTitle
import com.blackv5.catstore.ui.theme.catBlockColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/**
 * 主页面（应用库）：毛玻璃顶栏 + 概览卡 + 按状态分区。
 *
 * 首次进入（库为空）时同时给出「导入应用」和「去发现」，导入按钮带图标，避免只有文字链接
 * 让人以为这里只能靠搜索。
 */
@Composable
fun LibraryScreen(state: StoreUiState, viewModel: StoreViewModel) {
    val updates = remember(state.library) { state.library.filter { it.updateAvailable } }
    val managed = remember(state.library) { state.library.filter { it.hasRepo && !it.updateAvailable } }
    val pending = state.pendingLinks
    var pendingDelete by remember { mutableStateOf<TrackedApp?>(null) }
    var libraryMenuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 向下滑出首屏后出现回到顶部按钮，同时点顶栏也能回去。
    val showBackToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val scrollToTop: () -> Unit = { scope.launch { listState.animateScrollToItem(0) } }
    val backToTopBottom = if (state.settings.floatingBottomBar) {
        64.dp + maxOf(21.dp, navigationBarHeight) + 12.dp
    } else {
        60.dp + navigationBarHeight + 12.dp
    }

    val createManifest = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> uri?.let(viewModel::exportLibrary) }
    val openManifest = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::importLibrary) }

    fun exportCatalog() {
        val stamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        createManifest.launch("catstore-library-$stamp.catpack")
    }

    CatGlassScreen(
        header = {
            // 导入 / 导出 / 恢复都收到右上角，只在需要时展开；概览卡只保留「检查更新」，
            // 避免一排按钮堆在卡片里把层级压平。
            CatTopBar(
                title = "Cat Store",
                modifier = Modifier.clickable(
                    enabled = showBackToTop,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = scrollToTop,
                ),
            ) {
                Box {
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.MoreVert,
                        contentDescription = "更多操作",
                        onClick = { libraryMenuOpen = true },
                    )
                    CatDropdownMenu(
                        expanded = libraryMenuOpen,
                        onDismissRequest = { libraryMenuOpen = false },
                        title = "应用库",
                        subtitle = "共 ${state.library.size} 个条目",
                    ) {
                        CatMenuItem(
                            text = "导入应用",
                            icon = Icons.Outlined.FileDownload,
                            onClick = {
                                viewModel.openImport()
                            },
                        )
                        CatMenuDivider()
                        CatMenuItem(
                            text = "导出目录",
                            icon = Icons.Outlined.Upload,
                            onClick = {
                                exportCatalog()
                            },
                        )
                        CatMenuItem(
                            text = "从清单恢复",
                            icon = Icons.Outlined.Restore,
                            onClick = {
                                openManifest.launch(arrayOf("*/*"))
                            },
                        )
                        CatMenuDivider()
                        CatMenuItem(
                            text = "检查更新",
                            icon = Icons.Outlined.Refresh,
                            enabled = !state.checking,
                            onClick = {
                                viewModel.checkUpdates()
                            },
                        )
                    }
                }
            }
        },
        bottomPadding = 150.dp,
        listState = listState,
        floatingAction = {
            AnimatedVisibility(
                visible = showBackToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = backToTopBottom),
            ) {
                CatPrimaryIconButton(
                    icon = Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "回到顶部",
                    onClick = scrollToTop,
                    modifier = Modifier.shadow(6.dp, CircleShape),
                )
            }
        },
    ) {
        when {
            state.libraryLoading -> item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }

            state.library.isEmpty() -> item {
                EmptyState(
                    icon = Icons.Outlined.FileDownload,
                    title = "应用库还是空的",
                    body = "导入本机应用，或去发现页搜索。",
                    action = {
                        // 三个入口宽度一致，不要因为文案长短变成三级台阶。
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CatPrimaryButton(
                                text = "导入应用",
                                onClick = viewModel::openImport,
                                icon = Icons.Outlined.FileDownload,
                                modifier = Modifier.width(CatEmptyButtonWidth),
                            )
                            CatSecondaryButton(
                                text = "去发现应用",
                                onClick = { viewModel.selectTab(MainTab.Discover) },
                                modifier = Modifier.width(CatEmptyButtonWidth),
                            )
                            CatTextButton(
                                text = "从清单恢复",
                                onClick = { openManifest.launch(arrayOf("*/*")) },
                                icon = Icons.Outlined.Upload,
                                modifier = Modifier.width(CatEmptyButtonWidth),
                            )
                        }
                    },
                )
            }

            else -> {
                item {
                    OverviewCard(
                        updates = updates.size,
                        installed = state.library.count { it.isInstalled },
                        pending = pending.size,
                        checking = state.checking,
                        checkProgress = state.checkProgress,
                        updatingAll = state.updatingAll,
                        updateAllProgress = state.updateAllProgress,
                        onCheck = { viewModel.checkUpdates() },
                        onUpdateAll = viewModel::updateAll,
                        onPending = viewModel::openImport,
                    )
                }

                if (updates.isNotEmpty()) {
                    item { SectionTitle("可更新 · ${updates.size}", modifier = Modifier.padding(top = 6.dp)) }
                    items(items = updates, key = { it.packageName }) { app ->
                        LibraryCard(
                            app = app,
                            download = state.downloads[app.packageName],
                            onClick = { viewModel.openRepo(app.owner, app.repo, app.packageName) },
                            onRemove = { pendingDelete = app },
                            checking = app.packageName in state.checkingPackages,
                            onCheck = { viewModel.checkAppUpdate(app) },
                            onInstallLocal = { viewModel.installLocal(app) },
                            onUpdate = { viewModel.updateApp(app) },
                            onRetry = { viewModel.retryDownload(app.packageName, app) },
                            onOpen = { viewModel.openApp(app.packageName) },
                            onCancel = { viewModel.cancelDownload(app.packageName) },
                            onDismiss = { viewModel.dismissDownload(app.packageName) },
                            onPickAsset = { viewModel.openAssetPicker(app) },
                            onUnlock = { viewModel.toggleLock(app) },
                            onIgnoreUpdates = { viewModel.ignoreAppUpdates(app) },
                            onResumeUpdates = { viewModel.resumeAppUpdates(app) },
                        )
                    }
                }

                if (managed.isNotEmpty()) {
                    item {
                        SectionTitle(
                            text = if (updates.isEmpty()) "我的应用 · ${managed.size}" else "已安装 · ${managed.size}",
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    items(items = managed, key = { it.packageName }) { app ->
                        LibraryCard(
                            app = app,
                            download = state.downloads[app.packageName],
                            onClick = { viewModel.openRepo(app.owner, app.repo, app.packageName) },
                            onRemove = { pendingDelete = app },
                            checking = app.packageName in state.checkingPackages,
                            onCheck = { viewModel.checkAppUpdate(app) },
                            onInstallLocal = { viewModel.installLocal(app) },
                            onUpdate = { viewModel.updateApp(app) },
                            onRetry = { viewModel.retryDownload(app.packageName, app) },
                            onOpen = { viewModel.openApp(app.packageName) },
                            onCancel = { viewModel.cancelDownload(app.packageName) },
                            onDismiss = { viewModel.dismissDownload(app.packageName) },
                            onPickAsset = { viewModel.openAssetPicker(app) },
                            onUnlock = { viewModel.toggleLock(app) },
                            onIgnoreUpdates = { viewModel.ignoreAppUpdates(app) },
                            onResumeUpdates = { viewModel.resumeAppUpdates(app) },
                        )
                    }
                }

                if (pending.isNotEmpty()) {
                    val selectMode = state.pendingSelectMode
                    val picked = state.pendingSelection.count { pkg -> pending.any { it.packageName == pkg } }
                    item {
                        SectionTitle(
                            text = "待关联仓库 · ${pending.size}",
                            modifier = Modifier.padding(top = 6.dp),
                        ) {
                            CatTextButton(
                                text = if (selectMode) "完成" else "选择",
                                onClick = if (selectMode) viewModel::exitPendingSelect else viewModel::startPendingSelect,
                            )
                        }
                    }
                    if (selectMode) {
                        item {
                            PendingSelectionBar(
                                selectedCount = picked,
                                total = pending.size,
                                allSelected = picked == pending.size,
                                onToggleAll = viewModel::selectAllPending,
                                onDelete = viewModel::deleteSelectedPending,
                            )
                        }
                    }
                    items(items = pending, key = { it.packageName }) { app ->
                        PendingLinkRow(
                            app = app,
                            selectMode = selectMode,
                            selected = app.packageName in state.pendingSelection,
                            onToggle = { viewModel.togglePendingSelected(app.packageName) },
                            onLink = { viewModel.openLink(app.packageName) },
                            onLongClick = { pendingDelete = app },
                        )
                    }
                }

            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        CatConfirmDialog(
            title = "从应用库中移除？",
            message = "移除「${target.displayName}」的跟踪记录，不卸载应用。",
            confirmText = "移除",
            onConfirm = {
                viewModel.removeApp(target.packageName)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

/**
 * 概览与操作入口：数字只用来了解规模；有可更新应用时给出「全部更新」与「检查更新」，
 * 没有时只留「检查全部更新」。导入 / 导出 / 恢复全部收在右上角「⋯」菜单里，避免同一件事在页面上出现三遍。
 */
@Composable
private fun OverviewCard(
    updates: Int,
    installed: Int,
    pending: Int,
    checking: Boolean,
    checkProgress: String,
    updatingAll: Boolean,
    updateAllProgress: String,
    onCheck: () -> Unit,
    onUpdateAll: () -> Unit,
    onPending: () -> Unit,
) {
    CatCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Metric(
                    value = updates.toString(),
                    label = "可更新",
                    accent = if (updates > 0) MaterialTheme.colorScheme.primary else null,
                    modifier = Modifier.weight(1f),
                )
                Metric(
                    value = installed.toString(),
                    label = "已安装",
                    accent = null,
                    modifier = Modifier.weight(1f),
                )
                Metric(
                    value = pending.toString(),
                    label = "待关联",
                    accent = if (pending > 0) MaterialTheme.colorScheme.error else null,
                    modifier = Modifier.weight(1f),
                    onClick = if (pending > 0) onPending else null,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                // 批量更新进行中：按钮直接显示进度，不额外占一行。
                updatingAll -> CatPrimaryButton(
                    text = if (updateAllProgress.isBlank()) {
                        "正在更新…"
                    } else {
                        "正在更新 $updateAllProgress"
                    },
                    onClick = onUpdateAll,
                    loading = true,
                    icon = Icons.Outlined.SystemUpdate,
                    modifier = Modifier.fillMaxWidth(),
                )

                // 有可更新应用：主操作是「全部更新」，「检查更新」降为次级按钮放在旁边。
                updates > 0 -> Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CatPrimaryButton(
                        text = "全部更新",
                        onClick = onUpdateAll,
                        icon = Icons.Outlined.SystemUpdate,
                        enabled = !checking,
                        modifier = Modifier.weight(1f),
                    )
                    CatSecondaryButton(
                        text = if (checking) {
                            if (checkProgress.isBlank()) "检查中" else "检查中 $checkProgress"
                        } else {
                            "检查更新"
                        },
                        onClick = onCheck,
                        enabled = !checking,
                        modifier = Modifier.weight(1f),
                    )
                }

                else -> CatPrimaryButton(
                    // 进度直接写在按钮上，比顶部再加一条横幅更直观，也不会挤动下面的列表。
                    text = when {
                        !checking -> "检查全部更新"
                        checkProgress.isBlank() -> "正在检查…"
                        else -> "检查中 $checkProgress"
                    },
                    onClick = onCheck,
                    loading = checking,
                    icon = Icons.Outlined.Refresh,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun Metric(
    value: String,
    label: String,
    accent: Color?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val color = accent ?: MaterialTheme.colorScheme.onSurface
    Column(
        modifier = (if (onClick != null) modifier.clickable(onClick = onClick) else modifier)
            .clip(CatShape.all(14.dp))
            .background(catBlockColor())
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = color,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

/** 已关联仓库的应用：一行应用信息、一行版本状态、一条锁定文件说明。 */
@Composable
private fun LibraryCard(
    app: TrackedApp,
    download: DownloadView?,
    checking: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onCheck: () -> Unit,
    onInstallLocal: () -> Unit,
    onUpdate: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    onIgnoreUpdates: () -> Unit,
    onResumeUpdates: () -> Unit,
) {
    val error = app.lastError
    // 长按出菜单而不是直接问「要不要移除」：单个应用的检查更新、从本地安装都需要一个入口，
    // 但卡片右侧已经有一个主操作按钮，再塞图标就变成一排同等权重的按钮了。
    var menuOpen by remember { mutableStateOf(false) }

    Box {
        CatCard(
            modifier = Modifier
                .clip(CatShape.md)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuOpen = true },
                    onLongClickLabel = "更多操作",
                ),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatAvatar(url = app.iconUrl, name = app.displayName, size = 44.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = app.repoFullName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    VersionLine(
                        app = app,
                        checking = checking,
                        onCheck = onCheck,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                when (download) {
                    is DownloadView.Running, is DownloadView.Installing -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Outlined.Close, contentDescription = "取消下载")
                        }
                    }

                    is DownloadView.Failed -> {
                        CatPrimaryButton(
                            text = "重试",
                            onClick = onRetry,
                            compact = true,
                            modifier = Modifier.width(CatCardActionWidth),
                        )
                    }

                    else -> {
                        when {
                            app.updateAvailable -> CatPrimaryButton(
                                text = "更新",
                                onClick = onUpdate,
                                compact = true,
                                modifier = Modifier.width(CatCardActionWidth),
                            )

                            app.isInstalled -> CatSecondaryButton(
                                text = "打开",
                                onClick = onOpen,
                                compact = true,
                                modifier = Modifier.width(CatCardActionWidth),
                            )

                            else -> CatPrimaryButton(
                                text = "安装",
                                onClick = onUpdate,
                                compact = true,
                                modifier = Modifier.width(CatCardActionWidth),
                            )
                        }
                    }
                }
            }

            LockRow(
                app = app,
                onPickAsset = onPickAsset,
                onUnlock = onUnlock,
                modifier = Modifier.padding(top = 10.dp),
            )

            when (download) {
                is DownloadView.Running -> {
                    ProgressBlock(
                        received = download.received,
                        total = download.total,
                        source = download.source,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }

                is DownloadView.Installing -> {
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = "正在安装…",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                is DownloadView.Failed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = download.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f).padding(start = 6.dp),
                        )
                        CatTextButton(text = "关闭", onClick = onDismiss)
                    }
                }

                is DownloadView.Done -> {
                    Text(
                        text = "安装完成",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                null -> Unit
            }

            if (error != null && download == null) {
                Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            }
        }

        CatDropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            title = app.displayName,
            subtitle = app.repoFullName,
        ) {
            CatMenuItem(
                text = "检查更新",
                icon = Icons.Outlined.Refresh,
                onClick = {
                    onCheck()
                },
            )
            if (app.updateAvailable) {
                // 查到新版本之后不必再回卡片找按钮，菜单里直接给下载入口。
                CatMenuItem(
                    text = "安装更新",
                    icon = Icons.Outlined.FileDownload,
                    onClick = {
                        onUpdate()
                    },
                )
            }
            CatMenuItem(
                text = "从本地安装",
                icon = Icons.Outlined.FileDownload,
                onClick = {
                    onInstallLocal()
                },
            )
            // 忽略更新只针对这一个应用，不删记录也不影响其它应用；恢复时会立刻重新检查一次。
            if (app.ignoreUpdates) {
                CatMenuItem(
                    text = "恢复更新提示",
                    icon = Icons.Outlined.Visibility,
                    onClick = {
                        onResumeUpdates()
                    },
                )
            } else {
                CatMenuItem(
                    text = "忽略此应用更新",
                    icon = Icons.Outlined.VisibilityOff,
                    onClick = {
                        onIgnoreUpdates()
                    },
                )
            }
            CatMenuDivider()
            CatMenuItem(
                text = "从应用库移除",
                icon = Icons.Outlined.Delete,
                danger = true,
                onClick = {
                    onRemove()
                },
            )
        }
    }
}

/** 空态三个入口的统一宽度，也是卡片右侧动作按钮的最小宽度。 */
private val CatEmptyButtonWidth = 196.dp
private val CatCardActionWidth = 76.dp

/**
 * 版本状态只有一行：可更新时显示「旧 → 新」，否则显示已安装版本或「未安装」。
 * 目标版本优先取 APK 文件里的真实 versionName（[TrackedApp.latestVersion]）。
 */
@Composable
private fun VersionLine(
    app: TrackedApp,
    checking: Boolean,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = app.currentVersion
    val target = app.latestVersion
    val text: String
    val color: Color
    when {
        app.pinState == PinState.MISSING -> {
            text = "锁定文件在最新版本中缺失"
            color = MaterialTheme.colorScheme.error
        }

        // 变体还在发布，只是当前设备装不了（换过设备 / 模拟器架构不同）。
        // 这跟「已不提供」是两件事，混在一起会让人以为发布者删了文件。
        app.pinState == PinState.INCOMPATIBLE -> {
            text = "锁定的变体与当前设备不兼容"
            color = MaterialTheme.colorScheme.error
        }

        // 变体下线时自动兜底选的文件已经不是用户锁的那个，必须说出来，
        // 否则「已是最新」会把「被停在旧版本上」伪装成正常状态。
        app.pinState == PinState.STALE -> {
            text = if (target != null) "锁定的变体已不提供 · 改用 $target" else "锁定的变体已不提供"
            color = MaterialTheme.colorScheme.error
        }

        app.ignoreUpdates && !app.updateAvailable -> {
            text = if (target != null) "已忽略更新 · 最新 $target" else "已忽略更新"
            color = MaterialTheme.colorScheme.onSurfaceVariant
        }

        app.skippedReleaseTag != null && !app.updateAvailable -> {
            text = "已跳过 ${app.skippedReleaseTag}"
            color = MaterialTheme.colorScheme.onSurfaceVariant
        }

        app.updateAvailable -> {
            text = when {
                current != null && target != null && current != target -> "$current → $target"
                target != null -> "可更新到 $target"
                else -> "有新版本"
            }
            color = MaterialTheme.colorScheme.primary
        }

        !app.isInstalled -> {
            text = if (target != null) "未安装 · 最新 $target" else "未安装"
            color = MaterialTheme.colorScheme.onSurfaceVariant
        }

        else -> {
            text = if (current != null) "$current · 已是最新" else "已是最新"
            color = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        // 单个应用的检查入口就放在版本号旁边：点它只查这一个，结果（有新版本）会立刻反映到
        // 同一张卡片的主按钮上，不用再去长按菜单里找。
        Box(
            modifier = Modifier
                .padding(start = 4.dp)
                .size(28.dp)
                .clip(CircleShape)
                .clickable(enabled = !checking, onClick = onCheck),
            contentAlignment = Alignment.Center,
        ) {
            if (checking) {
                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp)
            } else {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "检查 ${app.displayName} 的更新",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/** 锁定栏：未锁定时提示跟随最新 Release，锁定后显示具体文件名。 */
@Composable
private fun LockRow(
    app: TrackedApp,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pin = app.pin
    val pinnedLabel = app.pinLabel ?: "跟随最新 Release"
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CatShape.all(12.dp))
            .background(catBlockColor())
            .clickable(onClick = onPickAsset)
            .padding(start = 12.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (pin != null) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
            contentDescription = null,
            tint = if (pin != null) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = pinnedLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 4.dp),
        )
        CatTextButton(
            text = if (pin != null) "解锁" else "锁定",
            onClick = if (pin != null) onUnlock else onPickAsset,
        )
    }
}
