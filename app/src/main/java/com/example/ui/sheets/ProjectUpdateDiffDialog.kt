package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.project.ProjectDiffItem
import com.example.data.project.ProjectUpdateComparison
import com.example.ui.components.BidiLtrText
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Rose600

/**
 * Smart metadata diff dialog shown when importing a newer ZIP/folder over
 * an existing project, ensuring app name, package ID, versions, SDKs, and
 * permissions are cleanly updated instead of staying stale.
 */
@Composable
fun ProjectUpdateDiffDialog(
    comparison: ProjectUpdateComparison,
    onApplySelected: (List<ProjectDiffItem>) -> Unit,
    onUseAllNew: () -> Unit
) {
    val items = remember(comparison) {
        mutableStateListOf<ProjectDiffItem>().apply { addAll(comparison.items) }
    }

    AlertDialog(
        onDismissRequest = onUseAllNew,
        title = {
            Column {
                Text("تم رصد تحديث لبيانات التطبيق!", style = MaterialTheme.typography.titleMedium)
                Text(
                    "اختر القيم التي تريد تحديثها من النسخة الجديدة:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(items) { idx, item ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = item.useNew,
                                onCheckedChange = { checked ->
                                    items[idx] = item.copy(useNew = checked)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.labelAr, style = MaterialTheme.typography.labelMedium)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BidiLtrText(
                                        text = item.oldValue,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Rose600
                                    )
                                    Text("←", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    BidiLtrText(
                                        text = item.newValue,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Emerald700,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApplySelected(items.toList()) }) {
                Text("تطبيق المختار")
            }
        },
        dismissButton = {
            TextButton(onClick = onUseAllNew) {
                Text("اعتماد كل الجديد")
            }
        }
    )
}
