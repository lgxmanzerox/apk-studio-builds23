package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.data.db.DownloadJobEntity
import com.example.ui.components.BidiLtrText
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.Rose600
import com.example.workers.ResumableDownloadWorker

@Composable
fun TransfersScreen(
    state: MainUiState,
    onPauseUpload: (String) -> Unit,
    onResumeUpload: (String) -> Unit,
    onDeleteUpload: (String) -> Unit,
    onPauseDownload: (String) -> Unit,
    onResumeDownload: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onShareDownloadedApk: (DownloadJobEntity) -> Unit
) {
    var mode by remember { mutableIntStateOf(0) } // 0=All, 1=Uploads, 2=Downloads

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "مدير الرفع والتنزيل المستأنف",
            subtitle = "WorkManager + HTTP Range — يكمل تلقائياً عند انقطاع الاتصال",
            icon = Icons.Rounded.SwapVert
        )

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == 0,
                onClick = { mode = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 3)
            ) { Text("الكل", maxLines = 1) }
            SegmentedButton(
                selected = mode == 1,
                onClick = { mode = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 3)
            ) { Text("الرفع (${state.uploadJobs.size})", maxLines = 1) }
            SegmentedButton(
                selected = mode == 2,
                onClick = { mode = 2 },
                shape = SegmentedButtonDefaults.itemShape(2, 3)
            ) { Text("التنزيلات (${state.downloadJobs.size})", maxLines = 1) }
        }

        val showUploads = mode == 0 || mode == 1
        val showDownloads = mode == 0 || mode == 2

        val hasAny = (showUploads && state.uploadJobs.isNotEmpty()) ||
            (showDownloads && state.downloadJobs.isNotEmpty())

        if (!hasAny) {
            StudioCard {
                EmptyStateView(
                    icon = Icons.Rounded.CloudDone,
                    title = "لا توجد عمليات رفع أو تنزيل حالياً",
                    description = "عند رفع مشروع ZIP كبير أو تنزيل APK بعد البناء، ستظهر هنا مع دعم الإيقاف والاستئناف التلقائي."
                )
            }
        }

        if (showUploads && state.uploadJobs.isNotEmpty()) {
            Text("عمليات الرفع القابلة للاستئناف", style = MaterialTheme.typography.titleSmall)
            state.uploadJobs.forEach { job ->
                val progress = if (job.totalFiles > 0) job.uploadedFiles.toFloat() / job.totalFiles else 0f
                val (label, kind) = statusPresentation(job.status)
                StudioCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CloudUpload, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                BidiLtrText(job.repoFullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${job.uploadedFiles} / ${job.totalFiles} ملف • ${ResumableDownloadWorker.formatBytes(job.uploadedBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(label, kind)
                    }

                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                    )

                    if (job.commitSha.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        BidiLtrText(
                            text = "Commit: ${job.commitSha.take(7)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (job.errorMessage.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            job.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Rose600
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (job.status) {
                            "RUNNING", "QUEUED" -> {
                                OutlinedButton(onClick = { onPauseUpload(job.id) }, shape = CircleShape) {
                                    Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إيقاف مؤقت")
                                }
                            }
                            "PAUSED", "WAITING_NETWORK", "FAILED" -> {
                                Button(onClick = { onResumeUpload(job.id) }, shape = CircleShape) {
                                    Icon(
                                        if (job.status == "FAILED") Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                                        null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (job.status == "FAILED") "إعادة الاستئناف" else "استئناف")
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDeleteUpload(job.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف المهمة", tint = Rose600)
                        }
                    }
                }
            }
        }

        if (showDownloads && state.downloadJobs.isNotEmpty()) {
            Text("تنزيلات APK والـ Artifacts", style = MaterialTheme.typography.titleSmall)
            state.downloadJobs.forEach { job ->
                val progress = if (job.totalBytes > 0) job.downloadedBytes.toFloat() / job.totalBytes else 0f
                val (label, kind) = statusPresentation(job.status)
                StudioCard(contentPadding = PaddingValues(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                BidiLtrText(
                                    text = job.artifactName.ifBlank { job.fileName },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${ResumableDownloadWorker.formatBytes(job.downloadedBytes)} / ${if (job.totalBytes > 0) ResumableDownloadWorker.formatBytes(job.totalBytes) else "..."}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        StatusPill(label, kind)
                    }

                    Spacer(Modifier.height(10.dp))
                    if (job.status == "EXTRACTING" || (job.status == "RUNNING" && job.totalBytes <= 0)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                        )
                    }

                    if (job.status == "COMPLETED") {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                        ) {
                            Text(
                                "تم الحفظ في مجلد التنزيلات: Download/APKStudio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (job.errorMessage.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(job.errorMessage, style = MaterialTheme.typography.bodySmall, color = Rose600)
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (job.status) {
                            "RUNNING", "QUEUED" -> {
                                OutlinedButton(onClick = { onPauseDownload(job.id) }, shape = CircleShape) {
                                    Icon(Icons.Rounded.Pause, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("إيقاف مؤقت")
                                }
                            }
                            "PAUSED", "WAITING_NETWORK", "FAILED" -> {
                                Button(onClick = { onResumeDownload(job.id) }, shape = CircleShape) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("استئناف التحميل")
                                }
                            }
                            "COMPLETED" -> {
                                Button(onClick = { onShareDownloadedApk(job) }, shape = CircleShape) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("مشاركة / فتح APK")
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { onDeleteDownload(job.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف التنزيل", tint = Rose600)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

private fun statusPresentation(status: String): Pair<String, String> = when (status) {
    "COMPLETED" -> "مكتمل" to "success"
    "RUNNING" -> "جاري" to "info"
    "QUEUED" -> "بالانتظار" to "info"
    "EXTRACTING" -> "فك الضغط" to "info"
    "WAITING_NETWORK" -> "بانتظار الشبكة" to "warning"
    "PAUSED" -> "متوقف مؤقتاً" to "warning"
    "FAILED" -> "فشل" to "error"
    "CANCELLED" -> "ملغى" to "neutral"
    else -> status to "neutral"
}
