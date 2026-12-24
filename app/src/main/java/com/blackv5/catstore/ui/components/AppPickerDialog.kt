package com.blackv5.catstore.ui.components

import com.blackv5.catstore.ui.theme.CatShape

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CheckboxDefaults
import com.blackv5.catstore.ui.theme.catBlockColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel

/**
 * 全屏选择已安装应用。每行都带应用图标；已经入库的条目以「已勾选 + 已是库中」显示，
 * 但置灰不可点（重复导入没有意义），顶部可一键只看未导入的。
 */
@Composable
fun AppPickerDialog(state: StoreUiState, viewModel: StoreViewModel) {
    val importState = state.importState
    if (!importState.pickerOpen) return

    var onlyNew by remember { mutableStateOf(false) }
    val libraryPackages = remember(state.library) { state.library.map { it.packageName }.toSet() }
    val keyword = importState.visibleInstalled()
    val visible = if (onlyNew) keyword.filterNot { it.packageName in libraryPackages } else keyword
    val selectable = visible.filterNot { it.packageName in libraryPackages }.map { it.packageName }
    val allSelected = selectable.isNotEmpty() && selectable.all { it in importState.pickerDraft }
    val libraryCount = keyword.count { it.packageName in libraryPackages }

    Dialog(onDismissRequest = viewModel::closeAppPicker) {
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
                            text = "选择应用",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (libraryCount > 0) {
                                "已选 ${importState.pickerDraft.size} 个 · 另有 $libraryCount 个已入库（已勾选）"
                            } else {
                                "已选 ${importState.pickerDraft.size} 个 · 共 ${importState.installedApps.size} 个"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "关闭",
                        onClick = viewModel::closeAppPicker,
                    )
                }

                CatTextField(
                    value = importState.pickerFilter,
                    onValueChange = viewModel::setPickerFilter,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    placeholder = "搜索应用名称或包名",
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (importState.pickerFilter.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.setPickerFilter("") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "清空", modifier = Modifier.size(17.dp))
                            }
                        }
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatFilterChip(
                        label = "仅看未导入",
                        selected = onlyNew,
                        onClick = { onlyNew = !onlyNew },
                    )
                    Box(modifier = Modifier.weight(1f))
                    if (importState.installedLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        CatTextButton(
                            text = if (allSelected) "取消全选" else "全选",
                            onClick = {
                                val base = importState.pickerDraft
                                val next = if (allSelected) {
                                    base - selectable.toSet()
                                } else {
                                    base + selectable
                                }
                                viewModel.setPickerDraft(next)
                            },
                            enabled = selectable.isNotEmpty(),
                        )
                    }
                }

                if (visible.isEmpty()) {
                    Text(
                        text = if (importState.installedLoading) "正在读取已安装应用…" else "没有匹配的应用",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 14.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
                        items(items = visible, key = { it.packageName }) { app ->
                            val inLibrary = app.packageName in libraryPackages
                            // 已经在库里的条目直接显示成勾选状态：用户一眼能看出哪些导过了，
                            // 又因为没有可导入的东西，保持置灰不可点。
                            val checked = inLibrary || app.packageName in importState.pickerDraft
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(enabled = !inLibrary) {
                                        viewModel.togglePickerDraft(app.packageName)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                    enabled = !inLibrary,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.primary,
                                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                        uncheckedColor = MaterialTheme.colorScheme.outline,
                                    ),
                                )
                                PackageIcon(
                                    packageName = app.packageName,
                                    label = app.label,
                                    size = 36.dp,
                                )
                                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (inLibrary) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${app.packageName} · ${app.versionName ?: "—"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (inLibrary) {
                                    Box(modifier = Modifier.width(8.dp))
                                    StatusPill(
                                        text = "已在库",
                                        container = catBlockColor(),
                                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CatTextButton(text = "取消", onClick = viewModel::closeAppPicker)
                    CatPrimaryButton(
                        text = "确定（${importState.pickerDraft.size}）",
                        onClick = viewModel::confirmAppPicker,
                        modifier = Modifier.padding(start = 8.dp),
                        enabled = importState.pickerDraft.isNotEmpty(),
                    )
                }
            }
        }
        }
    }
}
