package com.example.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.data.github.GitHubRepo
import com.example.ui.components.BidiLtrText
import com.example.ui.components.StatusPill
import com.example.ui.theme.Rose600

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubAccountSheet(
    state: MainUiState,
    onDismiss: () -> Unit,
    onConnectToken: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRefreshRepos: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onCreateRepo: (name: String, desc: String, isPrivate: Boolean, autoInit: Boolean) -> Unit,
    onUpdateRepo: (repo: GitHubRepo, name: String, desc: String, isPrivate: Boolean, branch: String) -> Unit,
    onDeleteRepo: (GitHubRepo) -> Unit,
    onBrowseRepo: (GitHubRepo) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tokenInput by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingRepo by remember { mutableStateOf<GitHubRepo?>(null) }
    var deletingRepo by remember { mutableStateOf<GitHubRepo?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet header matching APK Studio aesthetic
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isGitHubConnected) "حساب GitHub المرتبط" else "ربط حساب GitHub",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "لإنشاء وتعديل وحذف المستودعات وتشغيل GitHub Actions وجلب APK",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!state.isGitHubConnected) {
                // Login form with PAT
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "الصلاحيات المطلوبة في Token (Classic):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        BidiLtrText(
                            text = "repo • workflow • delete_repo",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "يُحفظ الرمز مشفّراً داخل Android Keystore على جهازك فقط.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Personal Access Token (ghp_...)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_token_input")
                )

                Button(
                    onClick = { onConnectToken(tokenInput) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("github_connect_button")
                ) {
                    Text("التحقق والربط بحساب GitHub")
                }
            } else {
                // Connected profile banner
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            BidiLtrText(
                                text = state.prefs.githubUsername.take(2).uppercase(),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.prefs.githubName.ifBlank { state.prefs.githubUsername },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            BidiLtrText(
                                text = "@${state.prefs.githubUsername}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        IconButton(onClick = onRefreshRepos) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث المستودعات")
                        }
                        OutlinedButton(
                            onClick = onDisconnect,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Rose600.copy(alpha = 0.45f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose600)
                        ) {
                            Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("فصل")
                        }
                    }
                }

                // Repo list header + New Repo CTA
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "مستودعات البناء السحابي (${state.repos.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("create_repo_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مستودع جديد")
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث عن مستودع...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )

                val filtered = remember(state.repos, searchQuery) {
                    if (searchQuery.isBlank()) state.repos
                    else state.repos.filter {
                        it.fullName.contains(searchQuery, true) ||
                            it.description.orEmpty().contains(searchQuery, true)
                    }
                }

                if (state.isLoadingRepos) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.id }) { repo ->
                            val isSelected = repo.fullName == state.prefs.selectedRepoFullName
                            var menuExpanded by remember { mutableStateOf(false) }

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectRepo(repo)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (repo.isPrivate) Icons.Rounded.Lock else Icons.Rounded.Public,
                                        contentDescription = if (repo.isPrivate) "مستودع خاص" else "مستودع عام",
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        BidiLtrText(
                                            text = repo.fullName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (repo.isPrivate) "خاص" else "عام",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            BidiLtrText(
                                                text = repo.defaultBranch,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "مختار",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات المستودع")
                                        }
                                        DropdownMenu(
                                            expanded = menuExpanded,
                                            onDismissRequest = { menuExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("تصفح وحذف المجلدات") },
                                                leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    onBrowseRepo(repo)
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("تعديل المستودع") },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    editingRepo = repo
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("حذف المستودع", color = Rose600) },
                                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Rose600) },
                                                onClick = {
                                                    menuExpanded = false
                                                    deletingRepo = repo
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var isPrivate by remember { mutableStateOf(true) }
        var autoInit by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("إنشاء مستودع GitHub جديد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("اسم المستودع (بالإنجليزية)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("الوصف (اختياري)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (isPrivate) "مستودع خاص (Private)" else "مستودع عام (Public)")
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("إنشاء README افتراضي (main)")
                        Switch(checked = autoInit, onCheckedChange = { autoInit = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    showCreateDialog = false
                    onCreateRepo(name, desc, isPrivate, autoInit)
                }) { Text("إنشاء") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("إلغاء") }
            }
        )
    }

    editingRepo?.let { repo ->
        var newName by remember(repo) { mutableStateOf(repo.name) }
        var newDesc by remember(repo) { mutableStateOf(repo.description.orEmpty()) }
        var isPrivate by remember(repo) { mutableStateOf(repo.isPrivate) }
        var branch by remember(repo) { mutableStateOf(repo.defaultBranch) }

        AlertDialog(
            onDismissRequest = { editingRepo = null },
            title = { Text("تعديل إعدادات المستودع") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("اسم المستودع") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("الوصف") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = branch,
                        onValueChange = { branch = it },
                        label = { Text("الفرع الافتراضي") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (isPrivate) "خاص (Private)" else "عام (Public)")
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    editingRepo = null
                    onUpdateRepo(repo, newName, newDesc, isPrivate, branch)
                }) { Text("حفظ التعديلات") }
            },
            dismissButton = {
                TextButton(onClick = { editingRepo = null }) { Text("إلغاء") }
            }
        )
    }

    deletingRepo?.let { repo ->
        var confirmText by remember(repo) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { deletingRepo = null },
            title = { Text("تأكيد حذف المستودع", color = Rose600) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("هذا الإجراء نهائي ولا يمكن التراجع عنه. اكتب اسم المستودع للتأكيد:")
                    BidiLtrText(
                        text = repo.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Rose600,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = confirmText,
                        onValueChange = { confirmText = it },
                        placeholder = { Text(repo.name) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        deletingRepo = null
                        onDeleteRepo(repo)
                    },
                    enabled = confirmText.trim() == repo.name,
                    colors = ButtonDefaults.buttonColors(containerColor = Rose600)
                ) { Text("حذف نهائياً") }
            },
            dismissButton = {
                TextButton(onClick = { deletingRepo = null }) { Text("إلغاء") }
            }
        )
    }
}
