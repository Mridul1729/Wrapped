package com.example

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.PhasesViewModel
import com.example.ui.components.OnDeviceVaultSheet
import com.example.ui.components.PhasesAmbientBackground
import com.example.ui.components.PhasesFloatingNavDock
import com.example.ui.components.PhasesNavigationRail
import com.example.ui.components.PhasesRoutes
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.StoryScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.theme.PhasesTheme
import com.example.util.RecapCardRenderer
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: PhasesViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            PhasesTheme(darkTheme = uiState.isDarkTheme) {
                PhasesAppShell(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun PhasesAppShell(
    viewModel: PhasesViewModel,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: PhasesRoutes.HOME
    val isStoryRoute = currentRoute == PhasesRoutes.STORY
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshLiveListenerStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val jsonPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importSpotifyJsonUris(uris)
        }
    }

    val openListenerSettings: () -> Unit = {
        try {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
        }
    }

    val navigateToRoute: (String) -> Unit = { route ->
        if (route != currentRoute) {
            navController.navigate(route) {
                popUpTo(PhasesRoutes.HOME) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        PhasesAmbientBackground(isStory = isStoryRoute)

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail && !isStoryRoute) {
                PhasesNavigationRail(
                    currentRoute = currentRoute,
                    onNavigate = navigateToRoute,
                    modifier = Modifier.fillMaxHeight(),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val dockPadding = if (!useRail && !isStoryRoute) {
                    PaddingValues(bottom = 96.dp)
                } else {
                    PaddingValues(bottom = 16.dp)
                }

                NavHost(
                    navController = navController,
                    startDestination = PhasesRoutes.HOME,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable(PhasesRoutes.HOME) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            HomeScreen(
                                uiState = uiState,
                                onSelectWindow = viewModel::selectWindow,
                                onSelectRotationMode = viewModel::setRotationDisplayMode,
                                onSelectArtist = viewModel::selectActiveArtist,
                                onOpenRecapStory = { navigateToRoute(PhasesRoutes.STORY) },
                                onOpenTemplates = { navigateToRoute(PhasesRoutes.TEMPLATES) },
                                onOpenVault = viewModel::openVaultSheet,
                                onOpenListenerSettings = openListenerSettings,
                                onImportSpotifyJson = {
                                    runCatching {
                                        jsonPickerLauncher.launch(arrayOf("application/json", "text/plain"))
                                    }
                                },
                                onDeletePlay = viewModel::deletePlay,
                                onToggleTheme = viewModel::toggleMoonTheme,
                                bottomDockPadding = dockPadding,
                            )
                        }
                    }

                    composable(PhasesRoutes.STORY) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            StoryScreen(
                                uiState = uiState,
                                onSlideChanged = viewModel::setStorySlide,
                                onToggleTheme = viewModel::toggleMoonTheme,
                                onCloseStory = {
                                    if (!navController.popBackStack()) {
                                        navigateToRoute(PhasesRoutes.HOME)
                                    }
                                },
                                onChooseTemplate = { navigateToRoute(PhasesRoutes.TEMPLATES) },
                            )
                        }
                    }

                    composable(PhasesRoutes.TEMPLATES) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            TemplatesScreen(
                                uiState = uiState,
                                onSelectCategory = viewModel::selectTemplateCategory,
                                onUseCard = viewModel::openTemplatePreview,
                                onDismissPreview = viewModel::dismissTemplatePreview,
                                onShareCard = { templateId ->
                                    val shareSnap = if (uiState.year2026Snapshot.hasData) {
                                        uiState.year2026Snapshot
                                    } else {
                                        uiState.snapshot
                                    }
                                    scope.launch {
                                        RecapCardRenderer.shareTemplateCard(
                                            context = context,
                                            templateId = templateId,
                                            snapshot = shareSnap,
                                            isDarkTheme = uiState.isDarkTheme,
                                        ).onSuccess { chooserIntent ->
                                            viewModel.dismissTemplatePreview()
                                            runCatching { context.startActivity(chooserIntent) }
                                                .onFailure {
                                                    Toast.makeText(
                                                        context,
                                                        R.string.share_error_message,
                                                        Toast.LENGTH_SHORT,
                                                    ).show()
                                                }
                                        }.onFailure {
                                            Toast.makeText(
                                                context,
                                                R.string.share_error_message,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                },
                                onOpenVault = viewModel::openVaultSheet,
                                onToggleTheme = viewModel::toggleMoonTheme,
                                onBackHome = { navigateToRoute(PhasesRoutes.HOME) },
                                bottomDockPadding = dockPadding,
                            )
                        }
                    }
                }

                if (!useRail && !isStoryRoute) {
                    PhasesFloatingNavDock(
                        currentRoute = currentRoute,
                        onNavigate = navigateToRoute,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }

    if (uiState.showVaultSheet) {
        OnDeviceVaultSheet(
            isDarkTheme = uiState.isDarkTheme,
            isLiveListenerEnabled = uiState.isLiveListenerEnabled,
            liveNowPlaying = uiState.liveNowPlaying,
            playsLabel = uiState.snapshot.playsLabel,
            minutesLogged = uiState.snapshot.minutesLogged,
            importStatusMessage = uiState.importStatusMessage,
            autoFetchArtwork = uiState.autoFetchArtwork,
            detectedApps = uiState.detectedApps,
            nonMusicPlaysCount = uiState.nonMusicPlaysCount,
            isRefreshingMetadata = uiState.isRefreshingMetadata,
            onToggleAutoFetchArtwork = viewModel::setAutoFetchArtwork,
            onTogglePackageTracking = viewModel::setPackageTrackingAllowed,
            onRefreshArtworkAndInfo = viewModel::refreshVaultMetadata,
            onCleanNonMusicPlays = viewModel::removeNonMusicPlays,
            onOpenListenerSettings = openListenerSettings,
            onImportSpotifyJson = {
                runCatching {
                    jsonPickerLauncher.launch(arrayOf("application/json", "text/plain"))
                }
            },
            onClearVault = viewModel::clearVault,
            onSelectTheme = { isDark ->
                viewModel.setMoonTheme(isDark)
            },
            onDismiss = viewModel::dismissVaultSheet,
        )
    }
}
