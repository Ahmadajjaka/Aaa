package com.example.ui.screens

import android.app.PendingIntent
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.backup.BackupManager
import com.example.data.backup.CloudBackupItem
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.DigitStyle
import com.example.domain.model.PaperWidthMm
import com.example.domain.model.PrinterConnectionType
import com.example.domain.model.ProfitFormulaMode
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.BackofficeUiState
import com.example.ui.viewmodel.DashboardUiState
import com.example.ui.viewmodel.PendingDriveAction
import com.google.android.gms.auth.api.identity.Identity
import com.google.firebase.auth.FirebaseUser
import java.io.File

enum class MoreSubScreen {
    MENU, PARTIES_DEBTS, FINANCE_LEDGER, BACKUP_RESTORE, WORKERS_AUDIT, NOTIFICATIONS, SETTINGS
}

@Composable
fun MoreMenuScreen(
    session: ActiveSession,
    unreadNotifications: Int,
    onNavigateSub: (MoreSubScreen) -> Unit,
    onLockApp: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(session.user.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            if (session.role == UserRole.ADMIN) "المدير العام — صلاحيات كاملة" else "موظف مبيعات",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onLockApp, modifier = Modifier.testTag("more_lock_app_btn")) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "قفل")
                        Spacer(Modifier.width(4.dp))
                        Text("تبديل المستخدم")
                    }
                }
            }
        }

        item {
            MoreMenuRow(Icons.Filled.People, "الزبائن والموردون والديون", "كشوف الحساب وسقف الدين والدفعات الجزئية") {
                onNavigateSub(MoreSubScreen.PARTIES_DEBTS)
            }
        }
        if (session.role == UserRole.ADMIN || session.permissions.canViewReports) {
            item {
                MoreMenuRow(Icons.Filled.AccountBalanceWallet, "الحسابات والمصاريف وإغلاق الصندوق", "الميزانية المبسطة، المصاريف، السحوبات، رأس المال") {
                    onNavigateSub(MoreSubScreen.FINANCE_LEDGER)
                }
            }
        }
        item {
            MoreMenuRow(Icons.Filled.Notifications, "الإشعارات والتنبيهات ($unreadNotifications)", "تنبيهات نقص المخزون وسعر الصرف والنسخ") {
                onNavigateSub(MoreSubScreen.NOTIFICATIONS)
            }
        }
        if (session.role == UserRole.ADMIN) {
            item {
                MoreMenuRow(Icons.Filled.Backup, "النسخ الاحتياطي والاستعادة", "نسخ SQLite المحلي + Tigris Object Storage المشفر") {
                    onNavigateSub(MoreSubScreen.BACKUP_RESTORE)
                }
            }
            item {
                MoreMenuRow(Icons.Filled.ManageAccounts, "العمال والصلاحيات وسجل العمليات", "إدارة الموظفين ومراقبة Audit Log") {
                    onNavigateSub(MoreSubScreen.WORKERS_AUDIT)
                }
            }
            item {
                MoreMenuRow(Icons.Filled.Settings, "الإعدادات والطابعة والأمان", "تخصيص المتجر، الأرقام، الطابعة، PIN والبصمة") {
                    onNavigateSub(MoreSubScreen.SETTINGS)
                }
            }
        }
    }
}

@Composable
private fun MoreMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkersAndAuditScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onCreateWorker: (String, String, WorkerPermissions) -> Unit,
    onToggleActive: (String, Boolean) -> Unit,
    onDeleteWorker: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    var tab by remember { mutableIntStateOf(0) }
    var showAddWorker by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("العمال وسجل العمليات") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                }
            )
        },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(onClick = { showAddWorker = true }, containerColor = MaterialTheme.colorScheme.secondary) {
                    Icon(Icons.Filled.Add, contentDescription = "إضافة عامل")
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("الموظفون") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("سجل العمليات (Audit)") })
            }

            if (tab == 0) {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(uiState.users, key = { it.id }) { u ->
                        val isAdmin = u.role == UserRole.ADMIN.name
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(14.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (isAdmin) "مدير النظام (أحمد نوار المامو)" else if (u.isActive) "عامل نشط" else "عامل موقوف",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (!isAdmin) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Switch(checked = u.isActive, onCheckedChange = { onToggleActive(u.id, it) })
                                        IconButton(onClick = { onDeleteWorker(u.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "حذف العامل", tint = LocalMamoColors.current.loss)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.auditLogs, key = { it.id }) { log ->
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("${log.userName} — ${log.actionType}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    NumberFormatter.formatDateTime(log.createdAt, prefs.digitStyle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddWorker) {
        var name by remember { mutableStateOf("") }
        var pin by remember { mutableStateOf("") }
        var canSell by remember { mutableStateOf(true) }
        var canCost by remember { mutableStateOf(false) }
        var canProfit by remember { mutableStateOf(false) }
        var canEdit by remember { mutableStateOf(false) }
        var canCancel by remember { mutableStateOf(false) }
        var canReports by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddWorker = false },
            title = { Text("إضافة عامل جديد") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("اسم العامل *") })
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pin = it },
                        label = { Text("رمز PIN (4+ أرقام)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    PermissionRow("إنشاء فواتير بيع", canSell) { canSell = it }
                    PermissionRow("رؤية سعر الشراء", canCost) { canCost = it }
                    PermissionRow("رؤية الأرباح", canProfit) { canProfit = it }
                    PermissionRow("تعديل الأسعار", canEdit) { canEdit = it }
                    PermissionRow("إلغاء/تعديل الفواتير", canCancel) { canCancel = it }
                    PermissionRow("رؤية التقارير", canReports) { canReports = it }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && pin.length >= 4) {
                        onCreateWorker(
                            name,
                            pin,
                            WorkerPermissions(canSell, canCost, canProfit, canEdit, canCancel, canReports)
                        )
                        showAddWorker = false
                    }
                }) { Text("إنشاء العامل") }
            },
            dismissButton = { TextButton(onClick = { showAddWorker = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun PermissionRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupAndRestoreScreen(
    dashboardState: DashboardUiState,
    prefs: AppPreferences,
    firebaseUser: FirebaseUser?,
    isBusy: Boolean,
    backupManager: BackupManager,
    pendingDriveConsent: PendingIntent?,
    onBack: () -> Unit,
    onLinkGoogle: () -> Unit,
    onSaveBackendUrl: (String) -> Unit,
    onSetSafFolder: (android.net.Uri) -> Unit,
    onRunLocalBackup: () -> Unit,
    onRunCloudBackup: () -> Unit,
    onLoadCloudBackups: (Boolean) -> Unit,
    onDriveAction: (PendingDriveAction, Boolean) -> Unit,
    onDriveConsentResult: (String?, String?) -> Unit,
    onRestoreLocal: (File) -> Unit,
    onRestoreSafUri: (android.net.Uri) -> Unit,
    onRestoreCloud: (CloudBackupItem) -> Unit,
    onDeleteCloud: (CloudBackupItem) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val ext = LocalMamoColors.current

    var backendUrlInput by remember(prefs.tigrisBackendUrl) { mutableStateOf(prefs.tigrisBackendUrl) }
    var pendingRestoreItem by remember { mutableStateOf<CloudBackupItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<CloudBackupItem?>(null) }
    var pendingDriveRestoreItem by remember { mutableStateOf<CloudBackupItem?>(null) }
    var pendingDriveDeleteItem by remember { mutableStateOf<CloudBackupItem?>(null) }

    val driveConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        runCatching {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(result.data)
            authResult.accessToken
        }.onSuccess { token ->
            onDriveConsentResult(token, null)
        }.onFailure { err ->
            onDriveConsentResult(null, err.localizedMessage)
        }
    }

    LaunchedEffect(pendingDriveConsent) {
        pendingDriveConsent?.let { pi ->
            driveConsentLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSetSafFolder(uri)
        }
    }

    val fileRestorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onRestoreSafUri(uri)
    }

    LaunchedEffect(firebaseUser?.uid, prefs.tigrisBackendUrl) {
        if (firebaseUser != null && prefs.tigrisBackendUrl.isNotBlank()) {
            onLoadCloudBackups(false)
        }
        if (firebaseUser != null) {
            onDriveAction(PendingDriveAction.Load, false)
        }
    }

    val latestCloudItem = dashboardState.cloudBackups.firstOrNull()
    val lastCloudTimeText = when {
        latestCloudItem != null && latestCloudItem.updatedAt > 0 ->
            NumberFormatter.formatDateTime(latestCloudItem.updatedAt, prefs.digitStyle)
        dashboardState.sqliteHealth?.lastCloudBackupAt != null ->
            NumberFormatter.formatDateTime(dashboardState.sqliteHealth.lastCloudBackupAt, prefs.digitStyle)
        else -> "لا توجد بعد"
    }
    val lastCloudSizeKb = when {
        latestCloudItem != null -> "${(latestCloudItem.sizeBytes / 1024).coerceAtLeast(1)} KB"
        dashboardState.sqliteHealth?.lastCloudBackupSizeBytes != null ->
            "${(dashboardState.sqliteHealth.lastCloudBackupSizeBytes / 1024).coerceAtLeast(1)} KB"
        else -> "—"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("النسخ الاحتياطي والاستعادة") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy) {
                item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }

            // Tigris Connection & Metrics Summary Card
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("حالة الاتصال بـ Tigris Object Storage", fontWeight = FontWeight.Bold)
                            StatusPill(
                                label = if (dashboardState.tigrisConnected) "متصل" else "غير متصل",
                                containerColor = if (dashboardState.tigrisConnected) ext.profitContainer else ext.warningContainer,
                                contentColor = if (dashboardState.tigrisConnected) ext.profit else ext.warning
                            )
                        }
                        Text(
                            "الحالة: ${dashboardState.tigrisStatusLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "عدد النسخ السحابية: ${NumberFormatter.formatNumber(dashboardState.cloudBackups.size.toDouble(), 0, prefs.digitStyle)} / ${NumberFormatter.formatNumber(prefs.backupRetentionCount.toDouble(), 0, prefs.digitStyle)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                "آخر حجم: $lastCloudSizeKb",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Text(
                            "تاريخ آخر نسخة سحابية: $lastCloudTimeText",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (prefs.pendingCloudBackup) {
                            Text(
                                "يوجد نسخة بانتظار توفر الإنترنت للرفع التلقائي دون تكرار.",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.warning
                            )
                        }
                        dashboardState.lastUploadStatusMessage?.let { statusMsg ->
                            Text(
                                text = statusMsg,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (statusMsg.startsWith("فشل")) MaterialTheme.colorScheme.error else ext.profit
                            )
                        }
                    }
                }
            }

            // Backup Actions Card
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إنشاء نسخة احتياطية مشفرة (AES-256-GCM + VACUUM INTO)", fontWeight = FontWeight.Bold)
                        Text(
                            "النسخ المحلي يعمل 100% دون إنترنت. قبل أي استعادة يأخذ التطبيق نسخة أمان تلقائية ويتحقق من سلامة SQLite عبر PRAGMA integrity_check.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRunLocalBackup,
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_now_local_btn")
                            ) {
                                Icon(Icons.Filled.Backup, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخة محلية الآن")
                            }
                            Button(
                                onClick = onRunCloudBackup,
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("backup_now_tigris_btn")
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("نسخة Render الآن")
                            }
                        }
                        Button(
                            onClick = { onDriveAction(PendingDriveAction.Upload, true) },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("backup_now_drive_btn")
                        ) {
                            Icon(Icons.Filled.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("نسخة مشفرة إلى Google Drive الآن")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { folderPicker.launch(null) }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("تحديد مجلد خارجي")
                            }
                            OutlinedButton(onClick = { fileRestorePicker.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                                Text("استعادة من ملف")
                            }
                        }
                    }
                }
            }

            // Render Backend API Server URL Card (No secrets stored on client!)
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("إعداد رابط الخادم الآمن على Render", fontWeight = FontWeight.Bold)
                        Text(
                            "تتم جميع عمليات التخزين السحابي المشفر (Tigris) عبر خادم Node.js المستضاف على Render باستخدام روابط موقعة قصيرة الصلاحية دون حفظ أي مفاتيح سرية داخل التطبيق.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = backendUrlInput,
                            onValueChange = { backendUrlInput = it },
                            label = { Text("رابط خادم Render (مثال: https://mamo-tigris-backup-api.onrender.com)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("tigris_backend_url_input")
                        )
                        OutlinedButton(
                            onClick = { onSaveBackendUrl(backendUrlInput) },
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().testTag("tigris_backend_url_save_btn")
                        ) {
                            Text("حفظ رابط Render والاتصال")
                        }
                    }
                }
            }

            item { Text("النسخ المحلية المحفوظة (SQLite / SAF)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
            items(dashboardState.localBackupFiles) { file ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, fontWeight = FontWeight.SemiBold)
                            Text("${file.length() / 1024} KB • ${NumberFormatter.formatDateTime(file.lastModified(), prefs.digitStyle)}", style = MaterialTheme.typography.labelSmall)
                        }
                        Row {
                            IconButton(onClick = {
                                context.startActivity(Intent.createChooser(backupManager.buildShareBackupIntent(file), "مشاركة النسخة"))
                            }) { Icon(Icons.Filled.Share, contentDescription = "مشاركة") }
                            TextButton(onClick = { onRestoreLocal(file) }, enabled = !isBusy) { Text("استعادة") }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "النسخ المشفرة على Tigris (${dashboardState.cloudBackups.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (firebaseUser != null) {
                        TextButton(
                            onClick = { onLoadCloudBackups(true) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("tigris_refresh_list_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "تحديث القائمة")
                            Spacer(Modifier.width(4.dp))
                            Text("تحديث القائمة")
                        }
                    }
                }
            }
            if (firebaseUser == null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("النسخ السحابي غير مربوط بحساب Google بعد", fontWeight = FontWeight.SemiBold)
                            Text(
                                "اربط حساب Google للتحقق من هويتك على الخادم والوصول لنسخ Tigris المشفرة. النسخ المحلي يعمل دائماً دون إنترنت.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(onClick = onLinkGoogle) {
                                Icon(Icons.Filled.AccountCircle, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("ربط حساب Google")
                            }
                        }
                    }
                }
            } else if (dashboardState.cloudBackupError != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                Icons.Filled.WarningAmber,
                                contentDescription = "تنبيه التخزين السحابي",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = dashboardState.cloudBackupError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            } else if (dashboardState.cloudBackups.isEmpty()) {
                item { Text("لا توجد نسخ سحابية مرفوعة على Tigris حتى الآن.", style = MaterialTheme.typography.bodySmall) }
            } else {
                items(dashboardState.cloudBackups, key = { it.fullPath }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold)
                                val sizeKb = (item.sizeBytes / 1024).coerceAtLeast(1)
                                val dateStr = if (item.updatedAt > 0) {
                                    NumberFormatter.formatDateTime(item.updatedAt, prefs.digitStyle)
                                } else ""
                                Text("$sizeKb KB • $dateStr", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { pendingRestoreItem = item },
                                    enabled = !isBusy
                                ) {
                                    Text("استعادة")
                                }
                                IconButton(
                                    onClick = { pendingDeleteItem = item },
                                    enabled = !isBusy
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "حذف النسخة",
                                        tint = ext.loss
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Google Drive Backups Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "نسخ Google Drive المشفرة (${dashboardState.driveBackups.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (firebaseUser != null) {
                        TextButton(
                            onClick = { onDriveAction(PendingDriveAction.Load, true) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("drive_refresh_list_btn")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "تحديث Drive")
                            Spacer(Modifier.width(4.dp))
                            Text(if (dashboardState.driveAuthorized) "تحديث Drive" else "ربط Drive")
                        }
                    }
                }
            }

            if (firebaseUser == null) {
                item {
                    Text(
                        "اربط حساب Google أعلاه لتفعيل النسخ المشفر إلى Google Drive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (dashboardState.driveError != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                    ) {
                        Text(
                            text = dashboardState.driveError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else if (dashboardState.driveBackups.isEmpty()) {
                item {
                    Text(
                        if (dashboardState.driveAuthorized) "لا توجد نسخ مرفوعة على Google Drive حتى الآن."
                        else "اضغط «ربط Drive» أو «نسخة مشفرة إلى Google Drive الآن» لمنح الصلاحية لمرة واحدة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(dashboardState.driveBackups, key = { "gdrive_${it.fullPath}" }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, fontWeight = FontWeight.SemiBold)
                                val sizeKb = (item.sizeBytes / 1024).coerceAtLeast(1)
                                val dateStr = if (item.updatedAt > 0) {
                                    NumberFormatter.formatDateTime(item.updatedAt, prefs.digitStyle)
                                } else ""
                                Text("Google Drive • $sizeKb KB • $dateStr", style = MaterialTheme.typography.labelSmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(
                                    onClick = { pendingDriveRestoreItem = item },
                                    enabled = !isBusy
                                ) { Text("استعادة") }
                                IconButton(
                                    onClick = { pendingDriveDeleteItem = item },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف من Drive", tint = ext.loss)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRestoreItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRestoreItem = null },
            title = { Text("تأكيد الاستعادة من Tigris") },
            text = {
                Text("سيتم أخذ نسخة أمان تلقائية أولاً ثم تنزيل وفك تشفير (${item.name}) والتحقق من سلامة SQLite قبل استبدال قاعدة البيانات. هل تريد المتابعة؟")
            },
            confirmButton = {
                Button(onClick = {
                    pendingRestoreItem = null
                    onRestoreCloud(item)
                }) { Text("استعادة الآن") }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreItem = null }) { Text("إلغاء") }
            }
        )
    }

    pendingDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("حذف النسخة السحابية") },
            text = { Text("هل أنت متأكد من حذف (${item.name}) نهائياً من Tigris Object Storage؟") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteItem = null
                        onDeleteCloud(item)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) { Text("إلغاء") }
            }
        )
    }

    pendingDriveRestoreItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDriveRestoreItem = null },
            title = { Text("تأكيد الاستعادة من Google Drive") },
            text = {
                Text("سيتم أخذ نسخة أمان تلقائية أولاً ثم تنزيل وفك تشفير (${item.name}) من Google Drive والتحقق من سلامة SQLite. هل تريد المتابعة؟")
            },
            confirmButton = {
                Button(onClick = {
                    pendingDriveRestoreItem = null
                    onDriveAction(PendingDriveAction.Restore(item), true)
                }) { Text("استعادة الآن") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDriveRestoreItem = null }) { Text("إلغاء") }
            }
        )
    }

    pendingDriveDeleteItem?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDriveDeleteItem = null },
            title = { Text("حذف النسخة من Google Drive") },
            text = { Text("هل أنت متأكد من حذف (${item.name}) من مجلد النسخ الاحتياطي في Google Drive؟") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDriveDeleteItem = null
                        onDriveAction(PendingDriveAction.Delete(item), true)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.loss)
                ) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDriveDeleteItem = null }) { Text("إلغاء") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    uiState: BackofficeUiState,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الإشعارات والتنبيهات") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                },
                actions = {
                    TextButton(onClick = onMarkAllRead) { Text("تعليم الكل كمقروء") }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.notifications, key = { it.id }) { n ->
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { onMarkRead(n.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(n.title, fontWeight = if (n.isRead) FontWeight.Normal else FontWeight.Bold)
                        Text(n.message, style = MaterialTheme.typography.bodySmall)
                        Text(NumberFormatter.formatDateTime(n.createdAt, prefs.digitStyle), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: AppPreferences,
    firebaseUser: FirebaseUser?,
    onBack: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDigitStyleChange: (DigitStyle) -> Unit,
    onProfitModeChange: (ProfitFormulaMode) -> Unit,
    onSaveStoreProfile: (String, String, String, String, String) -> Unit,
    onSavePrinter: (PrinterConnectionType, String, String, PaperWidthMm) -> Unit,
    onTestPrinter: () -> Unit,
    onLinkGoogle: () -> Unit,
    onUpdateAdminPin: (String, Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    var storeName by remember(prefs) { mutableStateOf(prefs.storeName) }
    var storeSub by remember(prefs) { mutableStateOf(prefs.storeSubtitle) }
    var storePhone by remember(prefs) { mutableStateOf(prefs.storePhone) }
    var storeAddr by remember(prefs) { mutableStateOf(prefs.storeAddress) }
    var footer by remember(prefs) { mutableStateOf(prefs.invoiceFooter) }

    var printerType by remember(prefs) { mutableStateOf(prefs.printerType) }
    var printerAddr by remember(prefs) { mutableStateOf(prefs.printerAddress) }
    var paperWidth by remember(prefs) { mutableStateOf(prefs.printerPaperWidth) }
    var newPin by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الإعدادات") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع") }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Appearance & Numbers
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المظهر والأرقام ونسبة الربح", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = prefs.themeMode == ThemeMode.SYSTEM, onClick = { onThemeChange(ThemeMode.SYSTEM) }, label = { Text("النظام") })
                        FilterChip(selected = prefs.themeMode == ThemeMode.LIGHT, onClick = { onThemeChange(ThemeMode.LIGHT) }, label = { Text("نهاري") })
                        FilterChip(selected = prefs.themeMode == ThemeMode.DARK, onClick = { onThemeChange(ThemeMode.DARK) }, label = { Text("داكن") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = prefs.digitStyle == DigitStyle.ENGLISH, onClick = { onDigitStyleChange(DigitStyle.ENGLISH) }, label = { Text("أرقام 123") })
                        FilterChip(selected = prefs.digitStyle == DigitStyle.ARABIC, onClick = { onDigitStyleChange(DigitStyle.ARABIC) }, label = { Text("أرقام ١٢٣") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = prefs.profitFormulaMode == ProfitFormulaMode.MARKUP_ON_COST,
                            onClick = { onProfitModeChange(ProfitFormulaMode.MARKUP_ON_COST) },
                            label = { Text("ربح على التكلفة") }
                        )
                        FilterChip(
                            selected = prefs.profitFormulaMode == ProfitFormulaMode.MARGIN_ON_SALE,
                            onClick = { onProfitModeChange(ProfitFormulaMode.MARGIN_ON_SALE) },
                            label = { Text("هامش على المبيع") }
                        )
                    }
                }
            }

            // Store Profile
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("بيانات المتجر والفاتورة", fontWeight = FontWeight.Bold)
                    OutlinedTextField(value = storeName, onValueChange = { storeName = it }, label = { Text("اسم المتجر") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storeSub, onValueChange = { storeSub = it }, label = { Text("الإدارة") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storePhone, onValueChange = { storePhone = it }, label = { Text("الهاتف") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = storeAddr, onValueChange = { storeAddr = it }, label = { Text("العنوان") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text("السطر الختامي للفاتورة") }, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { onSaveStoreProfile(storeName, storeSub, storePhone, storeAddr, footer) }) {
                        Text("حفظ بيانات المتجر")
                    }
                }
            }

            // Thermal Printer
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("إعدادات الطابعة الحرارية (ESC/POS)", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = printerType == PrinterConnectionType.BLUETOOTH, onClick = { printerType = PrinterConnectionType.BLUETOOTH }, label = { Text("بلوتوث") })
                        FilterChip(selected = printerType == PrinterConnectionType.WIFI, onClick = { printerType = PrinterConnectionType.WIFI }, label = { Text("Wi-Fi") })
                        FilterChip(selected = printerType == PrinterConnectionType.USB, onClick = { printerType = PrinterConnectionType.USB }, label = { Text("USB") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_58, onClick = { paperWidth = PaperWidthMm.MM_58 }, label = { Text("58mm") })
                        FilterChip(selected = paperWidth == PaperWidthMm.MM_80, onClick = { paperWidth = PaperWidthMm.MM_80 }, label = { Text("80mm") })
                    }
                    OutlinedTextField(
                        value = printerAddr,
                        onValueChange = { printerAddr = it },
                        label = { Text(if (printerType == PrinterConnectionType.WIFI) "IP الطابعة (مثال 192.168.1.50:9100)" else "عنوان MAC للبلوتوث") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSavePrinter(printerType, printerAddr, "Thermal", paperWidth) }, modifier = Modifier.weight(1f)) {
                            Text("حفظ الطابعة")
                        }
                        OutlinedButton(onClick = onTestPrinter, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Print, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("اختبار")
                        }
                    }
                }
            }

            // Security & Firebase Account
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الأمان وحساب النسخ السحابي", fontWeight = FontWeight.Bold)
                    Text(
                        if (firebaseUser != null) "حساب Google المربوط: ${firebaseUser.email ?: firebaseUser.uid}" else "لم يتم ربط حساب Google بعد",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(onClick = onLinkGoogle) { Text("ربط / تغيير حساب Google") }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                        label = { Text("تغيير رمز PIN للمدير (اتركه فارغاً للإبقاء)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(onClick = {
                        onUpdateAdminPin(newPin, true)
                        newPin = ""
                    }) { Text("تحديث الأمان") }
                }
            }
        }
    }
}
