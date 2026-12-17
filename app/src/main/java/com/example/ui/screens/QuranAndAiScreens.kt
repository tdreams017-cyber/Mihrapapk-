package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ai.OfflineTajweedGuide
import com.example.ai.StudioAssistantAction
import com.example.core.LocalStudioText
import com.example.data.quran.QuranSurah
import com.example.ui.components.*
import com.example.ui.navigation.StudioRoute
import com.example.ui.theme.*
import com.example.viewmodel.AsyncOperationState
import com.example.viewmodel.MihrabStudioViewModel

@Composable
fun QuranLibraryScreen(
    vm: MihrabStudioViewModel,
    onNavigate: (StudioRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val surahs by vm.surahs.collectAsState()
    val bookmarks by vm.bookmarks.collectAsState()
    val takes by vm.allTakes.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedSurah by remember { mutableStateOf<QuranSurah?>(null) }

    val filteredSurahs = remember(surahs, searchQuery) {
        if (searchQuery.isBlank()) surahs else {
            val q = searchQuery.trim().lowercase()
            surahs.filter {
                it.arabicName.contains(q) || it.englishName.lowercase().contains(q) || it.number.toString() == q
            }
        }
    }

    if (selectedSurah != null) {
        val s = selectedSurah!!
        val uthmaniPlain = remember(s) { s.ayahs.joinToString(" ") { it.uthmaniText } }
        val tajweedHighlights = remember(s) { OfflineTajweedGuide.scanUthmaniTextForTajweed(uthmaniPlain) }

        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
        ) {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { selectedSurah = null }) {
                            Text(t.pick("← جميع السور", "← All Surahs"))
                        }
                        Button(
                            onClick = {
                                vm.createNewProject(
                                    title = "${s.arabicName} - تسجيل استوديو",
                                    surahNumber = s.number,
                                    ayahFrom = 1,
                                    ayahTo = s.ayahs.size
                                )
                                onNavigate(StudioRoute.Record)
                            }
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(t.pick("سجّل هذه السورة", "Record Surah"))
                        }
                    }
                    Text(
                        text = "${s.arabicName} (${s.englishName}) — ${s.ayahs.size} آية",
                        style = MaterialTheme.typography.titleLarge,
                        color = GoldBright
                    )
                    Text(
                        text = t.pick("المصدر الموثوق: مصحف المدينة / تنزيل بالرسم العثماني", "Verified Source: Tanzil / AlQuran Uthmani Edition"),
                        style = MaterialTheme.typography.labelSmall,
                        color = SageMuted
                    )
                }
            }

            if (tajweedHighlights.isNotEmpty()) {
                item {
                    LuxuryStudioCard {
                        Text(t.pick("تنبيهات التجويد والوقف في هذه السورة", "Tajweed & Waqf Positions"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        tajweedHighlights.take(5).forEach { obs ->
                            Text("• [${obs.categoryAr}] ${obs.snippet}: ${obs.ruleExplanationAr}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            items(s.ayahs, key = { it.globalNumber }) { ayah ->
                val hasBookmark = bookmarks.any { it.surahNumber == s.number && it.ayahNumber == ayah.numberInSurah }
                LuxuryStudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "آية ${ayah.numberInSurah} • جزء ${ayah.juz} • صفحة ${ayah.page}",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldAntique
                        )
                        IconButton(
                            onClick = {
                                if (!hasBookmark) {
                                    vm.addQuranBookmark(s.number, ayah.numberInSurah, "REVIEW")
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (hasBookmark) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                contentDescription = "Bookmark",
                                tint = GoldBright
                            )
                        }
                    }
                    Text(
                        text = "${ayah.uthmaniText} ﴿${ayah.numberInSurah}﴾",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = AmiriFontFamily,
                            lineHeight = 38.sp
                        ),
                        color = IvoryText
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text(t.pick("ابحث في السور الـ 114...", "Search 114 Surahs...")) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("quran_search_input")
            )
        }
        if (bookmarks.isNotEmpty()) {
            item {
                LuxuryStudioCard(highlightGold = true) {
                    Text(t.pick("علامات الحفظ والمراجعة (${bookmarks.size})", "Review & Hifz Bookmarks"), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                    bookmarks.take(4).forEach { b ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("سورة ${b.surahNumber} : آية ${b.ayahNumber} (${b.tagType})", style = MaterialTheme.typography.bodyMedium)
                            IconButton(onClick = { vm.deleteQuranBookmark(b.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark", tint = CrimsonAlert)
                            }
                        }
                    }
                }
            }
        }
        items(filteredSurahs, key = { it.number }) { surah ->
            val takeCount = takes.count { it.surahNumber == surah.number }
            LuxuryStudioCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${surah.number}. ${surah.arabicName}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = AmiriFontFamily, fontSize = 19.sp),
                            color = GoldBright
                        )
                        Text(
                            text = "${surah.englishName} • ${surah.ayahs.size} ${t.pick("آية", "Ayahs")} • ${surah.revelationType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = SageMuted
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (takeCount > 0) {
                            StudioStatusPill("$takeCount rec", EmeraldBright)
                        }
                        Button(onClick = { selectedSurah = surah }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(t.pick("فتح", "Open"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun QuranAiScreen(
    vm: MihrabStudioViewModel,
    onNavigate: (StudioRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val t = LocalStudioText.current
    val settings by vm.settings.collectAsState()
    val takes by vm.allTakes.collectAsState()
    val activeTakeId by vm.activeTakeId.collectAsState()
    val reviewState by vm.aiReviewState.collectAsState()
    val assistantAction by vm.assistantReply.collectAsState()

    val selectedTake = takes.firstOrNull { it.id == activeTakeId } ?: takes.firstOrNull()
    var commandText by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        // Cloud AI Explicit Privacy & Consent Card
        item {
            LuxuryStudioCard(highlightGold = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MIHRAB QURAN AI", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                        Text(
                            text = t.pick(
                                "التحليل السحابي اختياري ويتطلب موافقتك قبل إرسال أي تلاوة. الفحص الصوتي وقواعد التجويد الأساسية تعمل محلياً.",
                                "Cloud AI is optional and requires your explicit consent before sending audio. Acoustic checks and Tajweed guides run locally."
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SageMuted
                        )
                    }
                    Switch(
                        checked = settings.cloudAiConsentGranted,
                        onCheckedChange = { vm.setCloudAiConsent(it) },
                        modifier = Modifier.testTag("cloud_ai_consent_switch")
                    )
                }
            }
        }

        // Select Take & Run Quran Recitation Review
        item {
            TakeSelectorCard(takes = takes, selectedTake = selectedTake, onSelect = { vm.selectTake(it.id) })
        }

        if (selectedTake != null) {
            item {
                Button(
                    onClick = { vm.runQuranAiReview(selectedTake) },
                    enabled = reviewState !is AsyncOperationState.Running,
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("run_quran_ai_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = GoldAntique, contentColor = ObsidianBlack)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(t.pick("مراجعة التلاوة مقارنةً بالرسم العثماني", "Review Recitation vs Uthmani Reference"))
                }
            }
        }

        when (val st = reviewState) {
            is AsyncOperationState.Running -> item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            is AsyncOperationState.Error -> item {
                LuxuryStudioCard {
                    Text(st.message, color = CrimsonAlert)
                }
            }
            is AsyncOperationState.Success -> {
                val res = st.data
                item {
                    LuxuryStudioCard(highlightGold = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${res.detectedSurah} (${res.detectedAyahRange})", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                            StudioStatusPill(
                                text = res.certaintyClassification,
                                color = when (res.certaintyClassification) {
                                    "CONFIRMED_BY_REFERENCE" -> CrimsonAlert
                                    "UNCERTAIN_AUDIO" -> AmberMeter
                                    else -> EmeraldBright
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(res.wordMatchSummary, style = MaterialTheme.typography.bodyLarge)
                        if (res.suspectedDeviations.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(t.pick("مواضع للمراجعة:", "Positions Needing Review:"), style = MaterialTheme.typography.labelLarge, color = AmberMeter)
                            res.suspectedDeviations.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(t.pick("ملاحظات التجويد:", "Tajweed Guidance:"), style = MaterialTheme.typography.labelLarge, color = EmeraldBright)
                        Text(res.tajweedFeedback, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(res.acousticNotes, style = MaterialTheme.typography.labelMedium, color = GoldAntique)
                        Spacer(Modifier.height(6.dp))
                        Text(res.disclaimer, style = MaterialTheme.typography.labelSmall, color = SageMuted)
                    }
                }
            }
            AsyncOperationState.Idle -> {}
        }

        // MIHRAB AI STUDIO ASSISTANT (Command Bar)
        item {
            LuxuryStudioCard {
                Text("MIHRAB AI STUDIO ASSISTANT", style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commandText,
                        onValueChange = { commandText = it },
                        label = { Text(t.pick("أمر الاستوديو (مثلاً: نظف الضوضاء)", "Studio Command")) },
                        modifier = Modifier.weight(1f).testTag("assistant_command_input")
                    )
                    IconButton(
                        onClick = {
                            if (commandText.isNotBlank()) {
                                vm.sendAssistantCommand(commandText)
                            }
                        },
                        modifier = Modifier.testTag("assistant_send_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send command", tint = GoldBright)
                    }
                }
                Spacer(Modifier.height(8.dp))
                val quickCommands = listOf(
                    "حلل هذا التسجيل",
                    "نظف الضوضاء",
                    "جهز نسخة أرشيفية",
                    "افحص ملفات المصحف الصوتي",
                    "اعرض السور غير المكتملة"
                )
                quickCommands.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { cmd ->
                            AssistChip(
                                onClick = {
                                    commandText = cmd
                                    vm.sendAssistantCommand(cmd)
                                },
                                label = { Text(cmd, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                assistantAction?.let { action ->
                    Spacer(Modifier.height(10.dp))
                    when (action) {
                        is StudioAssistantAction.ApplyPreset -> {
                            Text(t.pick("معاينة غير إتلافية جاهزة: ${action.presetName}", "Preview Ready: ${action.presetName}"), color = GoldBright)
                            Spacer(Modifier.height(6.dp))
                            Button(onClick = {
                                vm.updateDspConfig(action.config)
                                selectedTake?.let { vm.applyDspNonDestructive(it) }
                            }) {
                                Text(t.pick("اعتماد وتطبيق على التسجيل", "Approve & Apply Non-Destructively"))
                            }
                        }
                        is StudioAssistantAction.OpenSpectrum -> {
                            Button(onClick = { onNavigate(StudioRoute.Spectrum) }) {
                                Text(t.pick("فتح محلل الطيف والموجة الصوتية", "Open Spectrum & Clip Analyzer"))
                            }
                        }
                        is StudioAssistantAction.AnalyzeCurrentTake -> {
                            selectedTake?.let { vm.runQuranAiReview(it) }
                            Text(t.pick("جاري تحليل التسجيل الحالي...", "Analyzing active take..."), color = EmeraldBright)
                        }
                        is StudioAssistantAction.CheckMushafIntegrity -> {
                            val rep = vm.checkActiveMushafIntegrity()
                            Text(
                                t.pick(
                                    "فحص المصحف: ${rep.completedSurahs}/114 مكتملة | المفقودة: ${rep.missingSurahs.size} | المكررة: ${rep.duplicateSurahNumbers.size}",
                                    "Mushaf Integrity: ${rep.completedSurahs}/114 | Missing: ${rep.missingSurahs.size}"
                                ),
                                color = GoldBright
                            )
                        }
                        is StudioAssistantAction.ShowIncompleteSurahs -> {
                            val rep = vm.checkActiveMushafIntegrity()
                            Text(t.pick("السور غير المكتملة: ${rep.missingSurahs.take(15).joinToString()}", "Incomplete Surahs: ${rep.missingSurahs.take(15).joinToString()}"))
                        }
                        is StudioAssistantAction.CompareOriginalVsProcessed -> {
                            Button(onClick = { onNavigate(StudioRoute.Mastering) }) {
                                Text(t.pick("فتح مقارنة A/B في الماسترينغ", "Open A/B Comparison"))
                            }
                        }
                        is StudioAssistantAction.GenerateSessionReport -> {
                            Text(vm.buildProductionReportText(), style = MaterialTheme.typography.labelMedium)
                        }
                        is StudioAssistantAction.OpenProjectBySurah -> {
                            Button(onClick = { onNavigate(StudioRoute.Projects) }) {
                                Text(t.pick("فتح مشاريع سورة رقم ${action.surahNumber}", "Open Surah #${action.surahNumber} Project"))
                            }
                        }
                        is StudioAssistantAction.TextResponseOnly -> {
                            Text(action.reply, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }

        // 7 Classical Tajweed Modules
        item {
            Text(t.pick("وحدات مراجعة التجويد ومخارج الحروف", "Tajweed Reference Modules"), style = MaterialTheme.typography.titleLarge)
        }
        items(OfflineTajweedGuide.modules, key = { it.id }) { mod ->
            LuxuryStudioCard {
                Text(t.pick(mod.titleAr, mod.titleEn), style = MaterialTheme.typography.titleMedium, color = GoldBright)
                Spacer(Modifier.height(4.dp))
                Text(t.pick(mod.summaryAr, mod.summaryEn), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = mod.examples.joinToString("  •  "),
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = AmiriFontFamily, fontSize = 16.sp),
                    color = EmeraldGlow
                )
            }
        }
    }
}
