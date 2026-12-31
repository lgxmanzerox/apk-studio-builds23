package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Difference
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.ui.components.BidiLtrText
import com.example.ui.components.DiffViewerBox
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.Rose600
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GitScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onCloneRepo: () -> Unit,
    onInitLocal: () -> Unit,
    onPull: () -> Unit,
    onPush: () -> Unit,
    onFetch: () -> Unit,
    onStageToggle: (path: String, stage: Boolean) -> Unit,
    onStageAll: () -> Unit,
    onLoadDiff: (path: String) -> Unit,
    onClearDiff: () -> Unit,
    onCommit: (message: String) -> Unit,
    onCreateBranch: (String) -> Unit,
    onCheckoutBranch: (String) -> Unit,
    onMergeBranch: (String) -> Unit,
    onDeleteBranch: (String) -> Unit,
    onCreateTag: (String) -> Unit,
    onStashSave: () -> Unit,
    onStashPop: () -> Unit,
    onOpenRepoBrowser: () -> Unit,
    onOpenGitHelp: () -> Unit
) {
    val snap = state.gitSnapshot
    var subTab by remember { mutableIntStateOf(0) } // 0=Changes, 1=Branches, 2=Log, 3=Tools
    var commitMsg by remember { mutableStateOf("") }
    var showNewBranchDialog by remember { mutableStateOf(false) }
    var showNewTagDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "إدارة Git الكاملة (JGit)",
            subtitle = if (snap.isInitialized) "الفرع الحالي: ${snap.currentBranch}" else "استنساخ ومزامنة وفروع وDiff وسجل Commits",
            icon = Icons.Rounded.Source,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenGitHelp,
                        modifier = Modifier.testTag("git_help_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = "شرح Git للمبتدئين",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "تحديث حالة Git")
                    }
                }
            }
        )

        // Sync bar card
        StudioCard(contentPadding = PaddingValues(14.dp)) {
            if (state.prefs.selectedRepoFullName.isNotBlank()) {
                BidiLtrText(
                    text = state.prefs.selectedRepoFullName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onCloneRepo,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clone", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPull,
                    enabled = snap.isInitialized,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pull", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onPush,
                    enabled = snap.isInitialized,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Push", maxLines = 1)
                }
            }

            if (state.gitOutputLog.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    BidiLtrText(
                        text = state.gitOutputLog,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 3,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        if (!snap.isInitialized) {
            StudioCard {
                EmptyStateView(
                    icon = Icons.Rounded.Source,
                    title = "لا يوجد مستودع Git محلي نشط",
                    description = "اضغط Clone لاستنساخ المستودع المختار من GitHub، أو هيّئ Git محلياً داخل مشروعك المستورد.",
                    actionLabel = "تهيئة Git في المشروع الحالي",
                    onAction = onInitLocal
                )
            }
            if (state.isGitHubConnected && state.prefs.selectedRepoFullName.isNotBlank()) {
                OutlinedButton(
                    onClick = onOpenRepoBrowser,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.FolderDelete, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف مجلدات مباشرة في المستودع البعيد")
                }
            }
            return@Column
        }

        // Sub-navigation inside Git tab
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf("التعديلات", "الفروع", "السجل", "أدوات").forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4)
                ) {
                    Text(label, maxLines = 1, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        when (subTab) {
            0 -> {
                // Status, Diff & Commit
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("التغييرات (${snap.changes.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = onStageAll, enabled = snap.changes.isNotEmpty()) {
                            Text("Stage All")
                        }
                    }

                    if (snap.changes.isEmpty()) {
                        Text(
                            "شجرة العمل نظيفة — لا توجد تعديلات غير محفوظة.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    } else {
                        snap.changes.forEach { ch ->
                            val badgeKind = when (ch.status) {
                                "ADDED", "UNTRACKED" -> "success"
                                "DELETED" -> "error"
                                "CONFLICT" -> "warning"
                                else -> "info"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onLoadDiff(ch.path) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = ch.isStaged,
                                    onCheckedChange = { onStageToggle(ch.path, it) }
                                )
                                BidiLtrText(
                                    text = ch.path,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                StatusPill(ch.status.take(3), badgeKind)
                                IconButton(onClick = { onLoadDiff(ch.path) }) {
                                    Icon(Icons.Rounded.Difference, contentDescription = "عرض الفروقات", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                    OutlinedTextField(
                        value = commitMsg,
                        onValueChange = { commitMsg = it },
                        label = { Text("رسالة Commit") },
                        placeholder = { Text("تحديث الكود وإصلاح الأخطاء") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onCommit(commitMsg)
                            commitMsg = ""
                        },
                        enabled = snap.changes.any { it.isStaged },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("إنشاء Commit")
                    }
                }

                if (state.selectedDiffPath.isNotBlank()) {
                    StudioCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            BidiLtrText(
                                text = "Diff: ${state.selectedDiffPath}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearDiff) { Text("إغلاق") }
                        }
                        Spacer(Modifier.height(6.dp))
                        DiffViewerBox(diffText = state.selectedDiffText)
                    }
                }
            }

            1 -> {
                // Branches
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("الفروع (${snap.branches.size})", style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { showNewBranchDialog = true }) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("فرع جديد")
                        }
                    }
                    snap.branches.forEach { br ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (br.isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (br.isCurrent) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    BidiLtrText(
                                        text = br.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (br.isCurrent) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Text(
                                        when {
                                            br.isCurrent -> "الفرع الحالي"
                                            br.isRemote -> "فرع بعيد (Remote)"
                                            else -> "فرع محلي"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (!br.isCurrent && !br.isRemote) {
                                    TextButton(onClick = { onCheckoutBranch(br.name) }) { Text("انتقال") }
                                    IconButton(onClick = { onMergeBranch(br.name) }) {
                                        Icon(Icons.Rounded.CallMerge, contentDescription = "دمج مع الفرع الحالي")
                                    }
                                    IconButton(onClick = { onDeleteBranch(br.name) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "حذف الفرع", tint = Rose600)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Commit History Log
                StudioCard {
                    SectionHeader(title = "سجل التعديلات (${snap.commits.size})", icon = Icons.Rounded.History)
                    Spacer(Modifier.height(8.dp))
                    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
                    if (snap.commits.isEmpty()) {
                        Text("لا توجد Commits بعد.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        snap.commits.forEach { c ->
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        c.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    StatusPill(c.shortSha, "neutral")
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(c.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    BidiLtrText(fmt.format(Date(c.timestampMs)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                HorizontalDivider(modifier = Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }

            3 -> {
                // Fetch, Tags, Stash & Remote Folder Delete
                StudioCard {
                    Text("أدوات متقدمة (Fetch • Stash • Tags)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onFetch, shape = CircleShape, modifier = Modifier.weight(1f)) {
                            Text("Fetch")
                        }
                        OutlinedButton(onClick = onStashSave, shape = CircleShape, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Inventory2, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stash")
                        }
                        OutlinedButton(onClick = onStashPop, shape = CircleShape, modifier = Modifier.weight(1f)) {
                            Text("Pop")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("الوسوم (Tags: ${snap.tags.size})", style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { showNewTagDialog = true }) {
                            Icon(Icons.Rounded.LocalOffer, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tag جديد")
                        }
                    }
                    if (snap.tags.isNotEmpty()) {
                        Text(snap.tags.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    if (snap.stashes.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text("Stash المحفوظة:", style = MaterialTheme.typography.labelMedium)
                        snap.stashes.forEach { st ->
                            BidiLtrText(st, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onOpenRepoBrowser,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.FolderDelete, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("تصفح وحذف مجلدات المستودع البعيد")
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showNewBranchDialog) {
        var bName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewBranchDialog = false },
            title = { Text("إنشاء فرع جديد") },
            text = {
                OutlinedTextField(
                    value = bName,
                    onValueChange = { bName = it.replace(" ", "-") },
                    label = { Text("اسم الفرع (مثال: feature/auth)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    showNewBranchDialog = false
                    onCreateBranch(bName)
                }) { Text("إنشاء وانتقال") }
            },
            dismissButton = { TextButton(onClick = { showNewBranchDialog = false }) { Text("إلغاء") } }
        )
    }

    if (showNewTagDialog) {
        var tag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewTagDialog = false },
            title = { Text("إنشاء Tag جديد") },
            text = {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it.replace(" ", "-") },
                    label = { Text("اسم الوسم (مثال: v1.0.0)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    showNewTagDialog = false
                    onCreateTag(tag)
                }) { Text("إنشاء") }
            },
            dismissButton = { TextButton(onClick = { showNewTagDialog = false }) { Text("إلغاء") } }
        )
    }
}
