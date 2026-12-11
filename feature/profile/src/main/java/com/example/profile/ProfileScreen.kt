package com.example.profile

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import java.io.File

private val ProfileEmerald = Color(0xFF1E8E52)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = hiltViewModel(),
    onNavigateToAuth: () -> Unit = {},
    onOpenRecipeInFeed: (String) -> Unit = {},
    onOpenUserProfile: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showCreateListDialog by remember { mutableStateOf(false) }
    var newListTitle by remember { mutableStateOf("") }
    var showPhotoPickerSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateProfilePhotoFromUri(uri.toString())
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            viewModel.updateProfilePhotoFromUri(uri.toString())
        }
        pendingCameraUri = null
    }

    val launchCameraCapture = {
        val uri = createAvatarTempUri(context)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            viewModel.notifyMessage("Permissão de câmara recusada.")
        }
    }

    LaunchedEffect(state.userMessage) {
        state.userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearUserMessage()
        }
    }

    LaunchedEffect(Unit) {
        if (!state.isGuest) {
            viewModel.refreshProfileBundle()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp)
            )
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Perfil",
                        fontWeight = FontWeight.Bold,
                        color = ProfileEmerald
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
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
                modifier = Modifier
                    .padding(paddingValues)
                    .padding(bottom = 96.dp)
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 108.dp)
        ) {
            // 1. Cabeçalho Verde Esmeralda + Cartão "Sobre mim" (como no Figma!)
            item {
                ProfileHeaderCard(
                    user = state.user,
                    recipesCount = state.createdRecipes.size,
                    friendsCount = state.friends.size,
                    isUploadingAvatar = state.isUploadingAvatar,
                    onAvatarClick = { showPhotoPickerSheet = true },
                    onEditClick = { viewModel.openEditProfile() }
                )
            }

            // 2. Separadores Principais: Receitas | Favoritos | Amigos | Inbox
            item {
                PrimaryTabRow(
                    selectedTabIndex = state.selectedTab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    Tab(
                        selected = state.selectedTab == 0,
                        onClick = { viewModel.selectTab(0) },
                        text = { Text("Receitas", fontWeight = if (state.selectedTab == 0) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = state.selectedTab == 1,
                        onClick = { viewModel.selectTab(1) },
                        text = { Text("Favoritos", fontWeight = if (state.selectedTab == 1) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = state.selectedTab == 2,
                        onClick = { viewModel.selectTab(2) },
                        text = { Text("Amigos", fontWeight = if (state.selectedTab == 2) FontWeight.Bold else FontWeight.Normal) }
                    )
                    Tab(
                        selected = state.selectedTab == 3,
                        onClick = { viewModel.selectTab(3) },
                        text = { Text("Inbox", fontWeight = if (state.selectedTab == 3) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
            }

            if (state.isLoading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ProfileEmerald) }
            }

            // 3. Conteúdo dinâmico do separador selecionado
            when (state.selectedTab) {
                0 -> {
                    item {
                        CreatorStatsDashboard(stats = state.stats)
                    }

                    item {
                        Text(
                            text = "Receitas Criadas (${state.createdRecipes.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.createdRecipes.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = "Ainda não publicaste nenhuma receita. Usa o botão '+' na barra inferior para publicar a primeira!"
                            )
                        }
                    } else {
                        items(state.createdRecipes, key = { it.id }) { recipe ->
                            RecipeProfileCard(
                                recipe = recipe,
                                showAddToCustomListButton = false,
                                onCardClick = { onOpenRecipeInFeed(recipe.id) },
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
                                    text = "Listas de Favoritos",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = { showCreateListDialog = true },
                                    shape = RoundedCornerShape(50),
                                    colors = ButtonDefaults.buttonColors(containerColor = ProfileEmerald),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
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
                                        shape = RoundedCornerShape(50),
                                        label = { Text("Todas (${state.allFavoriteRecipes.size})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ProfileEmerald,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                                items(state.customFavoriteLists, key = { it.id }) { favList ->
                                    FilterChip(
                                        selected = state.selectedFavoriteListId == favList.id,
                                        onClick = { viewModel.selectFavoriteList(favList.id) },
                                        shape = RoundedCornerShape(50),
                                        label = { Text("${favList.name} (${favList.recipeIds.size})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ProfileEmerald,
                                            selectedLabelColor = Color.White,
                                            selectedTrailingIconColor = Color.White
                                        ),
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
                                    "A lista \"${activeList.name}\" está vazia. Toca no marcador numa receita favorita para a adicionar aqui."
                                }
                            )
                        }
                    } else {
                        items(displayedFavorites, key = { it.id }) { recipe ->
                            RecipeProfileCard(
                                recipe = recipe,
                                showAddToCustomListButton = true,
                                onCardClick = { onOpenRecipeInFeed(recipe.id) },
                                onAddToCustomListClick = { viewModel.openListAssignmentDialog(recipe) },
                                onShareClick = { viewModel.startSharingRecipe(recipe) }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        Text(
                            text = "Amigos Mútuos (${state.friends.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (state.friends.isEmpty()) {
                        item {
                            EmptySectionPlaceholder(
                                text = "Ainda não tens amigos mútuos. Para alguém aparecer aqui, vocês têm de se seguir mutuamente!"
                            )
                        }
                    } else {
                        items(state.friends, key = { it.id }) { friend ->
                            // Cartão pílula verde esmeralda igual ao Figma "Perfil -> Amigos"!
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onOpenUserProfile(friend.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = ProfileEmerald
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        modifier = Modifier.size(46.dp),
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.22f),
                                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f))
                                    ) {
                                        if (!friend.avatarUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = friend.avatarUrl,
                                                contentDescription = "Foto de ${friend.displayName}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = friend.displayName.take(2).uppercase(),
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "@${friend.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.84f)
                                        )
                                    }

                                    IconButton(onClick = { onOpenUserProfile(friend.id) }) {
                                        Icon(
                                            imageVector = Icons.Default.Visibility,
                                            contentDescription = "Ver Perfil do Colega",
                                            tint = Color.White
                                        )
                                    }

                                    IconButton(onClick = { viewModel.startSharingWithFriend(friend) }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Enviar Mensagem ou Receita",
                                            tint = Color.White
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
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSentByMe) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    }
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.MailOutline,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = ProfileEmerald
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isSentByMe) "Enviado por ti" else "De @${msg.senderUsername}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            modifier = if (!isSentByMe) {
                                                Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onOpenUserProfile(msg.senderId) }
                                            } else Modifier
                                        )
                                    }
                                    if (!msg.recipeTitle.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Receita partilhada: ${msg.recipeTitle}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = ProfileEmerald,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = if (!msg.recipeId.isNullOrBlank()) {
                                                Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onOpenRecipeInFeed(msg.recipeId!!) }
                                            } else Modifier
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
            isUploadingAvatar = state.isUploadingAvatar,
            onChangePhotoClick = { showPhotoPickerSheet = true },
            onDismiss = { viewModel.closeEditProfile() },
            onSave = { name, username, bio, interests ->
                viewModel.saveProfileChanges(name, username, bio, interests)
            }
        )
    }

    if (showPhotoPickerSheet) {
        ProfilePhotoPickerBottomSheet(
            hasCurrentPhoto = !state.user.avatarUrl.isNullOrBlank(),
            onPickFromGallery = {
                showPhotoPickerSheet = false
                galleryPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = {
                showPhotoPickerSheet = false
                val hasCameraPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (hasCameraPerm) {
                    launchCameraCapture()
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onRemovePhoto = {
                showPhotoPickerSheet = false
                viewModel.removeProfilePhoto()
            },
            onDismiss = { showPhotoPickerSheet = false }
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
            shape = RoundedCornerShape(22.dp),
            title = { Text("Criar Lista de Favoritos", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newListTitle,
                    onValueChange = { newListTitle = it },
                    label = { Text("Nome da lista (ex: Lasanhas)") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createFavoriteList(newListTitle)
                        newListTitle = ""
                        showCreateListDialog = false
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ProfileEmerald)
                ) {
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
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

private fun createAvatarTempUri(context: Context): Uri {
    val dir = File(context.cacheDir, "profile_avatars").apply { mkdirs() }
    val file = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )
}
