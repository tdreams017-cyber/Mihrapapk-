package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AudioDeviceInspector
import com.example.core.LocalStudioText
import com.example.data.local.ProjectStatus
import com.example.ui.components.*
import com.example.ui.navigation.StudioRoute
import com.example.ui.theme.*
import com.example.viewmodel.MihrabStudioViewModel
import java.io.File

private data class QuickModuleItem(
    val titleAr: String,
    val titleEn: String,
    val icon: ImageVector,
    val route: StudioRoute,
    val tag: String
)

@Composable
fun DashboardScreen(
    vm: MihrabStudioViewModel,
    onNavigate: (StudioRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val reciters by vm.reciters.collectAsState()
    val projects by vm.projects.collectAsState()
    val takes by vm.allTakes.collectAsState()
    val inputDevices by vm.inputDevices.collectAsState()
    val outputStatus by vm.outputMonitorStatus.collectAsState()
    val surahs by vm.surahs.collectAsState()

    var showNewProjectDialog by remember { mutableStateOf(false) }

    val totalDurationMs = remember(takes) { takes.sumOf { it.durationMs } }
    val recordingHours = remember(totalDurationMs) {
        String.format("%.2f h", totalDurationMs / 3_600_000.0)
    }
    val recordedSurahsCount = remember(takes) { takes.map { it.surahNumber }.distinct().size }
    val completedProjectsCount = remember(projects) {
        projects.count { it.status == ProjectStatus.APPROVED.name }
    }
    val inProductionCount = remember(projects) {
        projects.count { it.status != ProjectStatus.APPROVED.name && !it.isArchived }
    }
    val freeStorageGb = remember {
        val bytes = AudioDeviceInspector.getAvailableStorageBytes(context.filesDir)
        String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
    }

    val modules = remember {
        listOf(
            QuickModuleItem("بدء التسجيل", "Record Booth", Icons.Default.Mic, StudioRoute.Record, "mod_record"),
            QuickModuleItem("محرر المسارات", "Multitrack DAW", Icons.Default.GraphicEq, StudioRoute.Daw, "mod_daw"),
            QuickModuleItem("معالجة DSP", "DSP Lab", Icons.Default.Tune, StudioRoute.DspLab, "mod_dsp"),
            QuickModuleItem("الماسترينغ", "Mastering Lab", Icons.Default.Equalizer, StudioRoute.Mastering, "mod_mastering"),
            QuickModuleItem("فحص الغرفة", "Room Analyzer", Icons.Default.SpatialAudioOff, StudioRoute.RoomAnalyzer, "mod_room"),
            QuickModuleItem("محلل الطيف", "Spectrum FFT", Icons.Default.Analytics, StudioRoute.Spectrum, "mod_spectrum"),
            QuickModuleItem("المصحف الشريف", "Quran Library", Icons.AutoMirrored.Filled.MenuBook, StudioRoute.QuranLibrary, "mod_quran"),
            QuickModuleItem("الذكاء القرآني", "Quran AI", Icons.Default.AutoAwesome, StudioRoute.QuranAi, "mod_ai"),
            QuickModuleItem("إنتاج المصحف", "Mushaf Suite", Icons.Default.LibraryMusic, StudioRoute.Mushaf, "mod_mushaf"),
            QuickModuleItem("المشاريع", "Projects", Icons.Default.FolderSpecial, StudioRoute.Projects, "mod_projects"),
            QuickModuleItem("القراء", "Reciters", Icons.Default.Person, StudioRoute.Reciters, "mod_reciters"),
            QuickModuleItem("فريق الاستوديو", "Team & Roles", Icons.Default.Groups, StudioRoute.TeamRoles, "mod_team"),
            QuickModuleItem("مركز التصدير", "Export Center", Icons.Default.IosShare, StudioRoute.ExportCenter, "mod_export"),
            QuickModuleItem("التقارير", "Reports", Icons.Default.Assessment, StudioRoute.Reports, "mod_reports"),
            QuickModuleItem("الإعدادات", "Settings", Icons.Default.Settings, StudioRoute.Settings, "mod_settings")
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
    ) {
        // Crash recovery banner if an unfinalized session exists
        if (settings.pendingCrashRecoveryPath != null) {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = t.pick("تم العثور على جلسة تسجيل غير مكتملة", "Unfinished Recording Found"),
                                style = MaterialTheme.typography.titleMedium,
                                color = GoldBright
                            )
                            Text(
                                text = t.pick("يمكنك استرجاع الملف الصوتي المحفوظ تلقائياً دون فقدان.", "Recover the auto-saved WAV take safely."),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { vm.dismissRecovery() }) {
                                Text(t.pick("تجاهل", "Dismiss"))
                            }
                            Button(onClick = { vm.recoverCrashedRecording() }) {
                                Text(t.pick("استرجاع", "Recover"))
                            }
                        }
                    }
                }
            }
        }

        // Hero Luxury Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero),
                    contentDescription = t.brandTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    ObsidianBlack.copy(alpha = 0.92f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp)
                ) {
                    StudioStatusPill(
                        text = if (settings.multiUserTeamMode) settings.activeRole.let { if (t.isArabic) it.labelAr else it.labelEn }
                        else t.pick("وضع الاستوديو الفردي", "Solo Studio Mode"),
                        color = GoldBright
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = t.brandTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = IvoryText
                    )
                    Text(
                        text = t.brandSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GoldAntique
                    )
                }
            }
        }

        // Primary Action Bar: New Project + Quick Record
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { showNewProjectDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("dashboard_new_project_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldDeep,
                        contentColor = GoldBright
                    )
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t.pick("مشروع جديد", "New Project"))
                }
                Button(
                    onClick = { onNavigate(StudioRoute.Record) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("dashboard_start_record_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAntique,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = CrimsonAlert)
                    Spacer(Modifier.width(8.dp))
                    Text(t.pick("بدء التسجيل", "Start Session"), fontWeight = FontWeight.Bold)
                }
            }
        }

        // Telemetry Metrics Grid
        item {
            LuxuryStudioCard(highlightGold = true) {
                Text(
                    text = t.pick("مؤشرات الاستوديو المباشرة", "Studio Telemetry"),
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldBright
                )
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMetricBadge(t.pick("القراء", "Reciters"), reciters.size.toString(), Icons.Default.Person, modifier = Modifier.weight(1f))
                        StudioMetricBadge(t.pick("المشاريع", "Projects"), projects.size.toString(), Icons.Default.Folder, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMetricBadge(t.pick("ساعات التسجيل", "Rec Hours"), recordingHours, Icons.Default.Schedule, EmeraldBright, modifier = Modifier.weight(1f))
                        StudioMetricBadge(t.pick("السور المسجلة", "Surahs"), "$recordedSurahsCount/114", Icons.AutoMirrored.Filled.MenuBook, GoldBright, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMetricBadge(t.pick("مكتملة", "Approved"), completedProjectsCount.toString(), Icons.Default.Verified, EmeraldMeter, modifier = Modifier.weight(1f))
                        StudioMetricBadge(t.pick("قيد الإنتاج", "Active"), inProductionCount.toString(), Icons.Default.Engineering, AmberMeter, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioMetricBadge(t.pick("التخزين المتاح", "Storage"), freeStorageGb, Icons.Default.Storage, IvoryText, modifier = Modifier.weight(1f))
                        val primaryMic = inputDevices.firstOrNull()
                        StudioMetricBadge(
                            t.pick("حالة الميكروفون", "Mic Input"),
                            if (primaryMic?.isExternalUsb == true) "USB" else t.pick("جاهز", "Ready"),
                            Icons.Default.Mic,
                            EmeraldGlow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = t.pick(
                        "المراقبة الصوتية: ${if (outputStatus.hasHeadphonesOrExternalOut) "سماعات متصلة (${outputStatus.outputName})" else "سماعة الجهاز (صّل سماعات للمراقبة المباشرة)"}",
                        "Monitoring Output: ${outputStatus.outputName}"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Studio Modules Grid (all 15 destinations)
        item {
            Text(
                text = t.pick("أقسام الاستوديو الاحترافية", "Studio Modules"),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            val rows = modules.chunked(3)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { mod ->
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 86.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onNavigate(mod.route) }
                                    .testTag(mod.tag),
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldDeep),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = mod.icon,
                                            contentDescription = t.pick(mod.titleAr, mod.titleEn),
                                            tint = GoldBright,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = t.pick(mod.titleAr, mod.titleEn),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Recent Recording Sessions
        item {
            Text(
                text = t.pick("آخر جلسات التسجيل", "Recent Recording Sessions"),
                style = MaterialTheme.typography.titleLarge
            )
        }
        if (takes.isEmpty()) {
            item {
                StudioEmptyState(
                    icon = Icons.Default.MicNone,
                    title = t.pick("لا توجد تسجيلات بعد", "No Recordings Yet"),
                    subtitle = t.pick("اضغط على «بدء التسجيل» لالتقاط أول تلاوة بجودة WAV PCM.", "Tap Start Session to capture your first studio WAV take.")
                )
            }
        } else {
            items(takes.take(5), key = { it.id }) { take ->
                LuxuryStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(take.title, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                            Text(
                                text = "${formatDurationMs(take.durationMs)} • ${take.sampleRate / 1000}kHz/${take.bitDepth}-bit • ${String.format("%.1f", take.lufs)} LUFS",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldAntique
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    vm.selectTake(take.id)
                                    vm.player.play(File(take.filePath))
                                },
                                modifier = Modifier.testTag("play_take_${take.id}")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = EmeraldBright)
                            }
                            IconButton(
                                onClick = {
                                    vm.selectTake(take.id)
                                    onNavigate(StudioRoute.DspLab)
                                }
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = "Open DSP", tint = GoldBright)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewProjectDialog) {
        CreateProjectDialog(
            surahs = surahs.map { it.number to "${it.number}. ${it.arabicName}" },
            onDismiss = { showNewProjectDialog = false },
            onCreate = { title, surahNum, fromAyah, toAyah, notes ->
                vm.createNewProject(title, surahNum, fromAyah, toAyah, notes)
                showNewProjectDialog = false
            }
        )
    }
}

@Composable
fun CreateProjectDialog(
    surahs: List<Pair<Int, String>>,
    onDismiss: () -> Unit,
    onCreate: (String, Int, Int, Int, String) -> Unit
) {
    val t = LocalStudioText.current
    var title by remember { mutableStateOf("") }
    var surahNumber by remember { mutableStateOf(1) }
    var ayahFrom by remember { mutableStateOf("1") }
    var ayahTo by remember { mutableStateOf("7") }
    var notes by remember { mutableStateOf("") }
    var dropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.pick("إنشاء مشروع قرآني جديد", "New Quran Studio Project")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(t.pick("اسم المشروع", "Project Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_project_title_input")
                )
                Box {
                    OutlinedButton(
                        onClick = { dropdownExpanded = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        val label = surahs.firstOrNull { it.first == surahNumber }?.second ?: "Surah $surahNumber"
                        Text(label)
                    }
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        modifier = Modifier.heightIn(max = 280.dp)
                    ) {
                        surahs.forEach { (num, name) ->
                            DropdownMenuItem(
                                text = { Text(name) },
                                onClick = {
                                    surahNumber = num
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ayahFrom,
                        onValueChange = { ayahFrom = it.filter { c -> c.isDigit() } },
                        label = { Text(t.pick("من آية", "From Ayah")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ayahTo,
                        onValueChange = { ayahTo = it.filter { c -> c.isDigit() } },
                        label = { Text(t.pick("إلى آية", "To Ayah")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(t.pick("ملاحظات الإنتاج", "Notes")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val f = ayahFrom.toIntOrNull()?.coerceAtLeast(1) ?: 1
                    val to = ayahTo.toIntOrNull()?.coerceAtLeast(f) ?: f
                    val finalTitle = title.ifBlank { "تلاوة سورة $surahNumber ($f-$to)" }
                    onCreate(finalTitle, surahNumber, f, to, notes)
                },
                modifier = Modifier.testTag("confirm_create_project_btn")
            ) {
                Text(t.pick("إنشاء", "Create"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(t.pick("إلغاء", "Cancel"))
            }
        }
    )
}
