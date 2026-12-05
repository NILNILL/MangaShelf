package com.mangashelf.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mangashelf.reader.data.UpdateInfo

/** New-version prompt; the checkbox skips this exact version until a newer one appears. */
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    currentVersion: String,
    onDownload: () -> Unit,
    onSkip: () -> Unit,
    onLater: () -> Unit,
) {
    var skip by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("发现新版本 ${info.version}") },
        text = {
            Column {
                Text(
                    text = "当前版本 $currentVersion → ${info.version}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = info.notes,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .heightIn(max = 220.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
                Spacer(Modifier.size(12.dp))
                Row(
                    modifier = Modifier.clickable { skip = !skip },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = skip,
                        onCheckedChange = { skip = it },
                    )
                    Text(
                        text = "跳过这个版本，等更新的版本再提示",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDownload) { Text("去下载") }
        },
        dismissButton = {
            TextButton(onClick = { if (skip) onSkip() else onLater() }) { Text("稍后") }
        },
    )
}
