package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.data.github.RepoContentItem
import com.example.ui.components.BidiLtrText
import com.example.ui.components.CodeEditorBox
import com.example.ui.theme.Amber600
import com.example.ui.theme.Rose600
import com.example.workers.ResumableDownloadWorker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoBrowserSheet(
    state: MainUiState,
    onDismiss: () -> Unit,
    onNavigatePath: (String) -> Unit,
    onPreviewFile: (RepoContentItem) -> Unit,
    onClosePreview: () -> Unit,
    onDeletePathAtomically: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmDelete by remember { mutableStateOf<RepoContentItem?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("متصفح المستودع وحذف المجلدات", style = MaterialTheme.typography.titleMedium)
                    BidiLtrText(
                        text = "${state.prefs.selectedRepoFullName}/${state.repoBrowserPath}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (state.repoBrowserPath.isNotBlank()) {
                    IconButton(onClick = {
                        val parent = state.repoBrowserPath.substringBeforeLast('/', "")
                        onNavigatePath(parent)
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "رجوع للمجلد الأعلى")
                    }
                }
                IconButton(onClick = { onNavigatePath(state.repoBrowserPath) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                }
            }

            if (state.repoFilePreviewTitle.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BidiLtrText(
                        text = state.repoFilePreviewTitle,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClosePreview) { Text("إغلاق المعاينة") }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    CodeEditorBox(
                        value = state.repoFilePreviewContent,
                        onValueChange = {},
                        readOnly = true,
                        minHeight = 200.dp
                    )
                }
            } else if (state.isLoadingBrowser) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (state.repoContents.isEmpty()) {
                Text(
                    text = "المجلد فارغ أو لم يُرفع إليه أي ملف بعد.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                Text(
                    text = "حذف أي مجلد يتم في Commit واحد سريع عبر Git Data API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.repoContents, key = { it.path }) { item ->
                        val isDir = item.type == "dir"
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isDir) onNavigatePath(item.path) else onPreviewFile(item)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isDir) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                    contentDescription = if (isDir) "مجلد" else "ملف",
                                    tint = if (isDir) Amber600 else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    BidiLtrText(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isDir) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Text(
                                        text = if (isDir) "مجلد — اضغط لفتحه" else ResumableDownloadWorker.formatBytes(item.size),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { confirmDelete = item }) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "حذف ${item.name}",
                                        tint = Rose600
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(if (item.type == "dir") "حذف المجلد بالكامل؟" else "حذف الملف؟", color = Rose600) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (item.type == "dir") {
                            "سيُحذف المجلد وجميع ملفاته من الفرع الحالي عبر Commit واحد."
                        } else {
                            "سيُحذف هذا الملف من الفرع الحالي عبر Commit واحد."
                        }
                    )
                    BidiLtrText(
                        text = item.path,
                        style = MaterialTheme.typography.titleSmall,
                        color = Rose600,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = null
                        onDeletePathAtomically(item.path)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Rose600)
                ) { Text("حذف الآن") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("إلغاء") }
            }
        )
    }
}
