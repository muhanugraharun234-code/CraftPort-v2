package com.example

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ai.configureAppCheck
import com.example.data.AppThemeMode
import com.example.model.ConversionResult
import com.example.ui.components.ProSubscriptionSheet
import com.example.ui.components.ThemeModeSelector
import com.example.ui.components.VoxelAmbientBackground
import com.example.ui.components.openInMinecraftOrChooser
import com.example.ui.components.shareOrOpenMcaddon
import com.example.ui.screens.ConversionStatusScreen
import com.example.ui.screens.ConverterScreen
import com.example.ui.screens.GuideScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.theme.ModForgeTheme
import com.example.viewmodel.ModConverterViewModel

const val ROUTE_CONVERTER = "converter"
const val ROUTE_HISTORY = "history"
const val ROUTE_GUIDE = "guide"

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val viewModel: ModConverterViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isDarkTheme = when (state.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            LaunchedEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            ModForgeTheme(darkTheme = isDarkTheme) {
                ModForgeApp(
                    viewModel = viewModel,
                    isDarkTheme = isDarkTheme
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModForgeApp(
    viewModel: ModConverterViewModel = viewModel(),
    isDarkTheme: Boolean = isSystemInDarkTheme()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_CONVERTER
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshProEntitlements()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var pendingExportResult by remember { mutableStateOf<ConversionResult?>(null) }
    var showAppearanceSheet by remember { mutableStateOf(false) }

    val openJarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importJarFromUri(uri)
        }
    }

    val createMcaddonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val target = pendingExportResult
        if (uri != null && target != null) {
            viewModel.exportMcaddonToUri(target, uri)
        }
        pendingExportResult = null
    }

    LaunchedEffect(state.errorMessage, state.toastMessage) {
        val msg = state.errorMessage ?: state.toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessages()
        }
    }

    val destinations = remember {
        listOf(
            NavDestinationItem(
                route = ROUTE_CONVERTER,
                labelRes = R.string.nav_converter,
                selectedIcon = Icons.Filled.Construction,
                unselectedIcon = Icons.Outlined.Construction,
                testTag = "nav_converter"
            ),
            NavDestinationItem(
                route = ROUTE_HISTORY,
                labelRes = R.string.nav_history,
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_history"
            ),
            NavDestinationItem(
                route = ROUTE_GUIDE,
                labelRes = R.string.nav_guide,
                selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
                unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
                testTag = "nav_guide"
            )
        )
    }

    val launchSaveMcaddon: (ConversionResult) -> Unit = { result ->
        pendingExportResult = result
        createMcaddonLauncher.launch(result.outputFileName)
    }

    val launchPickJar: () -> Unit = {
        openJarLauncher.launch(
            arrayOf(
                "application/java-archive",
                "application/x-java-archive",
                "application/zip",
                "application/octet-stream",
                "*/*"
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        val isSubScreenOpen = state.inspectedResult != null || (state.showStatusScreen && state.analysis != null)

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (!isSubScreenOpen) {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.launcher_forge_cube_1796391338283),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = stringResource(R.string.app_tagline),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        actions = {
                            OutlinedButton(
                                onClick = viewModel::openProPaywall,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.proEntitlement.isProUnlocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .padding(end = 4.dp)
                                    .testTag("top_bar_pro_button")
                            ) {
                                Icon(
                                    imageVector = if (state.proEntitlement.isProUnlocked) {
                                        Icons.Rounded.Verified
                                    } else {
                                        Icons.Rounded.WorkspacePremium
                                    },
                                    contentDescription = stringResource(R.string.pro_title),
                                    tint = if (state.proEntitlement.isProUnlocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (state.proEntitlement.isProUnlocked) "PRO" else "UPGRADE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (state.proEntitlement.isProUnlocked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                )
                            }
                            val themeIcon = when (state.themeMode) {
                                AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                                AppThemeMode.DARK -> Icons.Rounded.DarkMode
                            }
                            IconButton(
                                onClick = { showAppearanceSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_appearance_settings_button")
                            ) {
                                Icon(
                                    imageVector = themeIcon,
                                    contentDescription = stringResource(R.string.cd_theme_settings),
                                    tint = if (isDarkTheme) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    }
                                )
                            }
                        }
                    )
                }
            },
            bottomBar = {
                if (!useNavRail && !isSubScreenOpen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_CONVERTER) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && !isSubScreenOpen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.width(4.dp))
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_CONVERTER) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes)
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    VoxelAmbientBackground(
                        primaryColor = MaterialTheme.colorScheme.primary,
                        secondaryColor = MaterialTheme.colorScheme.secondary,
                        tertiaryColor = MaterialTheme.colorScheme.tertiary,
                        isDarkTheme = isDarkTheme
                    )

                    val activeScreenKey = when {
                        state.inspectedResult != null -> "inspector"
                        state.showStatusScreen && state.analysis != null -> "status"
                        else -> "tabs"
                    }

                    AnimatedContent(
                        targetState = activeScreenKey,
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInVertically(tween(260)) { it / 18 })
                                .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(200)) { -it / 24 })
                        },
                        label = "main_screen_transition",
                        modifier = Modifier.fillMaxSize()
                    ) { screenKey ->
                        when (screenKey) {
                            "inspector" -> {
                                val inspected = state.inspectedResult
                                if (inspected != null) {
                                    InspectorScreen(
                                        result = inspected,
                                        selectedEntry = state.selectedEntry,
                                        selectedEntryContent = state.selectedEntryContent,
                                        isRefiningEntry = state.isRefiningEntry,
                                        refinerStreamText = state.refinerStreamText,
                                        refinerError = state.refinerError,
                                        refinerModel = state.refinerModelOption,
                                        isProUnlocked = state.proEntitlement.isProUnlocked,
                                        onSelectRefinerModel = viewModel::setRefinerModel,
                                        onRequestUnlockPro = viewModel::openProPaywall,
                                        onSelectEntry = viewModel::selectInspectorEntry,
                                        onRefineEntry = viewModel::refineSelectedEntryWithAi,
                                        onApplyRefinedEntry = viewModel::applyRefinedEntryToMcaddon,
                                        onDismissEntryPreview = viewModel::clearSelectedEntry,
                                        onShareMcaddon = { shareOrOpenMcaddon(context, inspected) },
                                        onBack = viewModel::closeInspector,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            "status" -> {
                                if (state.analysis != null) {
                                    ConversionStatusScreen(
                                        state = state,
                                        onBack = viewModel::closeStatusScreen,
                                        onRetryWithAi = { viewModel.startConversion(forceOfflineWithoutAi = false) },
                                        onSwitchToFreeAiAndRetry = viewModel::switchToFreeAiModelAndRetry,
                                        onRunOfflineFallback = { viewModel.startConversion(forceOfflineWithoutAi = true) },
                                        onOpenMinecraft = { res -> openInMinecraftOrChooser(context, res) },
                                        onShareMcaddon = { res -> shareOrOpenMcaddon(context, res) },
                                        onSaveMcaddon = launchSaveMcaddon,
                                        onInspectResult = viewModel::openInspector,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            else -> {
                                NavHost(
                                    navController = navController,
                                    startDestination = ROUTE_CONVERTER,
                                    enterTransition = {
                                        fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 16 }
                                    },
                                    exitTransition = {
                                        fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { -it / 24 }
                                    },
                                    popEnterTransition = {
                                        fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 16 }
                                    },
                                    popExitTransition = {
                                        fadeOut(tween(180)) + slideOutHorizontally(tween(200)) { it / 24 }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    composable(ROUTE_CONVERTER) {
                                        ConverterScreen(
                                            state = state,
                                            onPickJar = launchPickJar,
                                            onLoadSample = viewModel::loadSampleMod,
                                            onResetMod = viewModel::resetCurrentMod,
                                            onUpdateConfig = viewModel::updateConfig,
                                            onRequestUnlockPro = viewModel::openProPaywall,
                                            onStartConversion = { viewModel.startConversion() },
                                            onOpenStatus = viewModel::openStatusScreen,
                                            onOpenInMinecraft = { res -> openInMinecraftOrChooser(context, res) },
                                            onSaveMcaddon = launchSaveMcaddon,
                                            onShareMcaddon = { res -> shareOrOpenMcaddon(context, res) },
                                            onInspectResult = viewModel::openInspector
                                        )
                                    }
                                    composable(ROUTE_HISTORY) {
                                        HistoryScreen(
                                            history = state.history,
                                            onInspect = viewModel::openInspector,
                                            onSave = launchSaveMcaddon,
                                            onShare = { res -> shareOrOpenMcaddon(context, res) },
                                            onDelete = viewModel::deleteHistoryItem,
                                            onGoToConverter = {
                                                navController.navigate(ROUTE_CONVERTER) {
                                                    popUpTo(ROUTE_CONVERTER) { saveState = true }
                                                    launchSingleTop = true
                                                }
                                            }
                                        )
                                    }
                                    composable(ROUTE_GUIDE) {
                                        GuideScreen(
                                            themeMode = state.themeMode,
                                            onSelectThemeMode = viewModel::setThemeMode,
                                            proEntitlement = state.proEntitlement,
                                            onOpenProPaywall = viewModel::openProPaywall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showAppearanceSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAppearanceSheet = false },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_appearance_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.settings_appearance_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ThemeModeSelector(
                        selectedMode = state.themeMode,
                        onSelectMode = viewModel::setThemeMode
                    )
                }
            }
        }

        if (state.showProPaywallSheet) {
            ProSubscriptionSheet(
                entitlement = state.proEntitlement,
                onPurchaseOffer = { offer -> viewModel.launchProPurchase(context as? Activity, offer) },
                onRestorePurchases = viewModel::refreshProEntitlements,
                onDismiss = viewModel::closeProPaywall
            )
        }
    }
}
