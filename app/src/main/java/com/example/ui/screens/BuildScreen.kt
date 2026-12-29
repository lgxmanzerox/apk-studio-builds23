package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.db.DefaultWorkflowTemplates
import com.example.data.db.WorkflowTemplateEntity
import com.example.data.github.ArtifactItem
import com.example.data.project.WebToApkConfig
import com.example.ui.components.BidiLtrText
import com.example.ui.components.CodeEditorBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.Rose600
import com.example.workers.ResumableDownloadWorker

@Composable
fun BuildScreen(
    state: MainUiState,
    onSetSubMode: (Int) -> Unit,
    onOpenGitHubSheet: () -> Unit,
    onLaunchCloudBuild: () -> Unit,
    onManualDispatch: () -> Unit,
    onSelectTemplate: (WorkflowTemplateEntity) -> Unit,
    onUpdateEditor: (name: String?, fileName: String?, yaml: String?) -> Unit,
    onAutoFixYaml: () -> Unit,
    onSaveTemplate: (asNew: Boolean) -> Unit,
    onSetDefaultTemplate: (Long) -> Unit,
    onAssignTemplateToRepo: (Long) -> Unit,
    onDeleteTemplate: (WorkflowTemplateEntity) -> Unit,
    onPushWorkflowOnly: () -> Unit,
    onRefreshRuns: () -> Unit,
    onInspectRun: (Long) -> Unit,
    onOpenJobLogs: (jobId: Long, name: String) -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onCancelRun: (Long) -> Unit,
    onDownloadArtifact: (repoFullName: String, runId: Long, artifact: ArtifactItem) -> Unit,
    onDownloadReleaseAsset: (repoFullName: String, name: String, url: String, size: Long) -> Unit,
    onDismissLogs: () -> Unit,
    onUpdateWebConfig: ((WebToApkConfig) -> WebToApkConfig) -> Unit,
    onPickWebZip: () -> Unit,
    onGenerateWebProject: (uploadAfter: Boolean) -> Unit,
    onExportWebProjectZip: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Clean non-truncated segmented toggle matching user requirement!
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = state.buildSubMode == 0,
                onClick = { onSetSubMode(0) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = { Icon(Icons.Rounded.CloudDone, null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("بناء GitHub", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }
            SegmentedButton(
                selected = state.buildSubMode == 1,
                onClick = { onSetSubMode(1) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.Language, null, modifier = Modifier.size(18.dp)) }
            ) {
                Text("Web إلى APK", maxLines = 1, style = MaterialTheme.typography.labelLarge)
            }
        }

        if (state.buildSubMode == 0) {
            GitHubBuildSection(
                state = state,
                onOpenGitHubSheet = onOpenGitHubSheet,
                onLaunchCloudBuild = onLaunchCloudBuild,
                onManualDispatch = onManualDispatch,
                onSelectTemplate = onSelectTemplate,
                onUpdateEditor = onUpdateEditor,
                onAutoFixYaml = onAutoFixYaml,
                onSaveTemplate = onSaveTemplate,
                onSetDefaultTemplate = onSetDefaultTemplate,
                onAssignTemplateToRepo = onAssignTemplateToRepo,
                onDeleteTemplate = onDeleteTemplate,
                onPushWorkflowOnly = onPushWorkflowOnly,
                onRefreshRuns = onRefreshRuns,
                onInspectRun = onInspectRun,
                onOpenJobLogs = onOpenJobLogs,
                onRerunWorkflow = onRerunWorkflow,
                onCancelRun = onCancelRun,
                onDownloadArtifact = onDownloadArtifact,
                onDownloadReleaseAsset = onDownloadReleaseAsset
            )
        } else {
            WebToApkSection(
                state = state,
                onUpdateWebConfig = onUpdateWebConfig,
                onPickWebZip = onPickWebZip,
                onGenerateWebProject = onGenerateWebProject,
                onExportWebProjectZip = onExportWebProjectZip
            )
        }

        Spacer(Modifier.height(12.dp))
    }

    if (state.showLogsDialog) {
        AlertDialog(
            onDismissRequest = onDismissLogs,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Terminal, null, tint = MaterialTheme.colorScheme.primary)
                    BidiLtrText(state.logsTitle, style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                if (state.isLoadingLogs) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        CodeEditorBox(
                            value = state.logsContent.ifBlank { "لا توجد Logs بعد." },
                            onValueChange = {},
                            readOnly = true,
                            minHeight = 200.dp
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismissLogs) { Text("إغلاق") } }
        )
    }
}

@Composable
private fun GitHubBuildSection(
    state: MainUiState,
    onOpenGitHubSheet: () -> Unit,
    onLaunchCloudBuild: () -> Unit,
    onManualDispatch: () -> Unit,
    onSelectTemplate: (WorkflowTemplateEntity) -> Unit,
    onUpdateEditor: (name: String?, fileName: String?, yaml: String?) -> Unit,
    onAutoFixYaml: () -> Unit,
    onSaveTemplate: (asNew: Boolean) -> Unit,
    onSetDefaultTemplate: (Long) -> Unit,
    onAssignTemplateToRepo: (Long) -> Unit,
    onDeleteTemplate: (WorkflowTemplateEntity) -> Unit,
    onPushWorkflowOnly: () -> Unit,
    onRefreshRuns: () -> Unit,
    onInspectRun: (Long) -> Unit,
    onOpenJobLogs: (jobId: Long, name: String) -> Unit,
    onRerunWorkflow: (Long) -> Unit,
    onCancelRun: (Long) -> Unit,
    onDownloadArtifact: (repoFullName: String, runId: Long, artifact: ArtifactItem) -> Unit,
    onDownloadReleaseAsset: (repoFullName: String, name: String, url: String, size: Long) -> Unit
) {
    // Offline banner without crashing or breaking the runs view
    if (state.isNetworkOffline) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = Amber100,
            border = BorderStroke(1.dp, Amber600.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.WifiOff, null, tint = Amber600)
                Text(
                    "انقطع الاتصال — ستُستأنف متابعة البناء والتنزيلات تلقائياً فور عودة الإنترنت.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Amber600
                )
            }
        }
    }

    // Connected account/repo card (with BiDi-safe identifiers!)
    StudioCard(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("البناء السحابي التلقائي عبر GitHub", style = MaterialTheme.typography.titleMedium)
                if (state.isGitHubConnected) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BidiLtrText(
                            text = "@${state.prefs.githubUsername}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BidiLtrText(
                            text = state.prefs.selectedRepoFullName.ifBlank { "اختر مستودعاً" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        "اربط حساب GitHub لبدء رفع وبناء ملفات APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(
                label = if (state.isGitHubConnected) "مرتبط" else "غير متصل",
                kind = if (state.isGitHubConnected) "success" else "warning"
            )
        }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onLaunchCloudBuild,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("launch_cloud_build_button")
        ) {
            Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("رفع وبناء APK تلقائياً عبر GitHub", maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenGitHubSheet,
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) {
                Text("تغيير المستودع", maxLines = 1)
            }
            OutlinedButton(
                onClick = onManualDispatch,
                enabled = state.isGitHubConnected && state.prefs.selectedRepoFullName.isNotBlank(),
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("تشغيل فقط", maxLines = 1)
            }
        }
    }

    // Persistent Workflow Templates Library + YAML Editor (the #1 missing feature requested!)
    StudioCard {
        SectionHeader(
            title = "مكتبة قوالب Workflow الدائمة",
            subtitle = "احفظ ملفات YAML المعدّلة وأعد استخدامها على أي بناء أو مستودع",
            icon = Icons.Rounded.Code
        )
        Spacer(Modifier.height(10.dp))

        // Saved templates horizontal chip picker
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.templates.forEach { tpl ->
                val isSelected = tpl.id == state.selectedTemplateId
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTemplate(tpl) },
                    leadingIcon = if (tpl.isDefault) {
                        { Icon(Icons.Rounded.Star, null, modifier = Modifier.size(16.dp)) }
                    } else null,
                    label = { Text(tpl.name, maxLines = 1) }
                )
            }
        }

        val currentTpl = state.templates.firstOrNull { it.id == state.selectedTemplateId }
        if (currentTpl != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onSetDefaultTemplate(currentTpl.id) }) {
                    Icon(
                        if (currentTpl.isDefault) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "تعيين كافتراضي",
                        tint = if (currentTpl.isDefault) Amber600 else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = { onAssignTemplateToRepo(currentTpl.id) }) {
                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ربط بالمستودع الحالي")
                }
                Spacer(Modifier.weight(1f))
                if (!currentTpl.isBuiltIn) {
                    IconButton(onClick = { onDeleteTemplate(currentTpl) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "حذف القالب", tint = Rose600)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.workflowEditorName,
                onValueChange = { onUpdateEditor(it, null, null) },
                label = { Text("اسم القالب") },
                singleLine = true,
                modifier = Modifier.weight(1.2f)
            )
            OutlinedTextField(
                value = state.workflowEditorFileName,
                onValueChange = { onUpdateEditor(null, it, null) },
                label = { Text("اسم الملف") },
                singleLine = true,
                modifier = Modifier.weight(0.9f)
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            "المتغيرات المدعومة: {{branch}} • {{java_version}} • {{gradle_task}}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val legacyIssues = remember(state.workflowEditorYaml) {
            DefaultWorkflowTemplates.detectLegacyIssues(state.workflowEditorYaml)
        }
        if (legacyIssues.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = Amber100,
                border = BorderStroke(1.dp, Amber600.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Amber600, modifier = Modifier.size(18.dp))
                        Text(
                            "تم رصد خطوات قديمة تسبب فشل البناء على GitHub:",
                            style = MaterialTheme.typography.labelLarge,
                            color = Amber600
                        )
                    }
                    legacyIssues.forEach { issue ->
                        Text(
                            "• $issue",
                            style = MaterialTheme.typography.bodySmall,
                            color = Amber600
                        )
                    }
                    Button(
                        onClick = onAutoFixYaml,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("auto_fix_workflow_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("إصلاح Workflow تلقائياً")
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .verticalScroll(rememberScrollState())
        ) {
            CodeEditorBox(
                value = state.workflowEditorYaml,
                onValueChange = { onUpdateEditor(null, null, it) },
                minHeight = 200.dp
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onSaveTemplate(false) },
                shape = CircleShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_workflow_template_button")
            ) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("حفظ التعديل", maxLines = 1)
            }
            OutlinedButton(
                onClick = { onSaveTemplate(true) },
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("حفظ كجديد", maxLines = 1)
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(
            onClick = onPushWorkflowOnly,
            enabled = state.isGitHubConnected && state.prefs.selectedRepoFullName.isNotBlank(),
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("رفع ملف Workflow فقط إلى المستودع")
        }
    }

    // Live Actions Runs & Releases
    StudioCard {
        SectionHeader(
            title = "متابعة البناء والـ Artifacts",
            subtitle = "تحديث تلقائي صامت يتحمّل انقطاع الشبكة",
            icon = Icons.Rounded.Terminal,
            trailing = {
                IconButton(onClick = onRefreshRuns) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "تحديث البناءات")
                }
            }
        )
        Spacer(Modifier.height(8.dp))

        if (state.isLoadingRuns && state.workflowRuns.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (state.workflowRuns.isEmpty()) {
            Text(
                "لا توجد عمليات بناء مسجّلة لهذا المستودع بعد.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        } else {
            state.workflowRuns.take(12).forEach { run ->
                val isSelected = run.id == state.selectedRunId
                val pillKind = when {
                    run.status != "completed" -> "info"
                    run.conclusion == "success" -> "success"
                    run.conclusion == "failure" -> "error"
                    else -> "warning"
                }
                val pillLabel = when {
                    run.status == "queued" -> "بالانتظار"
                    run.status == "in_progress" -> "قيد البناء"
                    run.conclusion == "success" -> "ناجح"
                    run.conclusion == "failure" -> "فشل"
                    run.conclusion == "cancelled" -> "ملغى"
                    else -> run.status.orEmpty()
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clickable { onInspectRun(run.id) }
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    run.displayTitle.ifBlank { run.name.orEmpty() },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                BidiLtrText(
                                    text = "#${run.runNumber} • ${run.headBranch.orEmpty()} • ${run.headSha.take(7)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(pillLabel, pillKind)
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (run.status != "completed") {
                                TextButton(onClick = { onCancelRun(run.id) }) {
                                    Icon(Icons.Rounded.Cancel, null, modifier = Modifier.size(16.dp), tint = Rose600)
                                    Spacer(Modifier.width(4.dp))
                                    Text("إلغاء", color = Rose600)
                                }
                            } else {
                                TextButton(onClick = { onRerunWorkflow(run.id) }) {
                                    Icon(Icons.Rounded.Replay, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إعادة")
                                }
                            }
                            TextButton(onClick = { onInspectRun(run.id) }) {
                                Text("عرض Logs و APK")
                            }
                        }

                        if (isSelected) {
                            HorizontalDivider()
                            state.selectedRunJobs.forEach { job ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    BidiLtrText(job.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onOpenJobLogs(job.id, job.name) }) {
                                        Text("عرض Log")
                                    }
                                }
                            }
                            state.selectedRunArtifacts.filter { !it.expired }.forEach { art ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        BidiLtrText(art.name, style = MaterialTheme.typography.labelLarge)
                                        Text(ResumableDownloadWorker.formatBytes(art.sizeInBytes), style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        onClick = { onDownloadArtifact(state.prefs.selectedRepoFullName, run.id, art) },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("تنزيل")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Direct APK Releases section
        val apkAssets = state.repoReleases.flatMap { rel ->
            rel.assets.filter { it.name.endsWith(".apk", true) }.map { rel.tagName to it }
        }
        if (apkAssets.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
            Text("ملفات APK المباشرة من Releases", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(6.dp))
            apkAssets.forEach { (tag, asset) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        BidiLtrText(asset.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        BidiLtrText("$tag • ${ResumableDownloadWorker.formatBytes(asset.size)}", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(
                        onClick = {
                            onDownloadReleaseAsset(state.prefs.selectedRepoFullName, asset.name, asset.browserDownloadUrl, asset.size)
                        },
                        shape = CircleShape
                    ) {
                        Text("تحميل")
                    }
                }
            }
        }
    }
}

@Composable
private fun WebToApkSection(
    state: MainUiState,
    onUpdateWebConfig: ((WebToApkConfig) -> WebToApkConfig) -> Unit,
    onPickWebZip: () -> Unit,
    onGenerateWebProject: (uploadAfter: Boolean) -> Unit,
    onExportWebProjectZip: () -> Unit
) {
    val cfg = state.webToApkConfig

    StudioCard {
        SectionHeader(
            title = "تحويل تطبيق Web إلى مشروع APK",
            subtitle = "يولّد مشروع Android WebView Kotlin/Gradle كاملاً على جهازك جاهزاً للبناء على GitHub أو التصدير كـ ZIP",
            icon = Icons.Rounded.Language
        )
        Spacer(Modifier.height(12.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = cfg.sourceMode == "URL",
                onClick = { onUpdateWebConfig { it.copy(sourceMode = "URL") } },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text("رابط موقع (URL)") }
            SegmentedButton(
                selected = cfg.sourceMode == "ZIP",
                onClick = { onUpdateWebConfig { it.copy(sourceMode = "ZIP") } },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) { Text("ملف ZIP (HTML/JS)") }
        }

        Spacer(Modifier.height(12.dp))
        if (cfg.sourceMode == "URL") {
            OutlinedTextField(
                value = cfg.targetUrl,
                onValueChange = { v -> onUpdateWebConfig { it.copy(targetUrl = v.trim()) } },
                label = { Text("رابط الموقع (https://...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedButton(
                onClick = onPickWebZip,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(cfg.localWebZipName.ifBlank { "اختر ملف ZIP يحتوي على index.html" })
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = cfg.appName,
            onValueChange = { v -> onUpdateWebConfig { it.copy(appName = v) } },
            label = { Text("اسم التطبيق") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = cfg.packageId,
            onValueChange = { v -> onUpdateWebConfig { it.copy(packageId = v.trim()) } },
            label = { Text("Package ID") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = cfg.versionName,
                onValueChange = { v -> onUpdateWebConfig { it.copy(versionName = v) } },
                label = { Text("Version Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = cfg.versionCode.toString(),
                onValueChange = { v -> onUpdateWebConfig { it.copy(versionCode = v.toIntOrNull() ?: 1) } },
                label = { Text("Version Code") },
                singleLine = true,
                modifier = Modifier.weight(0.8f)
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
        WebToggle("تفعيل JavaScript", cfg.enableJavaScript) { v -> onUpdateWebConfig { it.copy(enableJavaScript = v) } }
        WebToggle("تفعيل DOM Storage (localStorage)", cfg.enableDomStorage) { v -> onUpdateWebConfig { it.copy(enableDomStorage = v) } }
        WebToggle("السحب للتحديث (Pull to Refresh)", cfg.enablePullToRefresh) { v -> onUpdateWebConfig { it.copy(enablePullToRefresh = v) } }
        WebToggle("ملء الشاشة (Fullscreen)", cfg.fullscreenMode) { v -> onUpdateWebConfig { it.copy(fullscreenMode = v) } }
        WebToggle("التخزين المؤقت للعمل دون اتصال", cfg.offlineCache) { v -> onUpdateWebConfig { it.copy(offlineCache = v) } }
        WebToggle("فتح الروابط الخارجية بالمتصفح", cfg.allowExternalLinks) { v -> onUpdateWebConfig { it.copy(allowExternalLinks = v) } }
        WebToggle("السماح بروابط HTTP غير المشفرة", cfg.allowCleartextHttp) { v -> onUpdateWebConfig { it.copy(allowCleartextHttp = v) } }

        Spacer(Modifier.height(14.dp))
        Button(
            onClick = { onGenerateWebProject(true) },
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("generate_and_build_web_apk_button")
        ) {
            Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("توليد المشروع وبناء APK عبر GitHub")
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onGenerateWebProject(false) },
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) { Text("توليد فقط", maxLines = 1) }
            OutlinedButton(
                onClick = onExportWebProjectZip,
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) { Text("تصدير ZIP", maxLines = 1) }
        }
    }
}

@Composable
private fun WebToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
