package com.example.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

private val SearchEmerald = Color(0xFF1E8E52)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel = hiltViewModel(),
    openInventoryOnStart: Boolean = false,
    onInventoryStartConsumed: () -> Unit = {},
    onOpenRecipeInFeed: (String) -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(openInventoryOnStart) {
        if (openInventoryOnStart) {
            viewModel.selectSearchTarget(SearchTarget.RECIPES)
            viewModel.setInventoryOpen(true)
            onInventoryStartConsumed()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Pesquisar",
                        fontWeight = FontWeight.Bold,
                        color = SearchEmerald
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 108.dp)
        ) {
            // 1. Barra de Pesquisa estilo pílula Figma + Botões Inventário e Filtros
            item {
                CookTokSearchBar(
                    query = state.query,
                    searchTarget = state.searchTarget,
                    inventoryCount = state.selectedInventoryIngredients.size,
                    filtersCount = state.filters.activeCount,
                    onQueryChange = { viewModel.onQueryChanged(it) },
                    onClearQuery = { viewModel.clearQuery() },
                    onSearchSubmit = { viewModel.submitSearch() },
                    onOpenInventoryClick = { viewModel.setInventoryOpen(true) },
                    onOpenFiltersClick = { viewModel.setFiltersOpen(true) }
                )
            }

            // 2. Seletor Prévio: Receitas vs. Utilizadores
            item {
                SearchTargetSelector(
                    selectedTarget = state.searchTarget,
                    onTargetSelected = { viewModel.selectSearchTarget(it) }
                )
            }

            if (state.isLoading) {
                item {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = SearchEmerald
                    )
                }
            }

            // 3. Chips ativos do Inventário (quando há ingredientes marcados)
            if (state.searchTarget == SearchTarget.RECIPES && state.selectedInventoryIngredients.isNotEmpty()) {
                item {
                    Column {
                        Text(
                            text = "No teu Inventário (selecionados):",
                            style = MaterialTheme.typography.labelLarge,
                            color = SearchEmerald,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.selectedInventoryIngredients.toList()) { ing ->
                                InputChip(
                                    selected = true,
                                    onClick = { viewModel.toggleInventoryIngredient(ing) },
                                    shape = RoundedCornerShape(50),
                                    label = { Text(ing) },
                                    colors = InputChipDefaults.inputChipColors(
                                        selectedContainerColor = SearchEmerald,
                                        selectedLabelColor = Color.White,
                                        selectedTrailingIconColor = Color.White
                                    ),
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remover $ing",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Histórico de Pesquisas (Recentes) — só aparece quando o utilizador já efetuou pesquisas
            if (state.recentSearches.isNotEmpty()) {
                item {
                    RecentSearchesSection(
                        recentSearches = state.recentSearches,
                        onSelectRecent = { viewModel.applyRecentSearch(it) },
                        onRemoveRecent = { viewModel.removeRecentSearch(it) },
                        onClearAll = { viewModel.clearRecentSearches() }
                    )
                }
            }

            // 5. Atalho rápido "No teu Inventário" (grelha 3 colunas como no Figma!)
            if (state.searchTarget == SearchTarget.RECIPES && state.query.isBlank()) {
                item {
                    QuickInventoryGridSection(
                        ingredients = state.availableIngredients.take(9),
                        selectedIngredients = state.selectedInventoryIngredients,
                        onToggleIngredient = { viewModel.toggleInventoryIngredient(it) },
                        onSeeMoreClick = { viewModel.setInventoryOpen(true) }
                    )
                }
            }

            // 6 & 7. Cabeçalho e Lista de Resultados (condicionais aos critérios ativos)
            if (state.searchTarget == SearchTarget.RECIPES) {
                if (!state.hasActiveRecipeCriteria) {
                    item {
                        EmptySearchPlaceholder(
                            text = "Escreve um título, seleciona ingredientes no Inventário ou aplica Filtros para pesquisar receitas."
                        )
                    }
                } else {
                    item {
                        Text(
                            text = "Receitas Encontradas (${state.recipeResults.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (state.recipeResults.isEmpty()) {
                        item {
                            EmptySearchPlaceholder(
                                text = "Nenhuma receita corresponde à tua pesquisa ou aos ingredientes selecionados no inventário."
                            )
                        }
                    } else {
                        items(state.recipeResults, key = { it.recipe.id }) { item ->
                            SearchRecipeCard(
                                item = item,
                                selectedInventory = state.selectedInventoryIngredients,
                                onClick = { viewModel.openRecipeDetail(item) }
                            )
                        }
                    }
                }
            } else {
                if (!state.hasActiveUserQuery) {
                    item {
                        EmptySearchPlaceholder(
                            text = "Escreve o nome ou @username de um utilizador para pesquisar."
                        )
                    }
                } else {
                    item {
                        Text(
                            text = "Utilizadores Encontrados (${state.userResults.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (state.userResults.isEmpty()) {
                        item {
                            EmptySearchPlaceholder(
                                text = "Nenhum utilizador encontrado com \"${state.query}\"."
                            )
                        }
                    } else {
                        items(state.userResults, key = { it.id }) { user ->
                            SearchUserCard(
                                user = user,
                                onClick = { onOpenUserProfile(user.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Modais (Bottom Sheets) ---
    if (state.isInventoryOpen) {
        InventoryBottomSheet(
            availableIngredients = state.availableIngredients,
            selectedIngredients = state.selectedInventoryIngredients,
            onToggleIngredient = { viewModel.toggleInventoryIngredient(it) },
            onAddCustomIngredient = { viewModel.addCustomIngredientToInventory(it) },
            onClearInventory = { viewModel.clearInventory() },
            onDismiss = { viewModel.setInventoryOpen(false) }
        )
    }

    if (state.isFiltersOpen) {
        FiltersBottomSheet(
            currentFilters = state.filters,
            onApplyFilters = { viewModel.updateFilters(it) },
            onResetFilters = { viewModel.resetFilters() },
            onDismiss = { viewModel.setFiltersOpen(false) }
        )
    }

    state.selectedRecipeForDetail?.let { recipeItem ->
        SearchedRecipeDetailSheet(
            item = recipeItem,
            selectedInventory = state.selectedInventoryIngredients,
            onOpenAuthorProfile = {
                viewModel.closeRecipeDetail()
                onOpenUserProfile(recipeItem.recipe.authorId)
            },
            onOpenInFeed = {
                viewModel.closeRecipeDetail()
                onOpenRecipeInFeed(recipeItem.recipe.id)
            },
            onDismiss = { viewModel.closeRecipeDetail() }
        )
    }
}

@Composable
private fun EmptySearchPlaceholder(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}
