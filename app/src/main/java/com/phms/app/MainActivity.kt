package com.phms.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.phms.app.ui.screens.*
import com.phms.app.ui.theme.PHMSTheme
import com.phms.app.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.*

data class NavItem(val route: String, val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {
    private var viewModelRef: MainViewModel? = null
    private var pendingNavRoute = mutableStateOf<String?>(null)

    private val requestNotifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModelRef?.checkCriticalNotifications(applicationContext)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        val app = application as PHMSApplication
        val viewModel = MainViewModel(app.repository, app.settingsRepository, applicationContext)
        viewModelRef = viewModel
        pendingNavRoute.value = intent?.getStringExtra("nav_route")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.checkCriticalNotifications(applicationContext)
            }
        } else {
            viewModel.checkCriticalNotifications(applicationContext)
        }

        // Auto-backup on every app open (silent, rolling 7 copies)
        lifecycleScope.launch(Dispatchers.IO) {
            viewModel.performAutoBackup(applicationContext)
        }

        setContent {
            val farmSettings by viewModel.farmSettings.collectAsState()
            val routeTarget by pendingNavRoute
            PHMSTheme(darkTheme = farmSettings.isDarkTheme) {
                PHMSApp(
                    viewModel = viewModel,
                    initialNotificationRoute = routeTarget,
                    onConsumedNotificationRoute = { pendingNavRoute.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("nav_route")?.let {
            pendingNavRoute.value = it
        }
    }
}

val primaryNavItems = listOf(
    NavItem("dashboard", "Dashboard", Icons.Default.Home),
    NavItem("pigs", "Pigs", Icons.Default.Pets),
    NavItem("alerts", "Alerts", Icons.Default.Notifications),
    NavItem("feed", "Feed", Icons.Default.Grass),
    NavItem("more", "More", Icons.Default.GridView)
)

val MORE_SUB_ROUTES = setOf("health", "breeding", "market", "reports", "settings", "sale_flow", "educate", "expenses")

fun isMoreSubRoute(route: String?): Boolean {
    if (route == null) return false
    return route in MORE_SUB_ROUTES || route.startsWith("help_center") || route.startsWith("health") || route.startsWith("expenses")
}

val TOP_LEVEL_ROUTES = setOf(
    "dashboard", "pigs", "alerts", "feed", "more",
    "health", "breeding", "market", "reports", "settings", "help_center"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PHMSApp(
    viewModel: MainViewModel,
    initialNotificationRoute: String? = null,
    onConsumedNotificationRoute: () -> Unit = {}
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isOnboarded by viewModel.isOnboarded.collectAsState(initial = viewModel.isOnboarded.value)
    val farmSettings by viewModel.farmSettings.collectAsState()
    val activePigs by viewModel.activePigs.collectAsState()
    val activeAlerts by viewModel.activeAlerts.collectAsState()
    val feedIngredients by viewModel.feedIngredients.collectAsState()
    val availableMixedBatches by viewModel.availableMixedBatches.collectAsState()

    val criticalAlertCount = remember(activeAlerts) { activeAlerts.count { it.priority == "Critical" } }
    val lowStockCount = remember(feedIngredients, availableMixedBatches) {
        if (availableMixedBatches.any { it.remaining_kg > 0.01 }) {
            // If farm has formulated mixed feed ready, 0-stock raw ingredients do not trigger low feed badge
            0
        } else {
            feedIngredients.count { it.stock_kg <= it.reorder_level }
        }
    }

    LaunchedEffect(initialNotificationRoute, currentRoute) {
        if (!initialNotificationRoute.isNullOrBlank() && currentRoute != null && currentRoute != "splash") {
            navController.navigate(initialNotificationRoute) {
                launchSingleTop = true
            }
            onConsumedNotificationRoute()
        }
    }

    // Auto-launch Guided Tour on first launch after onboarding
    LaunchedEffect(isOnboarded, farmSettings.showTourOnFirstOpen) {
        if (isOnboarded && farmSettings.showTourOnFirstOpen) {
            viewModel.saveFarmSettings(farmSettings.copy(showTourOnFirstOpen = false))
            navController.navigate("help_center?autoTour=true")
        }
    }

    // Routes where bottom nav should show
    val showBottomBar = currentRoute != null && currentRoute != "splash" && (
            currentRoute in TOP_LEVEL_ROUTES ||
            TOP_LEVEL_ROUTES.any { currentRoute.startsWith(it) } ||
            isMoreSubRoute(currentRoute)
    )
    val showHeader = currentRoute != null && currentRoute != "onboarding" && currentRoute != "splash" && !currentRoute.startsWith("pig_detail") &&
            !currentRoute.startsWith("add_edit_pig") && !currentRoute.startsWith("sale_flow") &&
            !currentRoute.startsWith("help_center") && !currentRoute.startsWith("educate") &&
            !currentRoute.startsWith("expenses")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (showHeader) {
                PHMSHeader(
                    farmName = farmSettings.farmName,
                    pigCount = activePigs.size,
                    alertCount = activeAlerts.size,
                    navController = navController
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                PHMSBottomNav(
                    currentRoute = currentRoute,
                    alertCount = criticalAlertCount,
                    lowStockCount = lowStockCount,
                    onItemClick = { item ->
                        val target = item.route
                        when {
                            // Already on this exact route — do nothing
                            target == currentRoute -> { /* no-op */ }

                            // Tapping Dashboard / Home from ANY other screen: pop straight back to root!
                            target == "dashboard" -> {
                                val popped = navController.popBackStack("dashboard", inclusive = false)
                                if (!popped) {
                                    navController.navigate("dashboard") {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            inclusive = false
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            }

                            // Tapping More while on ANY sub-route under More (Help Center, Settings, Health, etc.)
                            target == "more" && isMoreSubRoute(currentRoute) -> {
                                navController.popBackStack("more", inclusive = false)
                            }

                            // Tapping More from anywhere else (e.g. Dashboard, Pigs, Alerts, Feed)
                            target == "more" -> {
                                val popped = navController.popBackStack("more", inclusive = false)
                                if (!popped) {
                                    navController.navigate("more") {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                }
                            }

                            // Normal top-level tab switch
                            else -> {
                                navController.navigate(target) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        }
                    }
                )
            }
        }
    ) { paddingValues ->
        NavHost(
            navController = navController,
            startDestination = if (!isOnboarded) "onboarding" else "splash",
            modifier = Modifier.padding(paddingValues)
        ) {
            composable("splash") {
                PiggishSplashScreen(
                    farmName = farmSettings.farmName,
                    onLoadingComplete = {
                        navController.navigate("dashboard") {
                            popUpTo("splash") { inclusive = true }
                        }
                    }
                )
            }
            composable("onboarding") { OnboardingScreen(viewModel, navController) }
            composable("dashboard") { DashboardScreen(viewModel, navController) }
            composable("pigs") { PigsScreen(viewModel, navController) }
            composable("alerts") { AlertsScreen(viewModel, navController) }
            composable("feed") { FeedScreen(viewModel) }
            composable("more") { MoreScreen(navController) }
            composable(
                route = "health?tab={tab}",
                arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
            ) { backStack ->
                val tab = backStack.arguments?.getInt("tab") ?: 0
                HealthScreen(viewModel = viewModel, initialTab = tab)
            }
            composable("breeding") { BreedingScreen(viewModel) }
            composable("market") {
                MarketScreen(viewModel, onStartSale = { navController.navigate("sale_flow") })
            }
            composable("reports") { ReportsHubScreen(viewModel, navController) }
            composable(
                route = "expenses?category={category}",
                arguments = listOf(navArgument("category") { type = NavType.StringType; defaultValue = "" })
            ) { backStack ->
                val initialCategory = backStack.arguments?.getString("category")?.takeIf { it.isNotBlank() }
                ExpensesScreen(viewModel = viewModel, navController = navController, initialCategory = initialCategory)
            }
            composable("settings") { SettingsScreen(viewModel) }
            composable("educate") {
                FarmGuideScreen(viewModel = viewModel, navController = navController, initialTab = 1)
            }
            composable(
                route = "help_center?autoTour={autoTour}&tab={tab}",
                arguments = listOf(
                    navArgument("autoTour") { type = NavType.BoolType; defaultValue = false },
                    navArgument("tab") { type = NavType.IntType; defaultValue = 0 }
                )
            ) { backStack ->
                val autoTour = backStack.arguments?.getBoolean("autoTour") ?: false
                val initialTab = backStack.arguments?.getInt("tab") ?: 0
                FarmGuideScreen(
                    viewModel = viewModel,
                    navController = navController,
                    autoStartTour = autoTour,
                    initialTab = initialTab
                )
            }
            composable(
                route = "pig_detail/{pigId}",
                arguments = listOf(navArgument("pigId") { type = NavType.LongType })
            ) { backStack ->
                val pigId = backStack.arguments?.getLong("pigId") ?: return@composable
                PigDetailScreen(pigId = pigId, viewModel = viewModel, navController = navController)
            }
            composable(
                route = "add_edit_pig/{pigId}",
                arguments = listOf(navArgument("pigId") { type = NavType.LongType; defaultValue = -1L })
            ) { backStack ->
                val pigId = backStack.arguments?.getLong("pigId") ?: -1L
                AddEditPigScreen(pigId = pigId, viewModel = viewModel, navController = navController)
            }
            composable("sale_flow") {
                SaleFlowScreen(viewModel = viewModel, navController = navController)
            }
        }
    }
}

@Composable
fun PHMSHeader(farmName: String, pigCount: Int, alertCount: Int, navController: androidx.navigation.NavController) {
    val today = remember {
        SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(Date())
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Color(0xFF1B5E20), Color(0xFF2E7D32), Color(0xFF388E3C))
                )
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                ) {
                    Text(
                        text = "🐖 $farmName",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = today,
                        color = Color(0xFFB9F6CA),
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Pigs count pill → navigate to Pigs tab
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0x33FFFFFF),
                        modifier = Modifier.clickable {
                            navController.navigate("pigs") {
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Pets, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                "$pigCount pigs",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    // Alerts pill → navigate to Alerts tab
                    if (alertCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFFB71C1C),
                            modifier = Modifier.clickable {
                                navController.navigate("alerts") {
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Warning, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text(
                                    "$alertCount critical",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PHMSBottomNav(
    currentRoute: String?,
    alertCount: Int,
    lowStockCount: Int,
    onItemClick: (NavItem) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        modifier = Modifier.clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
    ) {
        primaryNavItems.forEach { item ->
            val selected = when (item.route) {
                "more" -> currentRoute == "more" || isMoreSubRoute(currentRoute)
                else -> currentRoute == item.route || currentRoute?.startsWith(item.route + "/") == true
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onItemClick(item) },
                icon = {
                    BadgedBox(
                        badge = {
                            if (item.route == "alerts" && alertCount > 0) {
                                Badge(containerColor = Color(0xFFFF5252)) {
                                    Text("$alertCount", fontSize = 9.sp)
                                }
                            } else if (item.route == "feed" && lowStockCount > 0) {
                                Badge(containerColor = Color(0xFFFFB74D)) {
                                    Text("$lowStockCount", fontSize = 9.sp)
                                }
                            }
                        }
                    ) {
                        Icon(
                            item.icon,
                            contentDescription = item.label,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                },
                label = {
                    Text(item.label, fontSize = 10.sp, maxLines = 1)
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    }
}
