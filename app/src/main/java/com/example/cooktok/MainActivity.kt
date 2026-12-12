package com.example.cooktok

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.chat.ChatListScreen
import com.example.chat.ChatThreadScreen
import com.example.cooktok.auth.AuthScreen
import com.example.cooktok.ui.theme.CookTokEmerald
import com.example.cooktok.ui.theme.CookTokTheme
import com.example.creation.CreationScreen
import com.example.data.SessionManager
import com.example.data.notifications.CookTokNotificationHelper
import com.example.feed.FeedScreen
import com.example.profile.ProfileScreen
import com.example.profile.PublicUserProfileScreen
import com.example.search.SearchScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private enum class CookTokDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    FEED("feed", "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    SEARCH("search", "Pesquisar", Icons.Rounded.Search, Icons.Outlined.Search),
    CREATION("creation", "Criar", Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline),
    CHAT("chat", "Conversas", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    PROFILE("profile", "Perfil", Icons.Rounded.Person, Icons.Outlined.Person)
}

private const val ROUTE_AUTH = "auth"
private const val ROUTE_USER_PROFILE = "user_profile/{userId}"
private const val ROUTE_CHAT_THREAD = "chat/{friendId}"

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sessionManager: SessionManager

    private val openedRecipeIdFromNotification = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)

        setContent {
            CookTokTheme {
                CookTokAppRoot(
                    sessionManager = sessionManager,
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
    sessionManager: SessionManager,
    notificationRecipeId: String?,
    onNotificationConsumed: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var targetFeedRecipeId by remember { mutableStateOf<String?>(null) }
    var openInventoryOnSearch by remember { mutableStateOf(false) }

    fun navigateToTab(destination: CookTokDestination) {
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
    }

    fun openRecipeInFeed(recipeId: String) {
        targetFeedRecipeId = recipeId
        val popped = navController.popBackStack(CookTokDestination.FEED.route, inclusive = false)
        if (!popped) {
            navController.navigate(CookTokDestination.FEED.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = false
                }
                launchSingleTop = true
                restoreState = false
            }
        }
    }

    fun openUserProfile(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) return
        val myUserId = sessionManager.currentSession.userId
        if (!myUserId.isNullOrBlank() && cleanId == myUserId) {
            navigateToTab(CookTokDestination.PROFILE)
        } else {
            navController.navigate("user_profile/${Uri.encode(cleanId)}") {
                launchSingleTop = true
            }
        }
    }

    fun openChatWithFriend(friendId: String) {
        val cleanId = friendId.trim()
        if (cleanId.isBlank()) return
        navController.navigate("chat/${Uri.encode(cleanId)}") {
            launchSingleTop = true
        }
    }

    // Quando o utilizador toca numa notificação, leva-o ao Feed focado nessa receita
    LaunchedEffect(notificationRecipeId) {
        if (notificationRecipeId != null) {
            openRecipeInFeed(notificationRecipeId)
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
        currentRoute != CookTokDestination.CREATION.route &&
            currentRoute != ROUTE_AUTH &&
            currentRoute?.startsWith("user_profile") != true &&
            currentRoute?.startsWith("chat/") != true
    val isDarkFeedBackdrop = currentRoute == CookTokDestination.FEED.route

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = CookTokDestination.FEED.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(CookTokDestination.FEED.route) {
                FeedScreen(
                    targetRecipeId = targetFeedRecipeId,
                    onTargetRecipeConsumed = { targetFeedRecipeId = null },
                    onNavigateToAuth = navigateToAuth,
                    onOpenInventorySearch = {
                        openInventoryOnSearch = true
                        navigateToTab(CookTokDestination.SEARCH)
                    },
                    onOpenUserProfile = { userId -> openUserProfile(userId) }
                )
            }

            composable(CookTokDestination.SEARCH.route) {
                SearchScreen(
                    openInventoryOnStart = openInventoryOnSearch,
                    onInventoryStartConsumed = { openInventoryOnSearch = false },
                    onOpenRecipeInFeed = { recipeId -> openRecipeInFeed(recipeId) },
                    onOpenUserProfile = { userId -> openUserProfile(userId) }
                )
            }

            composable(CookTokDestination.CREATION.route) {
                CreationScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToAuth = navigateToAuth,
                    onRecipePublished = { payload ->
                        targetFeedRecipeId = payload.id
                        navController.popBackStack()
                        navigateToTab(CookTokDestination.FEED)
                        scope.launch {
                            snackbarHostState.showSnackbar("Receita \"${payload.title}\" publicada no Feed!")
                        }
                    }
                )
            }

            composable(CookTokDestination.CHAT.route) {
                ChatListScreen(
                    onNavigateToAuth = navigateToAuth,
                    onOpenConversation = { friendId -> openChatWithFriend(friendId) }
                )
            }

            composable(
                route = ROUTE_CHAT_THREAD,
                arguments = listOf(navArgument("friendId") { type = NavType.StringType })
            ) {
                ChatThreadScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenUserProfile = { userId -> openUserProfile(userId) },
                    onOpenRecipeInFeed = { recipeId -> openRecipeInFeed(recipeId) }
                )
            }

            composable(CookTokDestination.PROFILE.route) {
                ProfileScreen(
                    onNavigateToAuth = navigateToAuth,
                    onOpenRecipeInFeed = { recipeId -> openRecipeInFeed(recipeId) },
                    onOpenUserProfile = { userId -> openUserProfile(userId) },
                    onOpenChatWithFriend = { friendId -> openChatWithFriend(friendId) }
                )
            }

            composable(
                route = ROUTE_USER_PROFILE,
                arguments = listOf(navArgument("userId") { type = NavType.StringType })
            ) {
                PublicUserProfileScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenRecipeInFeed = { recipeId -> openRecipeInFeed(recipeId) }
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

        // Snackbar global (notificações e pós-publicação)
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (showBottomBar) 88.dp else 16.dp, start = 16.dp, end = 16.dp)
        )

        // Barra de Navegação Flutuante estilo Pílula (idêntica ao Figma "Principal")
        AnimatedVisibility(
            visible = showBottomBar,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp, start = 20.dp, end = 20.dp)
        ) {
            FigmaFloatingNavBar(
                currentRoute = currentRoute,
                overDarkFeed = isDarkFeedBackdrop,
                onSelect = { destination -> navigateToTab(destination) }
            )
        }
    }
}

@Composable
private fun FigmaFloatingNavBar(
    currentRoute: String?,
    overDarkFeed: Boolean,
    onSelect: (CookTokDestination) -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (overDarkFeed) {
            Color(0xFFD5D8DC).copy(alpha = 0.88f)
        } else {
            Color(0xFFE7EAE8).copy(alpha = 0.96f)
        },
        label = "navPillBg"
    )
    val inactiveIconColor by animateColorAsState(
        targetValue = if (overDarkFeed) Color.White else Color(0xFF424B46),
        label = "navInactiveIcon"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = if (overDarkFeed) 0.45f else 0.8f))
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 6.dp, vertical = 6.dp)
                .animateContentSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CookTokDestination.entries.forEach { destination ->
                val isSelected = currentRoute == destination.route
                val itemBg by animateColorAsState(
                    targetValue = if (isSelected) CookTokEmerald else Color.Transparent,
                    label = "navItemBg"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = itemBg,
                    modifier = Modifier
                        .height(46.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelect(destination) }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = if (isSelected) 16.dp else 13.dp,
                            vertical = 8.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = destination.label,
                            tint = if (isSelected) Color.White else inactiveIconColor,
                            modifier = Modifier.size(23.dp)
                        )
                        if (isSelected) {
                            Text(
                                text = destination.label,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}
