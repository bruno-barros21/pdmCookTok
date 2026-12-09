package com.example.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel = hiltViewModel(),
    targetRecipeId: String? = null,
    onTargetRecipeConsumed: () -> Unit = {},
    onNavigateToAuth: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                state.isLoading && state.feedItems.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.feedItems.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (state.isOfflineFallback) {
                                "Sem ligação ao servidor e sem receitas em cache local."
                            } else {
                                "Nenhum CookTok encontrado para estes filtros."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.resetFilters() }) {
                                Text("Limpar Filtros")
                            }
                            OutlinedButton(onClick = { viewModel.refreshFeedFromBackend() }) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Atualizar")
                            }
                        }
                    }
                }

                else -> {
                    val pagerState = rememberPagerState(pageCount = { state.feedItems.size })

                    // Deep-link de notificação: posiciona o pager diretamente na receita recebida
                    LaunchedEffect(targetRecipeId, state.feedItems) {
                        if (targetRecipeId != null && state.feedItems.isNotEmpty()) {
                            val idx = state.feedItems.indexOfFirst { it.recipe.id == targetRecipeId }
                            if (idx >= 0) {
                                pagerState.scrollToPage(idx)
                            }
                            onTargetRecipeConsumed()
                        }
                    }

                    // Regista visualização real quando o utilizador para numa página do Feed
                    LaunchedEffect(pagerState.currentPage, state.feedItems) {
                        val currentItem = state.feedItems.getOrNull(pagerState.currentPage)
                        if (currentItem != null) {
                            viewModel.onRecipeViewed(currentItem.recipe.id)
                        }
                    }

                    VerticalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIndex ->
                        val item = state.feedItems[pageIndex]
                        CookTokFeedPage(
                            item = item,
                            isCurrentPage = pagerState.currentPage == pageIndex,
                            isFollowingAuthor = item.recipe.authorId in state.followedAuthorIds,
                            isGuest = state.isGuest,
                            onToggleFollow = {
                                viewModel.toggleFollowAuthor(item.recipe.authorId, item.authorUsername)
                            },
                            onToggleLike = { viewModel.toggleLike(item.recipe.id) },
                            onOpenComments = { viewModel.openCommentsSheet(item) },
                            onOpenRating = { viewModel.openRatingDialog(item) },
                            onToggleFavorite = { viewModel.toggleFavorite(item.recipe.id) },
                            onOpenRecipeDetails = { viewModel.openRecipeDetails(item) },
                            onOpenShare = { viewModel.openShareDialog(item) }
                        )
                    }
                }
            }

            // Barra Superior Flutuante: Amigos | Estado Sessão / Algoritmo | Filtros
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalIconButton(onClick = { viewModel.setFriendsSheetOpen(true) }) {
                    Icon(Icons.Default.Group, contentDescription = "Chefs & Amigos")
                }

                Surface(
                    onClick = {
                        if (state.isGuest) onNavigateToAuth()
                        else viewModel.refreshFeedFromBackend()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.52f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isOfflineFallback) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = "Offline",
                                tint = Color(0xFFFFD54F),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = if (state.isGuest) {
                                "Top CookToks • Entrar"
                            } else {
                                "Para Ti • @${state.currentUsername ?: "chef"}"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                BadgedBox(
                    badge = {
                        if (state.filterState.activeFiltersCount > 0) {
                            Badge { Text(state.filterState.activeFiltersCount.toString()) }
                        }
                    }
                ) {
                    FilledTonalIconButton(onClick = { viewModel.setFilterSheetOpen(true) }) {
                        Icon(Icons.Default.Tune, contentDescription = "Filtros do Feed")
                    }
                }
            }
        }
    }

    // --- Modais e Diálogos do Feed ---
    state.selectedRecipeForDetails?.let { item ->
        RecipeDetailsBottomSheet(
            item = item,
            onDismiss = { viewModel.closeRecipeDetails() }
        )
    }

    state.selectedRecipeForComments?.let { item ->
        FeedCommentsBottomSheet(
            item = item,
            isGuest = state.isGuest,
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
            onInspectFriend = { viewModel.inspectFriendProfile(it) },
            onToggleFollow = { friend -> viewModel.toggleFollowAuthor(friend.id, friend.username) },
            onDismiss = { viewModel.setFriendsSheetOpen(false) }
        )
    }

    state.inspectedFriend?.let { friend ->
        FeedFriendProfileSheet(
            friend = friend,
            isFollowing = friend.id in state.followedAuthorIds,
            onToggleFollow = { viewModel.toggleFollowAuthor(friend.id, friend.username) },
            onDismiss = { viewModel.closeInspectedFriendProfile() }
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
}
