package dev.catstore.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.catstore.ui.StoreUiState
import dev.catstore.ui.StoreViewModel

/**
 * Full selection dialog for installed apps. The import screen itself only shows what was picked,
 * so the list can stay short no matter how many apps the device has.
 */
@Composable
fun AppPickerDialog(state: StoreUiState, viewModel: StoreViewModel) {
    val importState = state.importState
    if (!importState.pickerOpen) return

    val visible = importState.visibleInstalled()

    Dialog(onDismissRequest = viewModel::closeAppPicker) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "选择应用",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "已选 ${importState.pickerDraft.size} 个 · 共 ${importState.installedApps.size} 个",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = viewModel::closeAppPicker) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }

                OutlinedTextField(
                    value = importState.pickerFilter,
                    onValueChange = viewModel::setPickerFilter,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (importState.pickerFilter.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setPickerFilter("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(17.dp))
                            }
                        }
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = viewModel::selectAllVisiblePicker) {
                        Text("全选 / 取消当前列表")
                    }
                    Box(modifier = Modifier.weight(1f))
                    if (importState.installedLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.togglePickerDraft(app.packageName) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = app.packageName in importState.pickerDraft,
                                    onCheckedChange = { viewModel.togglePickerDraft(app.packageName) },
                                )
                                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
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
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = viewModel::closeAppPicker) { Text("取消") }
                    TextButton(onClick = viewModel::confirmAppPicker) {
                        Text("确定（${importState.pickerDraft.size}）")
                    }
                }
            }
        }
    }
}
