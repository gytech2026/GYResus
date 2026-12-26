package com.gytech.gyresus.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gytech.gyresus.AppViewModel
import com.gytech.gyresus.R
import com.gytech.gyresus.data.AppSettings
import com.gytech.gyresus.ui.history.HistoryScreen
import com.gytech.gyresus.ui.history.SessionDetailScreen
import com.gytech.gyresus.ui.home.HomeScreen
import com.gytech.gyresus.ui.prompter.PrompterScreen
import com.gytech.gyresus.ui.settings.SettingsScreen
import com.gytech.gyresus.ui.theme.GYResusTheme
import kotlinx.coroutines.flow.StateFlow

object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val PROMPTER = "prompter"
    const val SESSION_DETAIL = "session/{sessionId}"
    fun sessionDetail(sessionId: String): String = "session/$sessionId"
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

@Composable
fun GYResusRoot(
    viewModel: AppViewModel,
    openSessionRequests: StateFlow<Int>,
) {
    val settingsState by viewModel.settings.collectAsStateWithLifecycle()
    val settings = settingsState ?: AppSettings()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val storageError by viewModel.storageError.collectAsStateWithLifecycle()
    val openRequests by openSessionRequests.collectAsStateWithLifecycle()

    LaunchedEffect(settings.uiLanguage.tag) {
        val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        if (current != settings.uiLanguage.tag) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(settings.uiLanguage.tag))
        }
    }
    LaunchedEffect(settings) {
        viewModel.playStartupPromptOnceIfEnabled(settings)
    }

    GYResusTheme(settings) {
        val context = LocalContext.current
        val activity = context.findActivity()
        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val route = backStackEntry?.destination?.route
        val isPrompter = route == Routes.PROMPTER
        val showBottomBar = route in setOf(Routes.HOME, Routes.HISTORY, Routes.SETTINGS)

        LaunchedEffect(Unit) {
            viewModel.runtime.coordinator.refreshRecoveryCandidate()
            if (viewModel.runtime.coordinator.uiState.value != null) {
                navController.navigate(Routes.PROMPTER) { launchSingleTop = true }
            }
        }
        LaunchedEffect(openRequests) {
            if (openRequests > 0) {
                val active = viewModel.runtime.coordinator.uiState.value
                if (active != null) {
                    navController.navigate(Routes.PROMPTER) { launchSingleTop = true }
                } else {
                    viewModel.runtime.coordinator.refreshRecoveryCandidate()
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
        }

        val view = LocalView.current
        DisposableEffect(isPrompter, activity) {
            val window = activity?.window
            val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
            if (isPrompter) {
                controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller?.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose {
                if (isPrompter) controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        DisposableEffect(isPrompter, settings.keepScreenOn, activity) {
            val window = activity?.window
            if (isPrompter && settings.keepScreenOn) {
                window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            onDispose {
                if (isPrompter && settings.keepScreenOn) {
                    window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(Routes.HOME) {
                            HomeScreen(
                                viewModel = viewModel,
                                onOpenPrompter = { navController.navigate(Routes.PROMPTER) { launchSingleTop = true } },
                                onOpenSession = { id -> navController.navigate(Routes.sessionDetail(id)) },
                                onEnterTrainingHome = { viewModel.armTrainingMode() },
                                onExitTraining = { viewModel.exitTrainingMode() },
                            )
                        }
                        composable(Routes.HISTORY) {
                            HistoryScreen(
                                viewModel = viewModel,
                                onOpenSession = { id -> navController.navigate(Routes.sessionDetail(id)) },
                            )
                        }
                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                viewModel = viewModel,
                                onTrainingConfirmed = {
                                    viewModel.armTrainingMode()
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                onOpenHistory = {
                                    navController.navigate(Routes.HISTORY) {
                                        popUpTo(Routes.HOME) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                        composable(Routes.SESSION_DETAIL) { entry ->
                            val sessionId = entry.arguments?.getString("sessionId").orEmpty()
                            SessionDetailScreen(
                                viewModel = viewModel,
                                sessionId = sessionId,
                                onBack = {
                                    if (!navController.popBackStack()) {
                                        navController.navigate(Routes.HOME) { launchSingleTop = true }
                                    }
                                },
                            )
                        }
                        composable(Routes.PROMPTER) {
                            PrompterScreen(
                                viewModel = viewModel,
                                onMinimize = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                onOpenTimeline = { id -> navController.navigate(Routes.sessionDetail(id)) },
                                onEnded = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                    }
                }
                if (storageError != null) {
                    StorageErrorStrip(message = storageError.orEmpty(), onDismiss = viewModel::dismissStorageError)
                }
                if (showBottomBar && route != null) {
                    GyBottomBar(route = route, navController = navController)
                }
            }
        }
    }
}

@Composable
private fun StorageErrorStrip(message: String, onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.storage_error, message),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dismiss))
            }
        }
    }
}

@Composable
private fun GyBottomBar(route: String, navController: NavHostController) {
    val items = listOf(
        Triple(Routes.HOME, R.string.home_title, Icons.Filled.MonitorHeart),
        Triple(Routes.HISTORY, R.string.history_title, Icons.Filled.History),
        Triple(Routes.SETTINGS, R.string.settings_title, Icons.Filled.Settings),
    )
    NavigationBar(
        windowInsets = WindowInsets(0, 0, 0, 0),
        tonalElevation = 3.dp,
    ) {
        items.forEach { (destination, label, icon) ->
            val selected = route == destination
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigate(destination) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(icon, contentDescription = null) },
                label = { Text(stringResource(label)) },
                alwaysShowLabel = true,
            )
        }
    }
}

