package com.example.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.FavoriteList
import com.example.model.Recipe
import java.util.Locale

private val Emerald = Color(0xFF1E8E52)
private val EmeraldDark = Color(0xFF156E3E)

private fun difficultyPt(raw: String): String = when (raw.uppercase(Locale.US)) {
    "EASY" -> "Fácil"
    "MEDIUM" -> "Média"
    "HARD" -> "Difícil"
    else -> raw
}

/**
 * Ecrã exibido quando o utilizador está em Modo Visitante (sem conta).
 */
@Composable
fun GuestProfileGate(
    onCreateAccountClick: () -> Unit,
    onLoginClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            modifier = Modifier.size(88.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = Emerald
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "Perfil Exclusivo para Utilizadores Registados",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Como visitante podes explorar receitas no Feed e pesquisar conteúdos, mas precisas de criar conta para aceder ao teu Perfil, listas de favoritos, amigos e publicações.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onCreateAccountClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Emerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Criar Conta CookTok", fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onLoginClick,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, Emerald),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Emerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Já tenho conta • Iniciar Sessão", fontWeight = FontWeight.SemiBold)
        }
    }
}

/**
 * Cabeçalho Verde Esmeralda do Perfil + Cartão "Sobre mim" (diretamente inspirado no Figma Perfil!).
 */
@Composable
fun ProfileHeaderCard(
    user: UserProfileData,
    recipesCount: Int,
    friendsCount: Int,
    isUploadingAvatar: Boolean = false,
    onAvatarClick: () -> Unit = {},
    onEditClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Banner Verde Esmeralda sólido (como no Figma!)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Emerald,
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clickable(enabled = !isUploadingAvatar, onClick = onAvatarClick)
                ) {
                    Surface(
                        modifier = Modifier
                            .size(64.dp)
                            .align(Alignment.Center),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(2.dp, Color.White)
                    ) {
                        if (!user.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = "Foto de perfil de ${user.displayName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = user.displayName.take(2).uppercase(),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (isUploadingAvatar) {
                        Surface(
                            modifier = Modifier
                                .size(64.dp)
                                .align(Alignment.Center),
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = Color.White,
                                    strokeWidth = 2.5.dp
                                )
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .size(24.dp)
                                .align(Alignment.BottomEnd),
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.5.dp, Emerald)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "Alterar foto de perfil",
                                    tint = EmeraldDark,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName.ifBlank { "Chef CookTok" },
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        fontWeight = FontWeight.Medium
                    )
                }

                IconButton(onClick = onEditClick) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Editar Perfil",
                        tint = Color.White
                    )
                }
            }
        }

        // Cartão branco elevado "Sobre mim" + contadores sociais
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Sobre mim",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = user.bio.ifBlank { "Ainda sem descrição pessoal. Carrega no lápis para adicionar a tua bio!" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ProfileStatCounter(value = recipesCount.toString(), label = "Receitas")
                    ProfileStatCounter(value = friendsCount.toString(), label = "Amigos")
                    ProfileStatCounter(value = user.followersCount.toString(), label = "Seguidores")
                    ProfileStatCounter(value = user.followingCount.toString(), label = "A Seguir")
                }
            }
        }
    }
}

@Composable
private fun ProfileStatCounter(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Emerald
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Modal de Edição de Perfil com .imePadding() e scroll seguro.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileBottomSheet(
    user: UserProfileData,
    isUploadingAvatar: Boolean = false,
    onChangePhotoClick: () -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (String, String, String, List<String>) -> Unit
) {
    var displayName by remember(user.displayName) { mutableStateOf(user.displayName) }
    var username by remember(user.username) { mutableStateOf(user.username) }
    var bio by remember(user.bio) { mutableStateOf(user.bio) }
    var selectedInterests by remember(user.preferredCategories) {
        mutableStateOf(user.preferredCategories.toSet())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Editar Perfil",
                style = MaterialTheme.typography.titleLarge,
                color = Emerald,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isUploadingAvatar, onClick = onChangePhotoClick),
                    shape = CircleShape,
                    color = Emerald.copy(alpha = 0.16f),
                    border = BorderStroke(2.dp, Emerald)
                ) {
                    if (!user.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = user.avatarUrl,
                            contentDescription = "Foto de perfil",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = displayName.ifBlank { "CT" }.take(2).uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Foto de Perfil",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isUploadingAvatar) "A carregar foto..." else "Escolhe da galeria ou tira uma foto",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    enabled = !isUploadingAvatar,
                    onClick = onChangePhotoClick,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.2.dp, Emerald),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Emerald)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Alterar")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Nome") },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Identificador (@username)") },
                prefix = { Text("@") },
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Sobre mim") },
                shape = RoundedCornerShape(12.dp),
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Interesses para o Feed 'Para Ti'",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(profileInterestCategories) { category ->
                    val selected = category in selectedInterests
                    FilterChip(
                        selected = selected,
                        onClick = {
                            selectedInterests = if (selected) {
                                selectedInterests - category
                            } else {
                                selectedInterests + category
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Emerald,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White
                        ),
                        leadingIcon = if (selected) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(category) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onSave(displayName, username, bio, selectedInterests.toList()) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald)
                ) {
                    Text("Aplicar Alterações", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Dashboard de Estatísticas do Criador (visualizações, likes, comentários e histograma 0..5 estrelas).
 */
@Composable
fun CreatorStatsDashboard(
    stats: CreatorStats,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Dashboard de Estatísticas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1f ★", stats.averageRating),
                        color = EmeraldDark,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (stats.degraded) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Nota: visualizações parcialmente indisponíveis (recipe-service em modo degradado).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricBox(
                    icon = Icons.Default.Visibility,
                    value = stats.totalViews.toString(),
                    label = "Visualizações",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                MetricBox(
                    icon = Icons.Default.Favorite,
                    value = stats.totalLikes.toString(),
                    label = "Gostos",
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                MetricBox(
                    icon = Icons.Default.ChatBubbleOutline,
                    value = stats.totalComments.toString(),
                    label = "Comentários",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Histograma de Avaliações (0 a 5 Estrelas)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(8.dp))

            val maxCount = (stats.ratingHistogram.values.maxOrNull() ?: 1).coerceAtLeast(1)

            (5 downTo 0).forEach { stars ->
                val count = stats.ratingHistogram[stars] ?: 0
                val fraction = count.toFloat() / maxCount.toFloat()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$stars ★",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(38.dp)
                    )
                    LinearProgressIndicator(
                        progress = { fraction },
                        color = Emerald,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.width(34.dp),
                        textAlign = TextAlign.End
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Emerald,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Cartão de Receita com miniatura fotográfica (clicável para abrir no Feed!).
 */
@Composable
fun RecipeProfileCard(
    recipe: Recipe,
    showAddToCustomListButton: Boolean,
    onCardClick: () -> Unit = {},
    onAddToCustomListClick: (() -> Unit)? = null,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onCardClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (!recipe.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = recipe.photoUrl,
                        contentDescription = recipe.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.RestaurantMenu,
                        contentDescription = null,
                        tint = Emerald
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recipe.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${difficultyPt(recipe.difficulty.name)} • ${recipe.durationMinutes} min • ${recipe.viewsCount} vistas",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showAddToCustomListButton && onAddToCustomListClick != null) {
                IconButton(onClick = onAddToCustomListClick) {
                    Icon(
                        imageVector = Icons.Default.BookmarkAdd,
                        contentDescription = "Organizar nas Listas de Favoritos",
                        tint = Emerald
                    )
                }
            }

            IconButton(onClick = onShareClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Partilhar Receita com Amigo",
                    tint = Emerald
                )
            }
        }
    }
}

/**
 * Perfil de um Colega/Amigo aberto ao clicar no ícone "Olho".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendProfileModal(
    friend: FriendProfile,
    onDismiss: () -> Unit,
    onShareWithFriendClick: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Emerald
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(58.dp),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(1.5.dp, Color.White)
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
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = friend.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${friend.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        onClick = onShareWithFriendClick,
                        shape = RoundedCornerShape(50),
                        color = Color.White
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = null,
                                tint = EmeraldDark,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Partilhar", color = EmeraldDark, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(text = "Sobre mim", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text(text = friend.bio.ifBlank { "Chef da comunidade CookTok." }, style = MaterialTheme.typography.bodyMedium)

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ProfileStatCounter(value = friend.publishedRecipes.size.toString(), label = "Receitas")
                ProfileStatCounter(value = friend.followersCount.toString(), label = "Seguidores")
                ProfileStatCounter(value = friend.followingCount.toString(), label = "A Seguir")
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Receitas Publicadas por ${friend.displayName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (friend.publishedRecipes.isEmpty()) {
                Text(
                    text = "Este colega ainda não tem receitas públicas visíveis.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(friend.publishedRecipes) { recipe ->
                        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(recipe.title, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "Dificuldade: ${difficultyPt(recipe.difficulty.name)} • ${recipe.durationMinutes} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

/**
 * Diálogo para associar uma receita favorita a uma ou mais listas personalizadas.
 */
@Composable
fun ManageRecipeListsDialog(
    recipe: Recipe,
    customLists: List<FavoriteList>,
    onToggleList: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Guardar \"${recipe.title}\" em:", fontWeight = FontWeight.Bold) },
        text = {
            if (customLists.isEmpty()) {
                Text("Ainda não criaste listas personalizadas. Usa o botão '+ Nova Lista' nos Favoritos.")
            } else {
                Column {
                    customLists.forEach { favList ->
                        val isChecked = recipe.id in favList.recipeIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleList(favList.id) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleList(favList.id) },
                                colors = CheckboxDefaults.colors(checkedColor = Emerald)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = favList.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Concluir", color = Emerald, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
fun ShareRecipeDialog(
    friends: List<FriendProfile>,
    availableRecipes: List<Recipe>,
    preselectedRecipe: Recipe?,
    preselectedFriend: FriendProfile?,
    onConfirmShare: (Recipe?, FriendProfile, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRecipe by remember { mutableStateOf(preselectedRecipe ?: availableRecipes.firstOrNull()) }
    var selectedFriend by remember { mutableStateOf(preselectedFriend ?: friends.firstOrNull()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Partilhar / Enviar Mensagem", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (preselectedRecipe == null) {
                    Text("Escolhe uma receita (opcional):", fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedRecipe = null },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedRecipe == null,
                            onClick = { selectedRecipe = null },
                            colors = RadioButtonDefaults.colors(selectedColor = Emerald)
                        )
                        Text("Apenas mensagem de texto")
                    }
                    availableRecipes.take(4).forEach { recipe ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedRecipe = recipe },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedRecipe?.id == recipe.id,
                                onClick = { selectedRecipe = recipe },
                                colors = RadioButtonDefaults.colors(selectedColor = Emerald)
                            )
                            Text(recipe.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Text("Receita: ${preselectedRecipe.title}", fontWeight = FontWeight.SemiBold)
                }

                if (preselectedFriend == null) {
                    if (friends.isEmpty()) {
                        Text(
                            text = "Ainda não tens amigos mútuos. Quando alguém te seguir de volta, podes enviar-lhe receitas aqui.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("Seleciona o amigo:", fontWeight = FontWeight.SemiBold)
                        friends.forEach { friend ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFriend = friend },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedFriend?.id == friend.id,
                                    onClick = { selectedFriend = friend },
                                    colors = RadioButtonDefaults.colors(selectedColor = Emerald)
                                )
                                Text("${friend.displayName} (@${friend.username})")
                            }
                        }
                    }
                } else {
                    Text("Para: ${preselectedFriend.displayName} (@${preselectedFriend.username})", fontWeight = FontWeight.SemiBold)
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Mensagem") },
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val canSend = selectedFriend != null && (selectedRecipe != null || note.isNotBlank())
            Button(
                enabled = canSend,
                onClick = {
                    val f = selectedFriend
                    if (f != null) {
                        onConfirmShare(selectedRecipe, f, note)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Emerald)
            ) {
                Text("Enviar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * BottomSheet para escolher a origem da foto de perfil (Galeria, Câmara ou Remover).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfilePhotoPickerBottomSheet(
    hasCurrentPhoto: Boolean,
    onPickFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Foto de Perfil",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Personaliza o teu perfil com uma fotografia.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
                onClick = onPickFromGallery,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Emerald)
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Escolher da Galeria",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Surface(
                onClick = onTakePhoto,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = Emerald)
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "Tirar Fotografia",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (hasCurrentPhoto) {
                Surface(
                    onClick = onRemovePhoto,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Remover Foto Atual",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
