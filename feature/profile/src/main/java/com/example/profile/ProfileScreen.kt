package com.example.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    onNavigateToAuth: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateListDialog by remember { mutableStateOf(false) }
    var newListTitle by remember { mutableStateOf("") }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Perfil", fontWeight = FontWeight.Bold) },
                actions = {
                    if (!state.isGuest) {
                        IconButton(onClick = { viewModel.refreshProfileBundle() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Atualizar Perfil")
                        }
                        IconButton(onClick = { viewModel.logout() }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Terminar Sessão")
                        }
                    }
                }
            )
        }
    ) { paddingValues ->
        if (state.isGuest) {
            GuestProfileGate(
                onCreateAccountClick = onNavigateToAuth,
                onLoginClick = onNavigateToAuth,
                modifier = Modifier.padding(paddingValues)
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            // 1. Cabeçalho do Perfil
            item {
                ProfileHeaderCard(
                    user = state.user,
                    recipesCount = state.createdRecipes.size,
                    friendsCount = state.friends.size,
                    onEditClick = { viewModel.openEditProfile() }
                )
            }

            // 2. Separadores Principais: Receitas | Favoritos | Amigos | Mensagens
            item {
                PrimaryTabRow(selectedTabIndex = state.selectedTab) {
                    Tab(
                        selected = state.selectedTab == 0,
                        onClick = { viewModel.selectTab(0) },
                        text = { Text("Receitas") }
                    )
                    Tab(
                        selected = state.selectedTab == 1,
                        onClick = { viewModel.selectTab(1) },
                        text = { Text("Favoritos") }
                    )
                    Tab(
                        selected = state.selectedTab == 2,
                        onClick = { viewModel.selectTab(2) },
                        text = { Text("Amigos") }
                    )
                    Tab(
                        selected = state.selectedTab == 3,
                        onClick = { viewModel.selectTab(3) },
                        text = { Text("Inbox") }
                    )
                }
            }

            if (state.isLoading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }

            // 3. Conteúdo dinâmico do separador selecionado
            when (state.selectedTab) {
                0 -> {
                    item {
                        CreatorStatsDashboard(stats = state.stats)
                    }

                    item {
                        Text(
                            text = "Histórico de Receitas Publicadas (${state.createdRecipes.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.createdRecipes.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = "Ainda não publicaste nenhuma receita. Usa o botão 'Criar' para publicar a primeira!"
                            )
                        }
                    } else {
                        items(state.createdRecipes, key = { it.id }) { recipe ->
                            RecipeProfileCard(
                                recipe = recipe,
                                showAddToCustomListButton = false,
                                onShareClick = { viewModel.startSharingRecipe(recipe) }
                            )
                        }
                    }
                }

                1 -> {
                    item {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "As Minhas Listas de Favoritos",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                FilledTonalButton(onClick = { showCreateListDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Nova Lista")
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    FilterChip(
                                        selected = state.selectedFavoriteListId == null,
                                        onClick = { viewModel.selectFavoriteList(null) },
                                        label = { Text("Todas (${state.allFavoriteRecipes.size})") }
                                    )
                                }
                                items(state.customFavoriteLists, key = { it.id }) { favList ->
                                    FilterChip(
                                        selected = state.selectedFavoriteListId == favList.id,
                                        onClick = { viewModel.selectFavoriteList(favList.id) },
                                        label = { Text("${favList.name} (${favList.recipeIds.size})") },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Apagar Lista",
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clickable {
                                                        viewModel.deleteFavoriteList(favList.id, favList.name)
                                                    }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    val activeList = state.customFavoriteLists.firstOrNull { it.id == state.selectedFavoriteListId }
                    val displayedFavorites = if (activeList == null) {
                        state.allFavoriteRecipes
                    } else {
                        val targetIds = activeList.recipeIds.toSet()
                        state.allFavoriteRecipes.filter { it.id in targetIds }
                    }

                    if (displayedFavorites.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = if (activeList == null) {
                                    "Ainda não tens receitas nos favoritos."
                                } else {
                                    "A lista \"${activeList.name}\" está vazia. Clica no marcador numa receita favorita para a adicionar aqui."
                                }
                            )
                        }
                    } else {
                        items(displayedFavorites, key = { it.id }) { recipe ->
                            RecipeProfileCard(
                                recipe = recipe,
                                showAddToCustomListButton = true,
                                onAddToCustomListClick = { viewModel.openListAssignmentDialog(recipe) },
                                onShareClick = { viewModel.startSharingRecipe(recipe) }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        Text(
                            text = "Chefs Seguidos / Amigos (${state.friends.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.friends.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = "Ainda não segues ninguém. Explora o Feed ou a Pesquisa para seguir outros chefs!"
                            )
                        }
                    } else {
                        items(state.friends, key = { it.id }) { friend ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(48.dp),
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = friend.displayName.take(2).uppercase(),
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "@${friend.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    IconButton(onClick = { viewModel.openFriendProfile(friend) }) {
                                        Icon(
                                            imageVector = Icons.Default.Visibility,
                                            contentDescription = "Ver Perfil do Colega"
                                        )
                                    }

                                    IconButton(onClick = { viewModel.startSharingWithFriend(friend) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Enviar Mensagem ou Receita"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        Text(
                            text = "Partilhas & Mensagens (${state.messages.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.messages.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = "Sem partilhas ou mensagens ainda. Partilha uma receita com um amigo no Feed ou no separador Amigos!"
                            )
                        }
                    } else {
                        items(state.messages, key = { it.id }) { msg ->
                            val isSentByMe = msg.senderId == state.user.id
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSentByMe) {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    }
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.MailOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isSentByMe) "Enviado por ti" else "De @${msg.senderUsername}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (!msg.recipeTitle.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Receita partilhada: ${msg.recipeTitle}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- Modais e Diálogos ---
    if (state.isEditingProfile) {
        EditProfileBottomSheet(
            user = state.user,
            onDismiss = { viewModel.closeEditProfile() },
            onSave = { name, username, bio, interests ->
                viewModel.saveProfileChanges(name, username, bio, interests)
            }
        )
    }

    state.inspectedFriend?.let { friend ->
        FriendProfileModal(
            friend = friend,
            onDismiss = { viewModel.closeFriendProfile() },
            onShareWithFriendClick = {
                viewModel.closeFriendProfile()
                viewModel.startSharingWithFriend(friend)
            }
        )
    }

    state.recipeForListAssignment?.let { recipe ->
        ManageRecipeListsDialog(
            recipe = recipe,
            customLists = state.customFavoriteLists,
            onToggleList = { listId -> viewModel.toggleRecipeInCustomList(recipe.id, listId) },
            onDismiss = { viewModel.closeListAssignmentDialog() }
        )
    }

    if (state.recipeToShare != null || state.friendToShareWith != null) {
        val shareableRecipes = (state.createdRecipes + state.allFavoriteRecipes).distinctBy { it.id }
        ShareRecipeDialog(
            friends = state.friends,
            availableRecipes = shareableRecipes,
            preselectedRecipe = state.recipeToShare,
            preselectedFriend = state.friendToShareWith,
            onConfirmShare = { recipe, friend, msg ->
                viewModel.confirmShareRecipeWithFriend(recipe, friend, msg)
            },
            onDismiss = { viewModel.cancelSharing() }
        )
    }

    if (showCreateListDialog) {
        AlertDialog(
            onDismissRequest = { showCreateListDialog = false },
            title = { Text("Criar Lista de Favoritos") },
            text = {
                OutlinedTextField(
                    value = newListTitle,
                    onValueChange = { newListTitle = it },
                    label = { Text("Nome da lista (ex: Lasanhas, Sobremesas)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createFavoriteList(newListTitle)
                    newListTitle = ""
                    showCreateListDialog = false
                }) {
                    Text("Criar")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    newListTitle = ""
                    showCreateListDialog = false
                }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun EmptySectionPlaceholder(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}
