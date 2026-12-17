package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.AppLanguage
import com.example.core.LocalStudioText
import com.example.core.configureAppCheck
import com.example.ui.components.MihrabStudioTopBar
import com.example.ui.navigation.StudioRoute
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.MihrabStudioViewModel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory App Check configuration with launch intent before UI/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            MihrabStudioRoot()
        }
    }
}

private data class NavTabItem(
    val route: StudioRoute,
    val labelAr: String,
    val labelEn: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun MihrabStudioRoot(vm: MihrabStudioViewModel = viewModel()) {
    val settings by vm.settings.collectAsState()
    val toastMessage by vm.toastMessage.collectAsState()
    var showSplash by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        delay(950L)
        showSplash = false
    }

    MihrabStudioTheme(
        language = settings.language,
        darkTheme = settings.darkTheme
    ) {
        val t = LocalStudioText.current
        val navController = rememberNavController()
        val backEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backEntry?.destination?.route ?: StudioRoute.Dashboard.route
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(toastMessage) {
            val msg = toastMessage
            if (!msg.isNullOrBlank()) {
                snackbarHostState.showSnackbar(msg)
                vm.clearToast()
            }
        }

        val navTabs = remember {
            listOf(
                NavTabItem(StudioRoute.Dashboard, "الرئيسية", "Console", Icons.Default.Dashboard, "nav_dashboard"),
                NavTabItem(StudioRoute.Record, "التسجيل", "Record", Icons.Default.Mic, "nav_record"),
                NavTabItem(StudioRoute.DspLab, "المعالجة", "DSP Lab", Icons.Default.Tune, "nav_dsp"),
                NavTabItem(StudioRoute.Daw, "المحرر", "Tracks", Icons.Default.GraphicEq, "nav_daw"),
                NavTabItem(StudioRoute.QuranLibrary, "المصحف", "Quran", Icons.AutoMirrored.Filled.MenuBook, "nav_quran")
            )
        }

        fun navigateTo(dest: StudioRoute) {
            navController.navigate(dest.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        val isTopLevelTab = navTabs.any { it.route.route == currentRoute }
        val screenTitle = when (currentRoute) {
            StudioRoute.Dashboard.route -> t.brandTitle
            StudioRoute.Record.route -> t.pick("غرفة التسجيل الاحترافية", "Recording Studio")
            StudioRoute.RoomAnalyzer.route -> "AI Room Analyzer"
            StudioRoute.DspLab.route -> t.pick("مختبر معالجة الصوت DSP", "Audio DSP Lab")
            StudioRoute.Daw.route -> t.pick("محرر المسارات المتعددة", "Multitrack DAW")
            StudioRoute.Spectrum.route -> t.pick("المحلل الطيفي المتقدم", "Spectrum Analyzer")
            StudioRoute.QuranAi.route -> "MIHRAB QURAN AI"
            StudioRoute.Mushaf.route -> t.pick("إنتاج المصحف الصوتي", "Mushaf Production")
            StudioRoute.Mastering.route -> "MIHRAB MASTERING LAB"
            StudioRoute.QuranLibrary.route -> t.pick("مكتبة القرآن الكريم", "Quran Library")
            StudioRoute.Projects.route -> t.pick("المشاريع والأرشيف", "Projects & Archive")
            StudioRoute.Reciters.route -> t.pick("إدارة القراء", "Reciters")
            StudioRoute.TeamRoles.route -> t.pick("فريق الاستوديو والأدوار", "Team & Roles")
            StudioRoute.ExportCenter.route -> t.pick("مركز التصدير والنشر", "Export Center")
            StudioRoute.Reports.route -> t.pick("التقارير وسجل التعديلات", "Studio Reports")
            StudioRoute.Settings.route -> t.pick("الإعدادات ودليل الاستخدام", "Settings & Guide")
            else -> t.brandTitle
        }

        Box(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 720.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                        ) {
                            Spacer(Modifier.height(12.dp))
                            navTabs.forEach { tab ->
                                val selected = currentRoute == tab.route.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = t.pick(tab.labelAr, tab.labelEn)) },
                                    label = { Text(t.pick(tab.labelAr, tab.labelEn)) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            MihrabStudioTopBar(
                                title = screenTitle,
                                subtitle = if (currentRoute == StudioRoute.Dashboard.route) t.brandSubtitle else null,
                                onBack = if (!isTopLevelTab) {
                                    { navController.popBackStack() }
                                } else null,
                                actions = {
                                    IconButton(
                                        onClick = {
                                            val next = if (settings.language == AppLanguage.ARABIC) AppLanguage.ENGLISH else AppLanguage.ARABIC
                                            vm.setLanguage(next)
                                        },
                                        modifier = Modifier.testTag("toggle_lang_btn")
                                    ) {
                                        Icon(Icons.Default.Translate, contentDescription = "Toggle Language", tint = GoldBright)
                                    }
                                    IconButton(
                                        onClick = { navigateTo(StudioRoute.QuranAi) },
                                        modifier = Modifier.testTag("top_ai_btn")
                                    ) {
                                        Icon(Icons.Default.AutoAwesome, contentDescription = "Quran AI", tint = GoldBright)
                                    }
                                }
                            )
                        },
                        bottomBar = {
                            if (!useNavRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    navTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTo(tab.route) },
                                            icon = { Icon(tab.icon, contentDescription = t.pick(tab.labelAr, tab.labelEn)) },
                                            label = { Text(t.pick(tab.labelAr, tab.labelEn)) },
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = StudioRoute.Dashboard.route,
                                modifier = Modifier.widthIn(max = 880.dp).fillMaxSize()
                            ) {
                                composable(StudioRoute.Dashboard.route) {
                                    DashboardScreen(vm = vm, onNavigate = ::navigateTo)
                                }
                                composable(StudioRoute.Record.route) {
                                    RecordingStudioScreen(vm = vm, onNavigate = ::navigateTo)
                                }
                                composable(StudioRoute.RoomAnalyzer.route) {
                                    RoomAnalyzerScreen(vm = vm)
                                }
                                composable(StudioRoute.DspLab.route) {
                                    DspLabScreen(vm = vm)
                                }
                                composable(StudioRoute.Daw.route) {
                                    DawEditorScreen(vm = vm)
                                }
                                composable(StudioRoute.Spectrum.route) {
                                    SpectrumAnalyzerScreen(vm = vm)
                                }
                                composable(StudioRoute.QuranAi.route) {
                                    QuranAiScreen(vm = vm, onNavigate = ::navigateTo)
                                }
                                composable(StudioRoute.Mushaf.route) {
                                    MushafProductionScreen(vm = vm)
                                }
                                composable(StudioRoute.Mastering.route) {
                                    MasteringLabScreen(vm = vm)
                                }
                                composable(StudioRoute.QuranLibrary.route) {
                                    QuranLibraryScreen(vm = vm, onNavigate = ::navigateTo)
                                }
                                composable(StudioRoute.Projects.route) {
                                    ProjectsScreen(vm = vm)
                                }
                                composable(StudioRoute.Reciters.route) {
                                    RecitersAndTeamScreen(vm = vm, isTeamFocus = false)
                                }
                                composable(StudioRoute.TeamRoles.route) {
                                    RecitersAndTeamScreen(vm = vm, isTeamFocus = true)
                                }
                                composable(StudioRoute.ExportCenter.route) {
                                    ExportCenterScreen(vm = vm)
                                }
                                composable(StudioRoute.Reports.route) {
                                    ReportsAndSettingsScreen(vm = vm, isReportsMode = true)
                                }
                                composable(StudioRoute.Settings.route) {
                                    ReportsAndSettingsScreen(vm = vm, isReportsMode = false)
                                }
                            }
                        }
                    }
                }
            }

            // Luxury Branded Studio Splash Overlay
            AnimatedVisibility(
                visible = showSplash,
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(ObsidianBlack, EmeraldDeep, ObsidianBlack)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_mihrab_icon),
                            contentDescription = "Mihrab Studio Logo",
                            modifier = Modifier
                                .size(116.dp)
                                .clip(RoundedCornerShape(28.dp))
                        )
                        Text(
                            text = "مِحْرَاب | MIHRAB STUDIO",
                            style = MaterialTheme.typography.headlineMedium,
                            color = GoldBright
                        )
                        Text(
                            text = "صوتٌ نقيّ، وتلاوةٌ متقنة",
                            style = MaterialTheme.typography.bodyLarge,
                            color = IvoryText
                        )
                    }
                }
            }
        }
    }
}
