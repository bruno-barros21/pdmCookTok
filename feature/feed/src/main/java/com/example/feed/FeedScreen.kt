package com.example.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel = hiltViewModel(),
    targetRecipeId: String? = null,
    onTargetRecipeConsumed: () -> Unit = {},
    onNavigateToAuth: () -> Unit = {},
    onOpenInventorySearch: () -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearUserMessage()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E0D))
    ) {
        when {
            state.isLoading && state.feedItems.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF1E8E52))
                }
            }

            state.feedItems.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (state.filterState.activeFiltersCount > 0) {
                            "Nenhum CookTok encontrado para estes filtros."
                        } else {
                            "Ainda não há receitas disponíveis no Feed."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (state.filterState.activeFiltersCount > 0) {
                            Button(
                                onClick = { viewModel.resetFilters() },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E8E52))
                            ) {
                                Text("Limpar Filtros", color = Color.White)
                            }
                        }
                        OutlinedButton(
                            onClick = { viewModel.refreshFeedFromBackend(reshuffle = true) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Atualizar", color = Color.White)
                        }
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { state.feedItems.size })

                // Deep-link de notificação, nova receita publicada ou receita aberta a partir de um perfil
                LaunchedEffect(targetRecipeId, state.feedItems) {
                    if (targetRecipeId != null && state.feedItems.isNotEmpty()) {
                        val idx = state.feedItems.indexOfFirst { it.recipe.id == targetRecipeId }
                        if (idx >= 0) {
                            pagerState.scrollToPage(idx)
                            onTargetRecipeConsumed()
                        } else if (state.filterState.activeFiltersCount > 0) {
                            viewModel.resetFilters()
                        }
                    }
                }

                // Regista visualização APENAS quando a página estabiliza (settledPage)
                // e reavalia sempre que o ID da receita visível ou a conta autenticada muda.
                val currentFeedItems by rememberUpdatedState(state.feedItems)
                LaunchedEffect(pagerState, state.currentUserId, state.isGuest) {
                    snapshotFlow {
                        currentFeedItems.getOrNull(pagerState.settledPage)?.recipe?.id
                    }
                        .distinctUntilChanged()
                        .collect { recipeId ->
                            if (!recipeId.isNullOrBlank()) {
                                viewModel.onRecipeViewed(recipeId)
                            }
                        }
                }

                VerticalPager(
                    state = pagerState,
                    key = { index -> state.feedItems[index].recipe.id },
                    beyondViewportPageCount = 1,
                    modifier = Modifier.fillMaxSize()
                ) { pageIndex ->
                    val item = state.feedItems[pageIndex]
                    CookTokFeedPage(
                        item = item,
                        isCurrentPage = pagerState.settledPage == pageIndex,
                        isFollowingAuthor = item.recipe.authorId in state.followedAuthorIds,
                        isGuest = state.isGuest,
                        onToggleFollow = {
                            viewModel.toggleFollowAuthor(item.recipe.authorId, item.authorUsername)
                        },
                        onToggleLike = { viewModel.toggleLike(item.recipe.id) },
                        onOpenComments = { viewModel.openCommentsSheet(item) },
                        onOpenRating = { viewModel.openRatingDialog(item) },
                        onToggleFavorite = { viewModel.openSaveSheet(item) },
                        onOpenRecipeDetails = { viewModel.openRecipeDetails(item) },
                        onOpenShare = { viewModel.openShareDialog(item) },
                        onOpenAuthorProfile = { onOpenUserProfile(item.recipe.authorId) }
                    )
                }
            }
        }

        // Gradiente subtil no topo para garantir contraste impecável dos ícones estilo TikTok/Figma
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(130.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.56f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Barra Superior Flutuante (Figma Post_Evaluation_Prototype + TikTok)
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            // Topo Esquerdo: Ícone Amigos + rótulo "Amigos"
            FeedTopOverlayAction(
                icon = Icons.Outlined.Group,
                label = "Amigos",
                onClick = { viewModel.setFriendsSheetOpen(true) },
                modifier = Modifier.align(Alignment.TopStart)
            )

            // Topo Centro: Separador/Pílula minimalista estilo TikTok ("Para Ti" / "Entrar")
            Surface(
                onClick = {
                    if (state.isGuest) onNavigateToAuth()
                    else viewModel.refreshFeedFromBackend(reshuffle = true)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 4.dp),
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.isOfflineFallback) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = "Offline",
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2ECC71))
                        )
                    }
                    Text(
                        text = if (state.isGuest) {
                            "Para Ti • Entrar"
                        } else {
                            "Para Ti • @${state.currentUsername ?: "chef"}"
                        },
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Topo Direito: Coluna elegante com "Filtros" e "Inventário" (como no Figma!)
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FeedTopOverlayAction(
                    icon = Icons.Rounded.Tune,
                    label = "Filtros",
                    badgeCount = state.filterState.activeFiltersCount,
                    highlighted = state.filterState.activeFiltersCount > 0,
                    onClick = { viewModel.setFilterSheetOpen(true) }
                )

                FeedTopOverlayAction(
                    icon = Icons.Outlined.Inventory2,
                    label = "Inventário",
                    onClick = onOpenInventorySearch
                )
            }
        }

        // Snackbar posicionada acima da barra de navegação flutuante
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
        )
    }

    // --- Modais e Diálogos do Feed ---
    state.selectedRecipeForDetails?.let { item ->
        RecipeDetailsBottomSheet(
            item = item,
            onOpenAuthorProfile = {
                viewModel.closeRecipeDetails()
                onOpenUserProfile(item.recipe.authorId)
            },
            onOpenRating = {
                viewModel.closeRecipeDetails()
                viewModel.openRatingDialog(item)
            },
            onDismiss = { viewModel.closeRecipeDetails() }
        )
    }

    state.selectedRecipeForComments?.let { item ->
        FeedCommentsBottomSheet(
            item = item,
            isGuest = state.isGuest,
            isLoading = state.isLoadingComments,
            onAddComment = { text -> viewModel.addComment(item.recipe.id, text) },
            onLoginClick = {
                viewModel.closeCommentsSheet()
                onNavigateToAuth()
            },
            onDismiss = { viewModel.closeCommentsSheet() }
        )
    }

    state.selectedRecipeForRating?.let { item ->
        StarRatingDialog(
            item = item,
            onSubmitRating = { stars -> viewModel.submitStarRating(item.recipe.id, stars) },
            onDismiss = { viewModel.closeRatingDialog() }
        )
    }

    if (state.isFilterSheetOpen) {
        FeedFiltersBottomSheet(
            currentFilter = state.filterState,
            isGuest = state.isGuest,
            onApply = { viewModel.applyFilters(it) },
            onReset = { viewModel.resetFilters() },
            onDismiss = { viewModel.setFilterSheetOpen(false) }
        )
    }

    if (state.isFriendsSheetOpen) {
        FeedFriendsListSheet(
            friends = state.friends,
            followedAuthorIds = state.followedAuthorIds,
            onInspectFriend = { friend ->
                viewModel.setFriendsSheetOpen(false)
                onOpenUserProfile(friend.id)
            },
            onToggleFollow = { friend -> viewModel.toggleFollowAuthor(friend.id, friend.username) },
            onDismiss = { viewModel.setFriendsSheetOpen(false) }
        )
    }

    state.selectedRecipeForShare?.let { item ->
        FeedShareDialog(
            item = item,
            friends = state.friends,
            onConfirmShare = { friend -> viewModel.confirmShareWithFriend(item, friend) },
            onDismiss = { viewModel.closeShareDialog() }
        )
    }

    state.selectedRecipeForSave?.let { item ->
        SaveRecipeBottomSheet(
            item = item,
            customLists = state.customFavoriteLists,
            onToggleGeneralFavorite = { viewModel.toggleGeneralFavorite(item.recipe.id) },
            onToggleCustomList = { listId -> viewModel.toggleRecipeInCustomList(item.recipe.id, listId) },
            onCreateListAndSave = { listName -> viewModel.createListAndSaveRecipe(listName, item.recipe.id) },
            onDismiss = { viewModel.closeSaveSheet() }
        )
    }
}

@Composable
private fun FeedTopOverlayAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    highlighted: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                color = if (highlighted) {
                    Color(0xFF1E8E52).copy(alpha = 0.92f)
                } else {
                    Color.Black.copy(alpha = 0.28f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (highlighted) Color.White.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.25f)
                )
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = badgeCount > 0,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Surface(
                    modifier = Modifier
                        .offset(x = 4.dp, y = (-3).dp)
                        .size(18.dp),
                    shape = CircleShape,
                    color = Color(0xFFFFB800)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = badgeCount.toString(),
                            color = Color(0xFF111413),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
