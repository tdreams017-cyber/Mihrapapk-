package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.AppLanguage
import com.example.core.LocalStudioText
import com.example.data.local.*
import com.example.export.ExportFormat
import com.example.export.ExportSettings
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.AsyncOperationState
import com.example.viewmodel.MihrabStudioViewModel
import java.io.File

@Composable
fun MushafProductionScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val mushafs by vm.mushafs.collectAsState()
    val items by vm.activeMushafItems.collectAsState()
    val surahs by vm.surahs.collectAsState()
    val takes by vm.allTakes.collectAsState()

    var newMushafTitle by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var integrityText by remember { mutableStateOf<String?>(null) }

    val approvedCount = items.count { it.status == "APPROVED" && it.integrityPassed }
    val recordingCount = items.count { it.status == "RECORDING" }
    val reviewCount = items.count { it.status == "IN_REVIEW" }
    val reRecordCount = items.count { it.status == "NEEDS_RERECORD" }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            LuxuryStudioCard(highlightGold = true) {
                Text("COMPLETE QURAN AUDIO PRODUCTION", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newMushafTitle,
                        onValueChange = { newMushafTitle = it },
                        label = { Text(t.pick("اسم مشروع المصحف الكامل", "New Mushaf Title")) },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            vm.createMushaf(newMushafTitle.ifBlank { "المصحف المرتل - حفص" }, "حفص عن عاصم", -16f)
                            newMushafTitle = ""
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("create_mushaf_btn")
                    ) {
                        Text(t.pick("إنشاء", "Create"))
                    }
                }
                if (mushafs.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("${t.pick("المصحف النشط", "Active Mushaf")}: ${mushafs.first().title}", color = EmeraldBright)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { approvedCount / 114f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = t.pick(
                            "المعتمدة: $approvedCount/114 | قيد التسجيل: $recordingCount | للمراجعة: $reviewCount | إعادة تسجيل: $reRecordCount",
                            "Approved: $approvedCount/114 | Recording: $recordingCount | Review: $reviewCount | Re-record: $reRecordCount"
                        ),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            val rep = vm.checkActiveMushafIntegrity()
                            integrityText = t.pick(
                                "فحص السلامة: مكتمل ${rep.completedSurahs}/114 | مفقود ${rep.missingSurahs.size} | مكرر ${rep.duplicateSurahNumbers.size} | تالف ${rep.invalidFilesSurahs.size} | جاهز للنشر: ${if (rep.isReadyForFinalRelease) "نعم" else "لا"}",
                                "Integrity: ${rep.completedSurahs}/114 | Missing ${rep.missingSurahs.size} | Duplicates ${rep.duplicateSurahNumbers.size} | Invalid ${rep.invalidFilesSurahs.size}"
                            )
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(t.pick("فحص التسلسل والمقاطع المفقودة والمكررة", "Run 114-Surah Integrity Audit"))
                    }
                    integrityText?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, color = GoldBright, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        if (items.isNotEmpty()) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL", "PENDING", "RECORDING", "IN_REVIEW", "APPROVED", "NEEDS_RERECORD").forEach { f ->
                        FilterChip(
                            selected = filterStatus == f,
                            onClick = { filterStatus = f },
                            label = { Text(f.take(8), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
            val visible = items.filter { filterStatus == "ALL" || it.status == filterStatus }
            items(visible, key = { it.id }) { item ->
                val surahMeta = surahs.firstOrNull { it.number == item.surahNumber }
                val matchingTake = takes.firstOrNull { it.surahNumber == item.surahNumber }
                LuxuryStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${item.surahNumber}. ${surahMeta?.arabicName ?: "سورة ${item.surahNumber}"}", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                            Text("Status: ${item.status} • Validated: ${item.integrityPassed}", style = MaterialTheme.typography.labelSmall, color = SageMuted)
                        }
                        if (matchingTake != null) {
                            Button(
                                onClick = { vm.linkTakeToMushafSurah(item, matchingTake, "APPROVED") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(t.pick("اعتماد التسجيل", "Approve Take"))
                            }
                        } else {
                            StudioStatusPill(t.pick("بلا ملف صالح", "No Valid File"), AmberMeter)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectsScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val projects by vm.projects.collectAsState()
    val takes by vm.allTakes.collectAsState()
    var query by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }

    val filtered = remember(projects, query, showArchived) {
        projects.filter { p ->
            (showArchived || !p.isArchived) &&
                (query.isBlank() || p.title.contains(query, ignoreCase = true) || p.tags.contains(query, ignoreCase = true))
        }
    }
    val duplicateSurahProjects = remember(projects) {
        projects.groupBy { "${it.surahNumber}:${it.ayahFrom}-${it.ayahTo}" }.filterValues { it.size > 1 }.keys
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(t.pick("بحث في المشاريع والوسوم...", "Search projects & tags...")) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                FilterChip(selected = showArchived, onClick = { showArchived = !showArchived }, label = { Text(t.pick("عرض المؤرشف", "Show Archived")) })
                if (duplicateSurahProjects.isNotEmpty()) {
                    StudioStatusPill(t.pick("مشاريع متشابهة: ${duplicateSurahProjects.size}", "Duplicates: ${duplicateSurahProjects.size}"), AmberMeter)
                }
            }
        }
        items(filtered, key = { it.id }) { proj ->
            val takeCount = takes.count { it.projectId == proj.id }
            LuxuryStudioCard(highlightGold = proj.isFavorite) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(proj.title, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Text("سورة ${proj.surahNumber} (${proj.ayahFrom}-${proj.ayahTo}) • $takeCount تسجيلات • ${proj.status}", style = MaterialTheme.typography.labelSmall, color = SageMuted)
                    }
                    Row {
                        IconButton(onClick = { vm.toggleProjectFavorite(proj) }) {
                            Icon(if (proj.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = "Favorite", tint = GoldBright)
                        }
                        IconButton(onClick = { vm.toggleProjectArchive(proj) }) {
                            Icon(Icons.Default.Archive, contentDescription = "Archive", tint = SageMuted)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { vm.selectProject(proj.id); vm.showMessage("تم تفعيل المشروع: ${proj.title}") }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(t.pick("فتح", "Activate"))
                    }
                    OutlinedButton(onClick = { vm.updateProjectStatus(proj, ProjectStatus.APPROVED) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(t.pick("اعتماد", "Approve"))
                    }
                }
            }
        }
    }
}

@Composable
fun RecitersAndTeamScreen(
    vm: MihrabStudioViewModel,
    isTeamFocus: Boolean,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val settings by vm.settings.collectAsState()
    val reciters by vm.reciters.collectAsState()
    val engineers by vm.engineers.collectAsState()
    val takes by vm.allTakes.collectAsState()

    var recName by remember { mutableStateOf("") }
    var recBio by remember { mutableStateOf("") }
    var selectedAvatarUri by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        selectedAvatarUri = uri?.toString()
    }

    var engName by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(StudioRole.SOUND_ENGINEER) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            LuxuryStudioCard(highlightGold = true) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t.pick("وضع العمل المتعدد (فريق الاستوديو)", "Multi-User Studio Team Mode"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Text(t.pick("يمكن تعطيله للعمل في الوضع الفردي المباشر دون قيود أدوار.", "Disable for instant single-user solo mode."), style = MaterialTheme.typography.bodyMedium, color = SageMuted)
                    }
                    Switch(checked = settings.multiUserTeamMode, onCheckedChange = { vm.setTeamMode(it) })
                }
                if (settings.multiUserTeamMode) {
                    Spacer(Modifier.height(8.dp))
                    Text(t.pick("الدور النشط حالياً:", "Active Role:"), style = MaterialTheme.typography.labelLarge)
                    StudioRole.entries.forEach { role ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = settings.activeRole == role, onClick = { vm.setActiveRole(role) })
                            Column {
                                Text(t.pick(role.labelAr, role.labelEn))
                                Text(
                                    "Record=${role.canRecord} | Edit=${role.canEditAudio} | Approve=${role.canApproveFinal} | Archive=${role.canManageArchive}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SageMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!isTeamFocus) {
            item {
                LuxuryStudioCard {
                    Text(t.pick("إضافة ملف قارئ جديد", "Add Reciter Profile"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = recName, onValueChange = { recName = it }, label = { Text(t.pick("اسم القارئ", "Reciter Name")) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = recBio, onValueChange = { recBio = it }, label = { Text(t.pick("نبذة / الرواية", "Bio / Riwayah")) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text(t.pick("صورة اختيارية", "Pick Avatar")) }
                        Button(
                            onClick = {
                                if (recName.isNotBlank()) {
                                    vm.addReciter(recName, recBio, "حفص عن عاصم", selectedAvatarUri)
                                    recName = ""; recBio = ""; selectedAvatarUri = null
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text(t.pick("حفظ القارئ", "Save Reciter")) }
                    }
                }
            }
            items(reciters, key = { it.id }) { rec ->
                LuxuryStudioCard(highlightGold = rec.id == settings.activeReciterId) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (rec.avatarUri != null) {
                            AsyncImage(model = rec.avatarUri, contentDescription = rec.name, modifier = Modifier.size(48.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = rec.name, tint = GoldBright, modifier = Modifier.size(48.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.name, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                            Text("${rec.riwayah} • ${rec.bio}", style = MaterialTheme.typography.bodyMedium, color = SageMuted)
                        }
                        Button(onClick = { vm.setActiveReciter(rec.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (rec.id == settings.activeReciterId) t.pick("نشط", "Active") else t.pick("تحديد", "Select"))
                        }
                    }
                }
            }
        } else {
            item {
                LuxuryStudioCard {
                    Text(t.pick("إضافة مهندس أو مراجع قرآني", "Add Team Member"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = engName, onValueChange = { engName = it }, label = { Text(t.pick("الاسم", "Name")) }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (engName.isNotBlank()) {
                                vm.addEngineer(engName, "استوديو مِحْرَاب", selectedRole)
                                engName = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) { Text(t.pick("إضافة للفريق", "Add Member")) }
                }
            }
            items(engineers, key = { it.id }) { eng ->
                LuxuryStudioCard {
                    Text(eng.name, style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Text("${eng.specialty} • ${eng.role}", style = MaterialTheme.typography.bodyMedium, color = SageMuted)
                }
            }
        }

        // Protected Original Takes Vault
        item {
            Text(t.pick("خزنة التسجيلات الأصلية المحمية", "Protected Original Takes Vault"), style = MaterialTheme.typography.titleMedium)
        }
        items(takes, key = { it.id }) { tk ->
            var confirmDelete by remember { mutableStateOf(false) }
            LuxuryStudioCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tk.title, style = MaterialTheme.typography.titleMedium)
                        Text("${tk.takeType} • Locked=${tk.isOriginalLocked}", style = MaterialTheme.typography.labelSmall, color = SageMuted)
                    }
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete take", tint = CrimsonAlert)
                    }
                }
            }
            if (confirmDelete) {
                AlertDialog(
                    onDismissRequest = { confirmDelete = false },
                    title = { Text(t.pick("تأكيد حذف التسجيل", "Confirm Take Deletion")) },
                    text = { Text(t.pick("هل توافق صراحةً على حذف التسجيل: ${tk.title}؟ لا يمكن التراجع بعد الحذف.", "Explicitly approve deleting ${tk.title}?")) },
                    confirmButton = {
                        Button(onClick = {
                            vm.deleteTake(tk, explicitOriginalDeleteApproved = true)
                            confirmDelete = false
                        }) { Text(t.pick("أوافق على الحذف", "Approve Delete")) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmDelete = false }) { Text(t.pick("إلغاء", "Cancel")) }
                    }
                )
            }
        }
    }
}

@Composable
fun ExportCenterScreen(
    vm: MihrabStudioViewModel,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val context = LocalContext.current
    val takes by vm.allTakes.collectAsState()
    val activeTakeId by vm.activeTakeId.collectAsState()
    val exportState by vm.exportState.collectAsState()
    val exports by vm.exports.collectAsState()

    val selectedTake = takes.firstOrNull { it.id == activeTakeId } ?: takes.firstOrNull()
    var selectedFormat by remember { mutableStateOf(ExportFormat.WAV_PCM) }
    var sampleRate by remember { mutableStateOf(48000) }
    var bitDepth by remember { mutableStateOf(16) }
    var bitrateKbps by remember { mutableStateOf(256) }
    var channels by remember { mutableStateOf(1) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    val safCreateLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val src = pendingSaveFile
        if (uri != null && src != null) {
            vm.copyExportToSafUri(src, uri)
        }
        pendingSaveFile = null
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            TakeSelectorCard(takes = takes, selectedTake = selectedTake, onSelect = { vm.selectTake(it.id) })
        }

        item {
            LuxuryStudioCard(highlightGold = true) {
                Text(t.pick("صيغة التصدير الاحترافية", "Export Format & Integrity"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                ExportFormat.entries.forEach { fmt ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selectedFormat == fmt, onClick = { selectedFormat = fmt })
                        Text(t.pick(fmt.labelAr, fmt.labelEn), color = if (fmt.isLossless) EmeraldBright else IvoryText)
                    }
                }
                GoldHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(44100, 48000).forEach { sr ->
                        FilterChip(selected = sampleRate == sr, onClick = { sampleRate = sr }, label = { Text("${sr / 1000.0}kHz") })
                    }
                    FilterChip(selected = channels == 1, onClick = { channels = 1 }, label = { Text("Mono") })
                    FilterChip(selected = channels == 2, onClick = { channels = 2 }, label = { Text("Stereo") })
                }
                if (selectedFormat == ExportFormat.WAV_PCM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(16, 24).forEach { bd ->
                            FilterChip(selected = bitDepth == bd, onClick = { bitDepth = bd }, label = { Text("${bd}-bit") })
                        }
                    }
                } else if (!selectedFormat.isLossless) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(128, 192, 320).forEach { br ->
                            FilterChip(selected = bitrateKbps == br, onClick = { bitrateKbps = br }, label = { Text("$br kbps") })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (selectedTake != null) {
                    Button(
                        onClick = {
                            vm.exportTake(
                                selectedTake,
                                ExportSettings(
                                    format = selectedFormat,
                                    sampleRate = sampleRate,
                                    bitDepth = bitDepth,
                                    bitrateKbps = bitrateKbps,
                                    channels = channels,
                                    title = selectedTake.title
                                )
                            )
                        },
                        enabled = exportState !is AsyncOperationState.Running,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("export_run_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldAntique, contentColor = ObsidianBlack)
                    ) {
                        Text(t.pick("تصدير الملف الآن", "Export Audio File"))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { vm.exportStudioBackupZip() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(t.pick("تصدير حزمة أرشيفية كاملة + تقرير الإنتاج (ZIP)", "Export Full Studio Archive + Report (ZIP)"))
                }
            }
        }

        when (val st = exportState) {
            is AsyncOperationState.Running -> item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            is AsyncOperationState.Error -> item { Text(st.message, color = CrimsonAlert) }
            is AsyncOperationState.Success -> {
                item {
                    val file = File(st.data.filePath)
                    LuxuryStudioCard(highlightGold = true) {
                        Text("${t.pick("جاهز للمشاركة والحفظ", "Export Ready")}: ${file.name}", color = EmeraldBright)
                        Text("${st.data.fileSizeBytes / 1024} KB • ${st.data.format}", style = MaterialTheme.typography.labelMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val uri = vm.shareFileUri(file)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "*/*"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Share Export"))
                            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text(t.pick("مشاركة", "Share"))
                            }
                            OutlinedButton(onClick = {
                                pendingSaveFile = file
                                safCreateLauncher.launch(file.name)
                            }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                Text(t.pick("حفظ في الجهاز", "Save To Folder"))
                            }
                        }
                    }
                }
            }
            AsyncOperationState.Idle -> {}
        }

        items(exports, key = { it.id }) { ex ->
            LuxuryStudioCard {
                Text("${ex.format} • ${File(ex.filePath).name}", style = MaterialTheme.typography.titleMedium)
                Text("${ex.fileSizeBytes / 1024} KB • ${ex.sampleRate}Hz", style = MaterialTheme.typography.labelSmall, color = SageMuted)
            }
        }
    }
}

@Composable
fun ReportsAndSettingsScreen(
    vm: MihrabStudioViewModel,
    isReportsMode: Boolean,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val settings by vm.settings.collectAsState()
    val logs by vm.revisionLogs.collectAsState()
    val aiReports by vm.aiReports.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        if (isReportsMode) {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Text(t.pick("تقرير الإنتاج الشامل", "Studio Production Summary"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(6.dp))
                    Text(vm.buildProductionReportText(), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                Text(t.pick("تقارير مراجعة الذكاء الاصطناعي (${aiReports.size})", "AI Review History"), style = MaterialTheme.typography.titleMedium)
            }
            items(aiReports, key = { it.id }) { r ->
                LuxuryStudioCard {
                    Text("${r.detectedSurah} (${r.detectedAyahRange}) • ${r.certaintyClassification}", color = GoldBright)
                    Text(r.wordMatchSummary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                Text(t.pick("سجل التعديلات والأمان (${logs.size})", "Revision Audit Log"), style = MaterialTheme.typography.titleMedium)
            }
            items(logs.take(25), key = { it.id }) { lg ->
                LuxuryStudioCard {
                    Text("${lg.actorName} (${lg.actorRole}): ${lg.actionSummary}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Text(t.pick("إعدادات الاستوديو واللغة", "Studio Preferences & Language"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.language == AppLanguage.ARABIC,
                            onClick = { vm.setLanguage(AppLanguage.ARABIC) },
                            label = { Text("العربية (RTL)") },
                            modifier = Modifier.testTag("lang_ar_chip")
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.ENGLISH,
                            onClick = { vm.setLanguage(AppLanguage.ENGLISH) },
                            label = { Text("English (LTR)") },
                            modifier = Modifier.testTag("lang_en_chip")
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t.pick("الوضع الليلي الفاخر (Dark Luxury)", "Dark Luxury Studio Theme"))
                        Switch(checked = settings.darkTheme, onCheckedChange = { vm.setDarkTheme(it) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(t.pick("موافقة الذكاء الاصطناعي السحابي", "Cloud AI Explicit Consent"))
                        Switch(checked = settings.cloudAiConsentGranted, onCheckedChange = { vm.setCloudAiConsent(it) })
                    }
                }
            }
            item {
                LuxuryStudioCard {
                    Text(t.pick("دليل استخدام MIHRAB STUDIO", "Built-In Studio User Guide"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = t.pick(
                            "1. ابدأ بفحص الغرفة (AI Room Analyzer) والميكروفون.\n2. سجّل بصيغة WAV PCM غير مضغوطة — تبقى النسخة الأصلية محمية دائماً.\n3. نظّف الصوت وعالجه في مختبر DSP أو رتّب الآيات في محرر المسارات.\n4. راجع التلاوة عبر المكتبة العثمانية ووحدة MIHRAB QURAN AI.\n5. اعتمد الماستر بأحد القوالب المحافظة وصدّره بصيغة WAV أو FLAC أو MP3 أو M4A أو ZIP.",
                            "1. Run AI Room Analyzer and Mic Check.\n2. Capture uncompressed WAV PCM; originals are locked against accidental deletion.\n3. Process non-destructively in DSP Lab or arrange verses in Multitrack DAW.\n4. Review recitation against the verified Uthmani Mushaf & Tajweed guide.\n5. Master conservatively and export WAV, Lossless FLAC, MP3, M4A, or Archive ZIP."
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}
