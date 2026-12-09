package com.example.cooktok

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.cooktok.auth.AuthScreen
import com.example.cooktok.ui.theme.CookTokTheme
import com.example.creation.CreationScreen
import com.example.data.notifications.CookTokNotificationHelper
import com.example.feed.FeedScreen
import com.example.profile.ProfileScreen
import com.example.search.SearchScreen
import dagger.hilt.android.AndroidEntryPoint

private enum class CookTokDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    FEED("feed", "Feed", Icons.Default.Home),
    SEARCH("search", "Pesquisar", Icons.Default.Search),
    CREATION("creation", "Criar", Icons.Default.AddCircle),
    PROFILE("profile", "Perfil", Icons.Default.Person)
}

private const val ROUTE_AUTH = "auth"

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val openedRecipeIdFromNotification = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            CookTokTheme {
                CookTokAppRoot(
                    notificationRecipeId = openedRecipeIdFromNotification.value,
                    onNotificationConsumed = { openedRecipeIdFromNotification.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val recipeId = intent?.getStringExtra(CookTokNotificationHelper.EXTRA_RECIPE_ID)
        if (!recipeId.isNullOrBlank()) {
            openedRecipeIdFromNotification.value = recipeId
        }
    }
}

@Composable
private fun CookTokAppRoot(
    notificationRecipeId: String?,
    onNotificationConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val snackbarHostState = remember { SnackbarHostState() }
    var targetFeedRecipeId by remember { mutableStateOf<String?>(null) }

    // Quando o utilizador toca numa notificação, leva-o ao Feed focado nessa receita
    LaunchedEffect(notificationRecipeId) {
        if (notificationRecipeId != null) {
            targetFeedRecipeId = notificationRecipeId
            navController.navigate(CookTokDestination.FEED.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            snackbarHostState.showSnackbar("Aberto a partir da notificação")
            onNotificationConsumed()
        }
    }

    val navigateToAuth: () -> Unit = {
        navController.navigate(ROUTE_AUTH) {
            launchSingleTop = true
        }
    }

    val showBottomBar =
        currentRoute != CookTokDestination.CREATION.route && currentRoute != ROUTE_AUTH

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    CookTokDestination.entries.forEach { destination ->
                        val isSelected = currentRoute == destination.route
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                if (destination == CookTokDestination.CREATION) {
                                    navController.navigate(destination.route) {
                                        launchSingleTop = true
                                    }
                                } else {
                                    navController.navigate(destination.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = destination.icon,
                                    contentDescription = destination.label
                                )
                            },
                            label = { Text(destination.label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = CookTokDestination.FEED.route
            ) {
                composable(CookTokDestination.FEED.route) {
                    FeedScreen(
                        targetRecipeId = targetFeedRecipeId,
                        onTargetRecipeConsumed = { targetFeedRecipeId = null },
                        onNavigateToAuth = navigateToAuth
                    )
                }

                composable(CookTokDestination.SEARCH.route) {
                    SearchScreen()
                }

                composable(CookTokDestination.CREATION.route) {
                    CreationScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToAuth = navigateToAuth,
                        onRecipePublished = {}
                    )
                }

                composable(CookTokDestination.PROFILE.route) {
                    ProfileScreen(
                        onNavigateToAuth = navigateToAuth
                    )
                }

                composable(ROUTE_AUTH) {
                    AuthScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onAuthSuccess = {
                            navController.popBackStack()
                        }
                    )
                }
            }
        }
    }
}
