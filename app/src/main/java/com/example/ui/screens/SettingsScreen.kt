package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.data.db.KeystoreRecordEntity
import com.example.data.project.ProjectConfig
import com.example.ui.components.BidiLtrText
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.Rose50
import com.example.ui.theme.Rose600

private val COMMON_PERMISSIONS = listOf(
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.CAMERA",
    "android.permission.RECORD_AUDIO",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.VIBRATE",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.WAKE_LOCK",
    "android.permission.NFC",
    "android.permission.BLUETOOTH_CONNECT"
)

private val SDK_OPTIONS = listOf(
    24 to "API 24 • Android 7.0 (Nougat)",
    26 to "API 26 • Android 8.0 (Oreo)",
    28 to "API 28 • Android 9.0 (Pie)",
    31 to "API 31 • Android 12",
    33 to "API 33 • Android 13",
    34 to "API 34 • Android 14",
    35 to "API 35 • Android 15",
    36 to "API 36 • Android 16",
    37 to "API 37 • Preview"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onUpdateConfig: ((ProjectConfig) -> ProjectConfig) -> Unit,
    onBumpVersionCode: () -> Unit,
    onGenerateKeystore: (cn: String, org: String, country: String, years: Int, alias: String, pass: String) -> Unit,
    onGenerateMissingKeystores: (cn: String, org: String, country: String, years: Int, alias: String, pass: String) -> Unit,
    onRequestImportKeystore: (alias: String, storePass: String, keyPass: String) -> Unit,
    onUploadKeystoreSecrets: (KeystoreRecordEntity) -> Unit,
    onExportKeystore: (KeystoreRecordEntity) -> Unit,
    onDeleteKeystore: (KeystoreRecordEntity) -> Unit,
    onSetTheme: (dark: Boolean, useSystem: Boolean) -> Unit,
    onSetAutoDownload: (Boolean) -> Unit,
    onGoToBuild: () -> Unit,
    onOpenHelp: () -> Unit
) {
    val cfg = state.projectConfig
    var customPerm by remember { mutableStateOf("") }
    var ksCn by remember(cfg.appName) { mutableStateOf(cfg.appName.ifBlank { "My App" }) }
    var ksOrg by remember { mutableStateOf("APK Studio Builder") }
    var ksCountry by remember { mutableStateOf("SA") }
    var ksYears by remember { mutableStateOf("25") }
    var ksAlias by remember { mutableStateOf("upload") }
    var ksPass by remember { mutableStateOf("") }
    var showImportKsDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeader(
            title = "إعدادات الحزمة والمستوى البرمجي",
            subtitle = "ضبط هوية التطبيق ومستويات SDK والصلاحيات والتوقيع الرقمي",
            icon = Icons.Rounded.Tune,
            trailing = {
                TextButton(onClick = onGoToBuild) {
                    Text("تجاوز للبناء")
                }
            }
        )

        // Identity & Build Mode card
        StudioCard {
            Text("هوية التطبيق ونوع البناء", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(10.dp))

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = cfg.buildMode == "DEBUG",
                    onClick = { onUpdateConfig { it.copy(buildMode = "DEBUG") } },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) { Text("Debug (تطوير)", maxLines = 1) }
                SegmentedButton(
                    selected = cfg.buildMode == "RELEASE",
                    onClick = { onUpdateConfig { it.copy(buildMode = "RELEASE") } },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) { Text("Release (إصدار)", maxLines = 1) }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = cfg.appName,
                onValueChange = { v -> onUpdateConfig { it.copy(appName = v) } },
                label = { Text("اسم التطبيق (App Name)") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = cfg.applicationId,
                onValueChange = { v -> onUpdateConfig { it.copy(applicationId = v.trim()) } },
                label = { Text("Application ID (Package Name)") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = cfg.versionName,
                    onValueChange = { v -> onUpdateConfig { it.copy(versionName = v) } },
                    label = { Text("Version Name") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cfg.versionCode.toString(),
                    onValueChange = { v -> onUpdateConfig { it.copy(versionCode = v.toIntOrNull() ?: 1) } },
                    label = { Text("Version Code") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(0.8f)
                )
                Button(
                    onClick = onBumpVersionCode,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("bump_version_button")
                ) {
                    Text("+1")
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = cfg.mainActivity,
                onValueChange = { v -> onUpdateConfig { it.copy(mainActivity = v) } },
                label = { Text("Main Activity") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // SDK Levels card with smart mismatch check (fixing the API 37 vs API 35 bug!)
        StudioCard {
            SectionHeader(title = "مستويات أندرويد (SDK Levels)", icon = Icons.Rounded.Smartphone)
            Spacer(Modifier.height(12.dp))

            SdkDropdown(
                label = "الحد الأدنى (minSdk)",
                selectedApi = cfg.minSdk,
                onSelect = { api -> onUpdateConfig { it.copy(minSdk = api) } }
            )
            Spacer(Modifier.height(10.dp))
            SdkDropdown(
                label = "الإصدار المستهدف (targetSdk)",
                selectedApi = cfg.targetSdk,
                onSelect = { api ->
                    onUpdateConfig {
                        it.copy(targetSdk = api, compileSdk = maxOf(it.compileSdk, api))
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            SdkDropdown(
                label = "إصدار التجميع (compileSdk)",
                selectedApi = cfg.compileSdk,
                onSelect = { api -> onUpdateConfig { it.copy(compileSdk = api) } }
            )

            if (cfg.hasSdkMismatch) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Amber100,
                    border = BorderStroke(1.dp, Amber600.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = Amber600)
                        Text(
                            "compileSdk (${cfg.compileSdk}) أقل من targetSdk (${cfg.targetSdk}) — يُفضّل مساواتهما لتجنب فشل البناء.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Amber600
                        )
                    }
                }
            }
        }

        // ABIs & Manifest Toggles
        StudioCard {
            SectionHeader(title = "المعماريات (ABIs) وخيارات Manifest", icon = Icons.Rounded.Memory)
            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86").forEach { abi ->
                    val selected = abi in cfg.selectedAbis
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateConfig { c ->
                                val next = c.selectedAbis.toMutableSet()
                                if (selected && next.size > 1) next.remove(abi) else next.add(abi)
                                c.copy(selectedAbis = next)
                            }
                        },
                        label = { BidiLtrText(abi, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SettingSwitchRow("دعم الاتجاه من اليمين لليسار (supportsRtl)", "موصى به للتطبيقات العربية", cfg.supportsRtl) { v ->
                onUpdateConfig { it.copy(supportsRtl = v) }
            }
            SettingSwitchRow("النسخ الاحتياطي التلقائي (allowBackup)", "السماح بنسخ بيانات التطبيق احتياطياً", cfg.allowBackup) { v ->
                onUpdateConfig { it.copy(allowBackup = v) }
            }
            SettingSwitchRow("اتصالات HTTP غير المشفرة", "السماح بـ http:// في بيئة التطوير", cfg.usesCleartextTraffic) { v ->
                onUpdateConfig { it.copy(usesCleartextTraffic = v) }
            }
        }

        // Permissions Card (cleanly aligned!)
        StudioCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("صلاحيات النظام (Uses-Permission)", style = MaterialTheme.typography.titleSmall)
                StatusPill("${cfg.permissions.size} مفعّلة", "info")
            }
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customPerm,
                    onValueChange = { customPerm = it },
                    placeholder = { Text("android.permission.BLUETOOTH") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val trimmed = customPerm.trim()
                        if (trimmed.isNotBlank() && trimmed !in cfg.permissions) {
                            onUpdateConfig { it.copy(permissions = it.permissions + trimmed) }
                            customPerm = ""
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("إضافة")
                }
            }

            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                COMMON_PERMISSIONS.forEach { perm ->
                    val shortName = perm.removePrefix("android.permission.")
                    val active = perm in cfg.permissions
                    FilterChip(
                        selected = active,
                        onClick = {
                            onUpdateConfig { c ->
                                val next = if (active) c.permissions - perm else c.permissions + perm
                                c.copy(permissions = next)
                            }
                        },
                        label = { BidiLtrText(shortName, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            val customList = cfg.permissions.filter { it !in COMMON_PERMISSIONS }
            if (customList.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                Text("صلاحيات مخصصة:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                customList.forEach { perm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BidiLtrText(
                            text = perm,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            onUpdateConfig { it.copy(permissions = it.permissions - perm) }
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "حذف $perm", tint = Rose600)
                        }
                    }
                }
            }
        }

        // Keystore Signing & GitHub Secrets Card
        StudioCard {
            SectionHeader(
                title = "شهادة التوقيع وملف Keystore",
                subtitle = "إضافة مفاتيح المشروع المفقودة أو توليد PKCS12 ورفعه كـ Secrets",
                icon = Icons.Rounded.Security,
                trailing = {
                    if (cfg.missingKeystores.isNotEmpty()) {
                        StatusPill("ناقص (${cfg.missingKeystores.size})", "error")
                    } else if (cfg.localDirPath.isNotBlank()) {
                        StatusPill("جاهز", "success")
                    }
                }
            )

            if (cfg.missingKeystores.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Rose50,
                    border = BorderStroke(1.dp, Rose600.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Rose600,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "ملفات Keystore مطلوبة من Gradle وغير موجودة:",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Rose600
                            )
                            BidiLtrText(
                                text = cfg.missingKeystores.joinToString(", "),
                                style = MaterialTheme.typography.labelMedium,
                                color = Rose600,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "بدونها سيفشل بناء GitHub بمهمة validateSigningDebug أو Release. اضغط الزر أدناه لإنشائها وإضافتها للمشروع فوراً.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Rose600
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "في وضع Debug (مطور) يتم التوقيع بملف debug.keystore القياسي (alias: androiddebugkey • pass: android). كما سيقوم التطبيق بتوليد أي Keystore ناقص تلقائياً عند البناء على GitHub.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = ksCn,
                    onValueChange = { ksCn = it },
                    label = { Text("الاسم العام (CN)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = ksAlias,
                    onValueChange = { ksAlias = it },
                    label = { Text("Alias") },
                    singleLine = true,
                    modifier = Modifier.weight(0.75f)
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = ksOrg,
                onValueChange = { ksOrg = it },
                label = { Text("المؤسسة (Organization)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = ksYears,
                    onValueChange = { ksYears = it },
                    label = { Text("الصلاحية (سنوات)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = ksCountry,
                    onValueChange = { ksCountry = it.take(2) },
                    label = { Text("الدولة (Country)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = ksPass,
                onValueChange = { ksPass = it },
                label = { Text("كلمة المرور (فارغ = توليد تلقائي قوي)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    onGenerateMissingKeystores(ksCn, ksOrg, ksCountry, ksYears.toIntOrNull() ?: 25, ksAlias, ksPass)
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("generate_missing_keystores_button")
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (cfg.missingKeystores.isNotEmpty()) {
                        "إنشاء وإضافة ملفات Keystore المفقودة للمشروع"
                    } else {
                        "إنشاء وإضافة debug.keystore و my-upload-key.jks للمشروع"
                    },
                    maxLines = 2
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    onGenerateKeystore(ksCn, ksOrg, ksCountry, ksYears.toIntOrNull() ?: 25, ksAlias, ksPass)
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("generate_keystore_button")
            ) {
                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إنشاء مفتاح PKCS12 جديد (لـ GitHub Secrets)")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showImportKsDialog = true },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("استيراد مفتاح (.jks / .p12) موجود")
            }

            if (state.keystores.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text("المفاتيح المحفوظة مشفّراً (${state.keystores.size})", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                state.keystores.forEach { rec ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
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
                                    Text(rec.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BidiLtrText(
                                        text = "${rec.storeType} • alias: ${rec.alias}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (rec.syncedRepoFullName.isNotBlank()) {
                                    StatusPill("مرفوع", "success")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onUploadKeystoreSecrets(rec) },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("رفع كـ Secrets", maxLines = 1)
                                }
                                IconButton(onClick = { onExportKeystore(rec) }) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = "تصدير نسخة احتياطية")
                                }
                                IconButton(onClick = { onDeleteKeystore(rec) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف المفتاح", tint = Rose600)
                                }
                            }
                        }
                    }
                }
            }
        }

        // App Preferences card
        StudioCard {
            SectionHeader(title = "تفضيلات التطبيق", icon = Icons.Rounded.DarkMode)
            Spacer(Modifier.height(10.dp))
            SettingSwitchRow(
                "التنزيل التلقائي لملف APK",
                "يبدأ تحميل الـ Artifact واستئنافه تلقائياً عند نجاح البناء",
                state.prefs.autoDownloadApk,
                onSetAutoDownload
            )
            SettingSwitchRow(
                "مظهر النظام التلقائي",
                "مطابقة الوضع الفاتح أو الداكن لجهازك",
                state.prefs.useSystemTheme
            ) { onSetTheme(state.prefs.darkTheme, it) }
            if (!state.prefs.useSystemTheme) {
                SettingSwitchRow(
                    "الوضع الداكن للمطورين",
                    "تفعيل الألوان الداكنة الزمردية",
                    state.prefs.darkTheme
                ) { onSetTheme(it, false) }
            }
            Spacer(Modifier.height(6.dp))
            Surface(
                onClick = onOpenHelp,
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("settings_help_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "دليل الاستخدام والتحديث و Git",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "شرح مبسّط خطوة بخطوة للمبتدئين مع البحث السريع",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Next step CTA
        Button(
            onClick = onGoToBuild,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
        ) {
            Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("الانتقال إلى خطوة البناء")
        }

        Spacer(Modifier.height(12.dp))
    }

    if (showImportKsDialog) {
        var impAlias by remember { mutableStateOf("upload") }
        var impStorePass by remember { mutableStateOf("") }
        var impKeyPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportKsDialog = false },
            title = { Text("بيانات المفتاح المستورد") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = impAlias, onValueChange = { impAlias = it }, label = { Text("Key Alias") }, singleLine = true)
                    OutlinedTextField(value = impStorePass, onValueChange = { impStorePass = it }, label = { Text("Store Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = impKeyPass, onValueChange = { impKeyPass = it }, label = { Text("Key Password (اختياري)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showImportKsDialog = false
                    onRequestImportKeystore(impAlias, impStorePass, impKeyPass)
                }) { Text("اختيار ملف Keystore") }
            },
            dismissButton = { TextButton(onClick = { showImportKsDialog = false }) { Text("إلغاء") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SdkDropdown(
    label: String,
    selectedApi: Int,
    onSelect: (Int) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val display = SDK_OPTIONS.firstOrNull { it.first == selectedApi }?.second ?: "API $selectedApi"

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            SDK_OPTIONS.forEach { (api, text) ->
                DropdownMenuItem(
                    text = { BidiLtrText(text, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        expanded = false
                        onSelect(api)
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
