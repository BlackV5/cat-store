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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.blackv5.catstore.ui.theme.catBlockColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.blackv5.catstore.domain.AssetIdentity
import com.blackv5.catstore.domain.AssetPicker
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel

/**
 * Lists every APK of every release so the user picks the file instead of guessing which one a
 * "lock" button would choose. The picker highlights the asset that is locked right now.
 */
@Composable
fun AssetPickerDialog(state: StoreUiState, viewModel: StoreViewModel) {
    val picker = state.assetPicker ?: return

    Dialog(onDismissRequest = viewModel::closeAssetPicker) {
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
                            text = "选择要锁定的文件",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${picker.appName} · ${picker.owner}/${picker.repo}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        onClick = viewModel::closeAssetPicker,
                    )
                }

                Text(
                    text = "锁定后，后续更新只下载这个文件；标有「不兼容本机」的文件无法在本机安装。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
                )

                val error = picker.error
                if (picker.loading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                        picker.releases.forEach { release ->
                            item(key = "release-${release.id}") {
                                Text(
                                    text = release.tag,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                )
                            }
                            items(items = release.assets, key = { "${release.id}-${it.id}" }) { asset ->
                                val locked = picker.currentKey != null &&
                                    picker.currentKey == AssetIdentity.stableKey(asset.name)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.pickAsset(release, asset) }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = asset.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            modifier = Modifier.padding(top = 2.dp),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = formatBytes(asset.size),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            val abi = AssetIdentity.abiOf(asset.name)
                                            abi?.let {
                                                StatusPill(
                                                    text = it,
                                                    container = catBlockColor(),
                                                    content = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            val fits = abi == null || picker.deviceAbis.isEmpty() ||
                                                AssetPicker.isCompatible(asset.name, picker.deviceAbis)
                                            if (!fits) {
                                                StatusPill(
                                                    text = "不兼容本机",
                                                    container = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                                    content = MaterialTheme.colorScheme.error,
                                                )
                                            }
                                            if (locked) {
                                                Text(
                                                    text = "当前锁定",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                    if (locked) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    CatTextButton(text = "取消", onClick = viewModel::closeAssetPicker)
                }
            }
        }
        }
    }
}
