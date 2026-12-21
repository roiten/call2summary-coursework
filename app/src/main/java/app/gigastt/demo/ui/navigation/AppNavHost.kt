package app.gigastt.demo.ui.navigation

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.gigastt.demo.App
import app.gigastt.demo.presentation.AppViewModelFactory
import app.gigastt.demo.presentation.DetailViewModel
import app.gigastt.demo.presentation.MainTab
import app.gigastt.demo.presentation.MainViewModel
import app.gigastt.demo.ui.components.AppLogo
import app.gigastt.demo.ui.components.BodyMd
import app.gigastt.demo.ui.components.BottomNav
import app.gigastt.demo.ui.components.LabelSm
import app.gigastt.demo.ui.components.rememberFolderPicker
import app.gigastt.demo.ui.screens.AboutScreen
import app.gigastt.demo.ui.screens.BackgroundScreen
import app.gigastt.demo.ui.screens.ConsentScreen
import app.gigastt.demo.ui.screens.DetailScreen
import app.gigastt.demo.ui.screens.FavouritesScreen
import app.gigastt.demo.ui.screens.FolderScreen
import app.gigastt.demo.ui.screens.FolderSettingsScreen
import app.gigastt.demo.ui.screens.LicenseDetailScreen
import app.gigastt.demo.ui.screens.LicensesScreen
import app.gigastt.demo.ui.screens.ModelsScreen
import app.gigastt.demo.ui.screens.PrivacyScreen
import app.gigastt.demo.ui.screens.RecordingsScreen
import app.gigastt.demo.ui.screens.SettingsScreen
import app.gigastt.demo.ui.screens.WelcomeScreen
import app.gigastt.demo.ui.theme.HarmonyBlue
import app.gigastt.demo.ui.theme.HarmonyCanvas
import app.gigastt.demo.ui.theme.HarmonyOnSurfaceVariant

object Routes {
    const val WELCOME = "onboarding/welcome"
    const val CONSENT = "onboarding/consent"
    const val FOLDER = "onboarding/folder"
    const val MODELS = "onboarding/models"

    const val RECORDINGS = "main/recordings"
    const val FAVOURITES = "main/favourites"
    const val SETTINGS = "main/settings"

    const val DETAIL = "detail/{recordingId}"
    fun detail(id: Long) = "detail/$id"

    const val SETTINGS_FOLDER = "settings/folder"
    const val SETTINGS_BACKGROUND = "settings/background"
    const val SETTINGS_MODELS = "settings/models"
    const val SETTINGS_PRIVACY = "settings/privacy"
    const val SETTINGS_ABOUT = "settings/about"
    const val SETTINGS_LICENSES = "settings/licenses"
    const val LICENSE_DETAIL = "settings/license/{key}"
    fun licenseDetail(key: String) = "settings/license/${Uri.encode(key)}"
}

@Composable
fun Call2SummaryApp(viewModel: MainViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    if (!state.initialized) {
        SplashScreen()
        return
    }

    val navController = rememberNavController()
    val app = LocalContext.current.applicationContext as App
    val pickFolder = rememberFolderPicker { uri -> viewModel.selectFolder(uri) }

    val startDestination = remember {
        when {
            !state.consent -> Routes.WELCOME
            state.folderUri == null -> Routes.FOLDER
            !state.modelsReady -> Routes.MODELS
            else -> Routes.RECORDINGS
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isMainTab = currentRoute == Routes.RECORDINGS ||
        currentRoute == Routes.FAVOURITES ||
        currentRoute == Routes.SETTINGS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(Routes.WELCOME) {
                    WelcomeScreen(
                        onStart = { navController.navigate(Routes.CONSENT) }
                    )
                }
                composable(Routes.CONSENT) {
                    ConsentScreen(
                        state = state,
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.WELCOME)
                            }
                        },
                        onConsent = { viewModel.setConsent(it) },
                        onContinue = { navController.navigate(Routes.FOLDER) },
                        onPrivacy = { navController.navigate(Routes.SETTINGS_PRIVACY) }
                    )
                }
                composable(Routes.FOLDER) {
                    FolderScreen(
                        state = state,
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.CONSENT)
                            }
                        },
                        onFolderPicked = { viewModel.selectFolder(it) },
                        onContinue = { navController.navigate(Routes.MODELS) },
                        onRefresh = { viewModel.refreshRecordings() }
                    )
                }
                composable(Routes.MODELS) {
                    ModelsScreen(
                        state = state,
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigate(Routes.FOLDER)
                            }
                        },
                        onDownload = { viewModel.downloadModels() },
                        onPause = { viewModel.pauseDownload() },
                        onContinue = {
                            navController.navigate(Routes.RECORDINGS) {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        },
                        step = "Шаг 3 из 3",
                        showNotificationDialog = true
                    )
                }

                composable(Routes.RECORDINGS) {
                    RecordingsScreen(
                        state = state,
                        onRecordingClick = { recording ->
                            navController.navigate(Routes.detail(recording.id))
                        },
                        onPickFolder = { pickFolder() },
                        onRefresh = { viewModel.refreshRecordings() }
                    )
                }
                composable(Routes.FAVOURITES) {
                    FavouritesScreen(
                        state = state,
                        onRecordingClick = { recording ->
                            navController.navigate(Routes.detail(recording.id))
                        },
                        onRefresh = { viewModel.refreshRecordings() },
                        onGoRecordings = {
                            navController.navigate(Routes.RECORDINGS) {
                                launchSingleTop = true
                            }
                        },
                        onPickFolder = { pickFolder() }
                    )
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        state = state,
                        onFolder = { navController.navigate(Routes.SETTINGS_FOLDER) },
                        onBackground = { navController.navigate(Routes.SETTINGS_BACKGROUND) },
                        onModels = { navController.navigate(Routes.SETTINGS_MODELS) },
                        onAbout = { navController.navigate(Routes.SETTINGS_ABOUT) },
                        onPrivacy = { navController.navigate(Routes.SETTINGS_PRIVACY) },
                        onLicenses = { navController.navigate(Routes.SETTINGS_LICENSES) },
                        onAutoTranscribe = { viewModel.setAutoTranscribe(it) },
                        onAutoSummary = { viewModel.setAutoSummary(it) },
                        onClearResults = { viewModel.clearAllResults() },
                        onDismissError = { viewModel.dismissError() }
                    )
                }

                composable(
                    route = Routes.DETAIL,
                    arguments = listOf(navArgument("recordingId") { type = NavType.LongType })
                ) { entry ->
                    val recordingId = entry.arguments?.getLong("recordingId") ?: 0L
                    val detailViewModel: DetailViewModel = viewModel(
                        key = "detail-$recordingId",
                        factory = AppViewModelFactory(app, recordingId)
                    )
                    val detailState by detailViewModel.state.collectAsStateWithLifecycle()
                    val streamingSummary by detailViewModel.streamingSummary.collectAsStateWithLifecycle()
                    DetailScreen(
                        state = detailState,
                        streamingSummary = streamingSummary,
                        onBack = { navController.popBackStack() },
                        onTranscribe = { detailViewModel.transcribe() },
                        onSummarize = { detailViewModel.summarize() },
                        onCancel = { detailViewModel.cancel() },
                        onToggleFavourite = { detailViewModel.toggleFavourite() },
                        onDeleteSummary = { detailViewModel.deleteSummary() },
                        onDeleteProcessing = { detailViewModel.deleteProcessing() },
                        onSaveSpeakerNames = { detailViewModel.saveSpeakerNames(it) },
                        onDeleteConfirmed = { deleteAudio ->
                            detailViewModel.delete(deleteAudio) {
                                navController.popBackStack()
                            }
                        },
                        onClearError = { detailViewModel.clearError() }
                    )
                }

                composable(Routes.SETTINGS_FOLDER) {
                    FolderSettingsScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onFolderPicked = { viewModel.selectFolder(it) },
                        onRefresh = { viewModel.refreshRecordings() }
                    )
                }
                composable(Routes.SETTINGS_BACKGROUND) {
                    BackgroundScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS_MODELS) {
                    ModelsScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onDownload = { viewModel.downloadModels() },
                        onPause = { viewModel.pauseDownload() },
                        onContinue = null,
                        step = null,
                        showNotificationDialog = false
                    )
                }
                composable(Routes.SETTINGS_PRIVACY) {
                    PrivacyScreen(onBack = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS_ABOUT) {
                    AboutScreen(
                        onBack = { navController.popBackStack() },
                        onPrivacy = { navController.navigate(Routes.SETTINGS_PRIVACY) },
                        onLicenses = { navController.navigate(Routes.SETTINGS_LICENSES) }
                    )
                }
                composable(Routes.SETTINGS_LICENSES) {
                    LicensesScreen(
                        onBack = { navController.popBackStack() },
                        onLicenseClick = { key ->
                            navController.navigate(Routes.licenseDetail(key))
                        }
                    )
                }
                composable(
                    route = Routes.LICENSE_DETAIL,
                    arguments = listOf(navArgument("key") { type = NavType.StringType })
                ) { entry ->
                    val key = entry.arguments?.getString("key") ?: ""
                    LicenseDetailScreen(
                        key = key,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }

        if (isMainTab) {
            val selectedTab = when (currentRoute) {
                Routes.FAVOURITES -> MainTab.Favourites
                Routes.SETTINGS -> MainTab.Settings
                else -> MainTab.Recordings
            }
            BottomNav(
                selected = selectedTab,
                onSelect = { tab ->
                    val route = when (tab) {
                        MainTab.Recordings -> Routes.RECORDINGS
                        MainTab.Favourites -> Routes.FAVOURITES
                        MainTab.Settings -> Routes.SETTINGS
                    }
                    if (route != currentRoute) {
                        navController.navigate(route) {
                            popUpTo(Routes.RECORDINGS) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HarmonyCanvas)
            .statusBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            AppLogo(size = 52.dp, iconSize = 28.dp)
            Text(text = "Call2Summary", style = LabelSm, color = HarmonyOnSurfaceVariant)
            Text(text = "Загрузка данных…", style = BodyMd, color = HarmonyOnSurfaceVariant)
            androidx.compose.material3.CircularProgressIndicator(
                color = HarmonyBlue,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(28.dp)
            )
        }
    }
}
