package com.example.feed

import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.model.FavoriteList
import kotlinx.coroutines.delay
import java.util.Locale

private val FeedEmerald = Color(0xFF1E8E52)
private val FeedEmeraldDark = Color(0xFF156E3E)
private val FeedLikeRed = Color(0xFFFF3B5C)
private val FeedStarGold = Color(0xFFFFB800)

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000f)
    else -> count.toString()
}

private fun difficultyLabelPt(raw: String): String = when (raw.uppercase(Locale.US)) {
    "EASY" -> "Fácil"
    "MEDIUM" -> "Média"
    "HARD" -> "Difícil"
    else -> raw
}

/**
 * Página full-screen estilo TikTok + Figma CookTok com reprodução real de Vídeo (ExoPlayer)
 * ou Foto (Coil), double-tap para gostar, pause suave e transição sem flash preto.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun CookTokFeedPage(
    item: FeedRecipeItem,
    isCurrentPage: Boolean,
    isFollowingAuthor: Boolean,
    isGuest: Boolean,
    onToggleFollow: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenRating: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenRecipeDetails: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenAuthorProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val gradientColors = remember(item.category) {
        when (item.category) {
            "Massas" -> listOf(Color(0xFF2B1810), Color(0xFF5A2D1A), Color(0xFF120B08))
            "Sobremesas" -> listOf(Color(0xFF291426), Color(0xFF54234A), Color(0xFF110910))
            "Tradicional" -> listOf(Color(0xFF12281D), Color(0xFF1E5137), Color(0xFF0A140F))
            "Rápidas & Snacks" -> listOf(Color(0xFF172436), Color(0xFF284163), Color(0xFF0B1018))
            else -> listOf(Color(0xFF1E1B16), Color(0xFF3E3427), Color(0xFF0E0D0B))
        }
    }

    var isVideoPaused by remember(item.recipe.id) { mutableStateOf(false) }
    var isMuted by remember(item.recipe.id) { mutableStateOf(false) }
    var videoFailed by remember(item.recipe.id) { mutableStateOf(false) }
    var firstFrameRendered by remember(item.recipe.id) { mutableStateOf(false) }
    var retryCounter by remember(item.recipe.id) { mutableIntStateOf(0) }
    var showDoubleTapHeart by remember { mutableStateOf(false) }

    LaunchedEffect(showDoubleTapHeart) {
        if (showDoubleTapHeart) {
            delay(750)
            showDoubleTapHeart = false
        }
    }

    // Quando sai/regressa a uma página, limpa pausa, erro transitório e estado de primeiro frame
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            isVideoPaused = false
            firstFrameRendered = false
        } else if (videoFailed) {
            videoFailed = false
            retryCounter += 1
        }
    }

    val videoUrl = item.recipe.videoUrl
    val photoUrl = item.recipe.photoUrl
    val hasActiveVideo = !videoUrl.isNullOrBlank() && isCurrentPage && !videoFailed

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors))
            .pointerInput(item.recipe.id, videoUrl, videoFailed, item.isLikedByMe) {
                detectTapGestures(
                    onTap = {
                        if (!videoUrl.isNullOrBlank() && !videoFailed) {
                            isVideoPaused = !isVideoPaused
                        }
                    },
                    onDoubleTap = {
                        showDoubleTapHeart = true
                        if (!item.isLikedByMe) {
                            onToggleLike()
                        }
                    }
                )
            }
    ) {
        // 1. Camada de Foto (capa imediata enquanto o vídeo carrega ou fallback natural)
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = item.recipe.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 2. Camada de Vídeo real via Media3 ExoPlayer com TextureView (compatível com alpha/VerticalPager)
        if (hasActiveVideo && videoUrl != null) {
            val exoPlayer = remember(videoUrl, retryCounter) {
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(10_000)
                    .setReadTimeoutMs(15_000)
                    .setUserAgent("CookTok-Android/1.0")
                val dataSourceFactory = DefaultDataSource.Factory(context, httpFactory)

                ExoPlayer.Builder(context)
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
                    .build()
                    .apply {
                        setMediaItem(MediaItem.fromUri(videoUrl))
                        repeatMode = Player.REPEAT_MODE_ONE
                        playWhenReady = true
                        prepare()
                    }
            }

            DisposableEffect(exoPlayer, lifecycleOwner) {
                val playerListener = object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        firstFrameRendered = true
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.e(
                            "CookTokPlayer",
                            "Falha a reproduzir vídeo (${item.recipe.id}): $videoUrl -> ${error.errorCodeName}: ${error.message}",
                            error
                        )
                        videoFailed = true
                        firstFrameRendered = false
                    }
                }
                val lifecycleObserver = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> exoPlayer.pause()
                        Lifecycle.Event.ON_RESUME -> if (!isVideoPaused) exoPlayer.play()
                        else -> Unit
                    }
                }
                exoPlayer.addListener(playerListener)
                lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
                    exoPlayer.removeListener(playerListener)
                    exoPlayer.release()
                }
            }

            LaunchedEffect(isVideoPaused, isMuted) {
                exoPlayer.volume = if (isMuted) 0f else 1f
                if (isVideoPaused) exoPlayer.pause() else exoPlayer.play()
            }

            val videoAlpha by animateFloatAsState(
                targetValue = if (firstFrameRendered) 1f else 0f,
                animationSpec = tween(durationMillis = 220),
                label = "videoFadeIn"
            )

            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(
                        R.layout.cooktok_player_view,
                        null,
                        false
                    ) as PlayerView).apply {
                        player = exoPlayer
                        useController = false
                        setKeepContentOnPlayerReset(true)
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(videoAlpha)
            )

            // Indicador discreto enquanto um post só de vídeo faz buffer do primeiro frame
            if (!firstFrameRendered && photoUrl.isNullOrBlank()) {
                CircularProgressIndicator(
                    color = FeedEmerald,
                    strokeWidth = 3.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(36.dp)
                )
            }
        }

        // 3. Gradiente inferior cinematográfico para legibilidade sem escurecer o prato
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.46f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.85f)
                        )
                    )
                )
        )

        // 4. Animação de pausa ao centro
        AnimatedVisibility(
            visible = isVideoPaused && hasActiveVideo,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                modifier = Modifier.size(68.dp),
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Retomar Vídeo",
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }
        }

        // 5. Animação de coração ao fazer Double-Tap (estilo TikTok)
        AnimatedVisibility(
            visible = showDoubleTapHeart,
            enter = scaleIn(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            ) + fadeIn(),
            exit = scaleOut(targetScale = 1.3f) + fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = FeedLikeRed.copy(alpha = 0.92f),
                modifier = Modifier.size(104.dp)
            )
        }

        // 6. Se não houver foto E o vídeo falhar, oferece um botão discreto para tentar novamente
        if (videoFailed && photoUrl.isNullOrBlank()) {
            Surface(
                onClick = {
                    videoFailed = false
                    retryCounter += 1
                },
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Tocar para recarregar vídeo",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        // 7. Coluna direita de interações estilo TikTok (acima da barra flutuante)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 12.dp, bottom = 104.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val likeScale by animateFloatAsState(
                targetValue = if (item.isLikedByMe) 1.12f else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "likeScale"
            )

            FeedActionButton(
                icon = if (item.isLikedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                tint = if (item.isLikedByMe) FeedLikeRed else Color.White,
                label = formatCompactCount(item.likesCount),
                iconModifier = Modifier.scale(likeScale),
                onClick = onToggleLike
            )

            FeedActionButton(
                icon = Icons.Outlined.ChatBubbleOutline,
                tint = Color.White,
                label = formatCompactCount(item.commentsCount),
                onClick = onOpenComments
            )

            FeedActionButton(
                icon = if (item.myStarRating != null) Icons.Filled.Star else Icons.Outlined.StarOutline,
                tint = if (item.myStarRating != null) FeedStarGold else Color.White,
                label = String.format(Locale.US, "%.1f", item.averageRating),
                onClick = onOpenRating
            )

            FeedActionButton(
                icon = if (item.isFavoriteByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                tint = if (item.isFavoriteByMe) FeedEmerald else Color.White,
                label = if (item.isFavoriteByMe) "Guardada" else "Guardar",
                onClick = onToggleFavorite
            )

            FeedActionButton(
                icon = Icons.AutoMirrored.Filled.Send,
                tint = Color.White,
                label = "Partilhar",
                onClick = onOpenShare
            )

            if (hasActiveVideo && firstFrameRendered) {
                Surface(
                    onClick = { isMuted = !isMuted },
                    modifier = Modifier.size(36.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.36f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isMuted) {
                                Icons.AutoMirrored.Filled.VolumeOff
                            } else {
                                Icons.AutoMirrored.Filled.VolumeUp
                            },
                            contentDescription = if (isMuted) "Ativar Som" else "Silenciar",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 8. Bloco inferior esquerdo (estilo Figma: @utilizador_x + pílulas Seguir & Ver Receita + detalhes)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .fillMaxWidth(0.77f)
                .padding(start = 16.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Pill de categoria + tempo + dificuldade
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.38f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            ) {
                Text(
                    text = "${item.category} • ${item.recipe.durationMinutes} min • ${difficultyLabelPt(item.recipe.difficulty.name)}",
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            // Autor (@username + visualizações) — clicável para abrir a página pública do utilizador
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenAuthorProfile)
                    .padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(34.dp),
                    shape = CircleShape,
                    color = FeedEmerald,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = item.authorDisplayName.take(2).uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "@${item.authorUsername}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val locationSuffix = item.recipe.locationName?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                    Text(
                        text = "${formatCompactCount(item.viewsCount)} vistas$locationSuffix",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Título + descrição concisa
            Text(
                text = item.recipe.title,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = item.description,
                color = Color.White.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Pílulas lado-a-lado do Figma: "Seguir" e "Ver Receita"
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val followBg by animateColorAsState(
                    targetValue = if (isFollowingAuthor && !isGuest) {
                        Color.White.copy(alpha = 0.24f)
                    } else {
                        FeedEmerald
                    },
                    label = "followBg"
                )
                Surface(
                    onClick = onToggleFollow,
                    shape = RoundedCornerShape(50),
                    color = followBg,
                    border = if (isFollowingAuthor && !isGuest) {
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                    } else null
                ) {
                    Text(
                        text = if (isFollowingAuthor && !isGuest) "A Seguir ✓" else "Seguir",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }

                Surface(
                    onClick = onOpenRecipeDetails,
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFF2F4F3).copy(alpha = 0.94f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestaurantMenu,
                            contentDescription = null,
                            tint = Color(0xFF111413),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Ver Receita",
                            color = Color(0xFF111413),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedActionButton(
    icon: ImageVector,
    tint: Color,
    label: String,
    onClick: () -> Unit,
    iconModifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Surface(
            modifier = Modifier.size(44.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.28f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = iconModifier.size(26.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Caixa de Detalhes da Receita ("Ver Receita" inspirada no Figma ver-receita):
 * foto de destaque, título bold, avaliação em estrelas, métricas, Curiosidades, Ingredientes e Preparação.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailsBottomSheet(
    item: FeedRecipeItem,
    onOpenAuthorProfile: () -> Unit = {},
    onOpenRating: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            if (!item.recipe.photoUrl.isNullOrBlank()) {
                item {
                    AsyncImage(
                        model = item.recipe.photoUrl,
                        contentDescription = item.recipe.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.recipe.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "@${item.authorUsername}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FeedEmerald,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenAuthorProfile)
                                .padding(vertical = 2.dp)
                        )
                        Text("•", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = item.category,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Linha de estrelas clicável (como no Figma: ★★★★★ Avalia)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenRating)
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        val filledStars = item.averageRating.toInt().coerceIn(0, 5)
                        (1..5).forEach { s ->
                            Icon(
                                imageVector = if (s <= filledStars) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                contentDescription = null,
                                tint = if (s <= filledStars) FeedStarGold else Color(0xFFA8A8A8),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f • Avaliar", item.averageRating),
                            style = MaterialTheme.typography.labelLarge,
                            color = FeedEmerald
                        )
                    }
                }
            }

            // Métricas (Tempo, Porções, Dificuldade)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecipeMetricChip(
                        icon = Icons.Outlined.Schedule,
                        text = "${item.recipe.durationMinutes} min",
                        modifier = Modifier.weight(1f)
                    )
                    RecipeMetricChip(
                        icon = Icons.Outlined.Group,
                        text = "${item.servings} porções",
                        modifier = Modifier.weight(1f)
                    )
                    RecipeMetricChip(
                        icon = Icons.Outlined.WorkspacePremium,
                        text = difficultyLabelPt(item.recipe.difficulty.name),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Secção Curiosidades (como no Figma: ❓ - Curiosidades)
            if (!item.recipe.curiosities.isNullOrBlank()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Curiosidades",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = FeedEmeraldDark
                            )
                            Text(
                                text = item.recipe.curiosities!!,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }

            item {
                Text(
                    text = "Ingredientes (${item.ingredientNames.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(item.ingredientNames) { ing ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(FeedEmerald)
                    )
                    Text(text = ing, style = MaterialTheme.typography.bodyMedium)
                }
            }

            item { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }

            item {
                Text(
                    text = "Modo de Preparação",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(item.preparationSteps.indices.toList()) { idx ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Surface(
                        modifier = Modifier.size(24.dp),
                        shape = CircleShape,
                        color = FeedEmerald
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${idx + 1}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        text = item.preparationSteps[idx],
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun RecipeMetricChip(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = FeedEmerald)
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Modal de Comentários com suporte a teclado (.imePadding) e design limpo estilo Figma.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedCommentsBottomSheet(
    item: FeedRecipeItem,
    isGuest: Boolean,
    isLoading: Boolean = false,
    onAddComment: (String) -> Unit,
    onLoginClick: () -> Unit,
    onDismiss: () -> Unit
) {
    var commentDraft by remember { mutableStateOf("") }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = "Comentários (${item.comments.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (isLoading && item.comments.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = FeedEmerald, modifier = Modifier.size(28.dp))
                }
            } else if (item.comments.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "Ainda sem comentários. Sê o primeiro a partilhar a tua opinião!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(item.comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                modifier = Modifier.size(34.dp),
                                shape = CircleShape,
                                color = FeedEmerald.copy(alpha = 0.16f)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = comment.authorUsername.take(2).uppercase(),
                                        color = FeedEmeraldDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "@${comment.authorUsername}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = FeedEmerald
                                        )
                                        Text(
                                            text = comment.timestampLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(text = comment.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (isGuest) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = FeedEmeraldDark)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Inicia sessão para comentar.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onLoginClick) {
                            Text("Entrar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        placeholder = { Text("Adicionar um comentário...") },
                        shape = RoundedCornerShape(50),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        enabled = commentDraft.isNotBlank(),
                        onClick = {
                            onAddComment(commentDraft)
                            commentDraft = ""
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = FeedEmerald,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar Comentário")
                    }
                }
            }
        }
    }
}

/**
 * Diálogo de Avaliação de 0 a 5 Estrelas.
 */
@Composable
fun StarRatingDialog(
    item: FeedRecipeItem,
    onSubmitRating: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedStars by remember(item.recipe.id) { mutableIntStateOf(item.myStarRating ?: 5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Avaliar \"${item.recipe.title}\"", fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Escolhe a tua pontuação de 0 a 5 estrelas:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { selectedStars = star }) {
                            Icon(
                                imageVector = if (star <= selectedStars) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "$star estrelas",
                                tint = if (star <= selectedStars) FeedStarGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
                TextButton(onClick = { selectedStars = 0 }) {
                    Text("Atribuir 0 estrelas (Não gostei)")
                }
                Text(
                    text = "Selecionado: $selectedStars ★",
                    fontWeight = FontWeight.Bold,
                    color = FeedEmerald
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitRating(selectedStars) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FeedEmerald)
            ) {
                Text("Submeter")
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
 * BottomSheet de Filtros redesenhada com base no Figma ("filtros"):
 * secções centradas, grelhas de 2 colunas de pílulas cápsula com rebordo verde esmeralda
 * que animam suavemente para preenchimento verde sólido quando selecionadas.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedFiltersBottomSheet(
    currentFilter: FeedFilterState,
    isGuest: Boolean,
    onApply: (FeedFilterState) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftMinRating by remember(currentFilter) { mutableStateOf(currentFilter.minRating) }
    var draftCategory by remember(currentFilter) { mutableStateOf(currentFilter.selectedCategory) }
    var draftMaxDuration by remember(currentFilter) { mutableStateOf(currentFilter.maxDurationMinutes) }
    var draftDifficulty by remember(currentFilter) { mutableStateOf(currentFilter.selectedDifficulty) }
    var draftSort by remember(currentFilter) { mutableStateOf(currentFilter.sortMode) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            // Cabeçalho
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Filtros do Feed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    Text("Repor", color = FeedEmerald, fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 1. Categoria (grelha 2 colunas estilo Figma)
                FilterSectionTitle("Tipo de Prato")
                EmeraldPillGrid(
                    options = listOf(null to "Todas") + defaultFeedCategories.map { it to it },
                    isSelected = { draftCategory == it },
                    onSelect = { cat -> draftCategory = if (draftCategory == cat) null else cat }
                )

                // 2. Tempo de Preparação (como no Figma!)
                FilterSectionTitle("Tempo de Preparação")
                EmeraldPillGrid(
                    options = listOf(
                        null to "Qualquer",
                        15 to "Até 15 min",
                        30 to "Até 30 min",
                        45 to "Até 45 min",
                        60 to "Até 60 min"
                    ),
                    isSelected = { draftMaxDuration == it },
                    onSelect = { draftMaxDuration = it }
                )

                // 3. Dificuldade (como no Figma!)
                FilterSectionTitle("Dificuldade")
                EmeraldPillGrid(
                    options = listOf(
                        null to "Todas",
                        "Fácil" to "Fácil",
                        "Média" to "Média",
                        "Difícil" to "Difícil"
                    ),
                    isSelected = { draftDifficulty == it },
                    onSelect = { diff -> draftDifficulty = if (draftDifficulty == diff) null else diff }
                )

                // 4. Rating Mínimo
                FilterSectionTitle("Rating Mínimo")
                EmeraldPillGrid(
                    options = listOf(
                        null to "Todos",
                        3.5f to "≥ 3.5 ★",
                        4.0f to "≥ 4.0 ★",
                        4.5f to "≥ 4.5 ★"
                    ),
                    isSelected = { draftMinRating == it },
                    onSelect = { draftMinRating = it }
                )

                // 5. Ordenação
                FilterSectionTitle(
                    if (isGuest) "Ordenação (Top Ratings por defeito)" else "Ordenar Feed"
                )
                EmeraldPillGrid(
                    options = FeedSortMode.entries.map { it to it.label },
                    isSelected = { draftSort == it },
                    onSelect = { draftSort = it }
                )

                Spacer(modifier = Modifier.height(6.dp))
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Botão CTA Verde Esmeralda sólido (como no Figma: "Aplicar Filtros")
            Button(
                onClick = {
                    onApply(
                        FeedFilterState(
                            minRating = draftMinRating,
                            selectedCategory = draftCategory,
                            maxDurationMinutes = draftMaxDuration,
                            selectedDifficulty = draftDifficulty,
                            sortMode = draftSort
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FeedEmerald,
                    contentColor = Color.White
                )
            ) {
                Text(
                    text = "Aplicar Filtros",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FilterSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun <T> EmeraldPillGrid(
    options: List<Pair<T, String>>,
    isSelected: (T) -> Boolean,
    onSelect: (T) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
            ) {
                rowItems.forEach { (value, label) ->
                    val selected = isSelected(value)
                    val bgColor by animateColorAsState(
                        targetValue = if (selected) FeedEmerald else MaterialTheme.colorScheme.surface,
                        label = "pillBg"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color.White else FeedEmeraldDark,
                        label = "pillText"
                    )
                    Surface(
                        onClick = { onSelect(value) },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        shape = RoundedCornerShape(50),
                        color = bgColor,
                        border = BorderStroke(1.5.dp, FeedEmerald)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = label,
                                color = textColor,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * BottomSheet de Amigos no Feed com cartões verde esmeralda (como no Figma "amigos").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedFriendsListSheet(
    friends: List<FeedFriend>,
    followedAuthorIds: Set<String>,
    onInspectFriend: (FeedFriend) -> Unit,
    onToggleFollow: (FeedFriend) -> Unit,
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
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Amigos (${friends.size})",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Seguimento mútuo — toca no olho para abrir o perfil.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (friends.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = "Ainda não tens amigos mútuos. Para alguém aparecer aqui, vocês precisam de se seguir mutuamente!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(friends, key = { it.id }) { friend ->
                        val isFollowing = friend.id in followedAuthorIds
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onInspectFriend(friend) },
                            shape = RoundedCornerShape(14.dp),
                            color = FeedEmerald
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.size(44.dp),
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.22f),
                                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f))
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
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${friend.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.82f)
                                    )
                                }
                                Surface(
                                    onClick = { onToggleFollow(friend) },
                                    shape = RoundedCornerShape(50),
                                    color = Color.White.copy(alpha = if (isFollowing) 0.22f else 0.95f)
                                ) {
                                    Text(
                                        text = if (isFollowing) "A Seguir" else "Seguir",
                                        color = if (isFollowing) Color.White else FeedEmeraldDark,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                IconButton(onClick = { onInspectFriend(friend) }) {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = "Ver Perfil de ${friend.displayName}",
                                        tint = Color.White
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

/**
 * Perfil do Colega aberto pelo ícone "Olho" a partir da lista de Amigos do Feed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedFriendProfileSheet(
    friend: FeedFriend,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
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
                .padding(bottom = 28.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = FeedEmerald
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(56.dp),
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
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${friend.username}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Surface(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(50),
                        color = Color.White
                    ) {
                        Text(
                            text = if (isFollowing) "A Seguir ✓" else "Seguir",
                            color = FeedEmeraldDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text("Sobre mim", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = friend.bio.ifBlank { "Chef da comunidade CookTok." },
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${friend.publishedRecipes.size} Receitas • ${friend.followersCount} Seguidores • ${friend.followingCount} A Seguir",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            Text("Receitas Publicadas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            if (friend.publishedRecipes.isEmpty()) {
                Text("Sem receitas públicas visíveis.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                friend.publishedRecipes.forEach { recipe ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(recipe.title, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Dificuldade: ${difficultyLabelPt(recipe.difficulty.name)} • ${recipe.durationMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Diálogo de Partilha Direta de uma receita do Feed com um Amigo.
 */
@Composable
fun FeedShareDialog(
    item: FeedRecipeItem,
    friends: List<FeedFriend>,
    onConfirmShare: (FeedFriend) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFriend by remember(friends) { mutableStateOf(friends.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Partilhar \"${item.recipe.title}\"", fontWeight = FontWeight.Bold) },
        text = {
            if (friends.isEmpty()) {
                Text(
                    text = "Ainda não tens amigos mútuos para partilha direta. Quando te seguirem de volta, aparecem aqui!",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column {
                    Text("Seleciona um amigo:", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    friends.forEach { friend ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedFriend = friend },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedFriend?.id == friend.id,
                                onClick = { selectedFriend = friend },
                                colors = RadioButtonDefaults.colors(selectedColor = FeedEmerald)
                            )
                            Text("${friend.displayName} (@${friend.username})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedFriend != null,
                onClick = { selectedFriend?.let(onConfirmShare) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FeedEmerald)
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
 * Janela compacta (BottomSheet) aberta ao tocar no botão Guardar do Feed:
 * permite guardar/remover dos Favoritos Gerais e/ou associar a Listas Personalizadas
 * (incluindo criar uma nova lista no momento).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveRecipeBottomSheet(
    item: FeedRecipeItem,
    customLists: List<FavoriteList>,
    onToggleGeneralFavorite: () -> Unit,
    onToggleCustomList: (String) -> Unit,
    onCreateListAndSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var showNewListInput by remember { mutableStateOf(false) }
    var newListName by remember { mutableStateOf("") }
    val isInGeneralFavorites = item.recipe.isFavorite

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
        ) {
            Text(
                text = "Guardar Receita",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = item.recipe.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 1. Favoritos (Geral)
            Surface(
                onClick = onToggleGeneralFavorite,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (isInGeneralFavorites) FeedEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isInGeneralFavorites) FeedEmerald else Color.Transparent
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(38.dp),
                        shape = CircleShape,
                        color = if (isInGeneralFavorites) FeedEmerald else MaterialTheme.colorScheme.surface
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isInGeneralFavorites) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = null,
                                tint = if (isInGeneralFavorites) Color.White else FeedEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Favoritos (Geral)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isInGeneralFavorites) "Guardada nos teus favoritos gerais" else "Guardar na coleção principal",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(
                        checked = isInGeneralFavorites,
                        onCheckedChange = { onToggleGeneralFavorite() },
                        colors = CheckboxDefaults.colors(checkedColor = FeedEmerald)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "As Minhas Listas",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { showNewListInput = !showNewListInput }) {
                    Icon(
                        imageVector = if (showNewListInput) Icons.Default.Close else Icons.Default.Add,
                        contentDescription = null,
                        tint = FeedEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showNewListInput) "Fechar" else "Nova Lista",
                        color = FeedEmerald,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            AnimatedVisibility(visible = showNewListInput) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newListName,
                        onValueChange = { newListName = it },
                        placeholder = { Text("Ex: Jantares Rápidos") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = newListName.isNotBlank(),
                        onClick = {
                            onCreateListAndSave(newListName)
                            newListName = ""
                            showNewListInput = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = FeedEmerald)
                    ) {
                        Text("Criar")
                    }
                }
            }

            if (customLists.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "Ainda não criaste listas personalizadas. Toca em \"+ Nova Lista\" para organizar as tuas receitas!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(customLists, key = { it.id }) { list ->
                        val isInList = item.recipe.id in list.recipeIds
                        Surface(
                            onClick = { onToggleCustomList(list.id) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isInList) FeedEmerald.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isInList) FeedEmerald.copy(alpha = 0.6f) else Color.Transparent
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = FeedEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = list.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${list.recipeIds.size} receita(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = isInList,
                                    onCheckedChange = { onToggleCustomList(list.id) },
                                    colors = CheckboxDefaults.colors(checkedColor = FeedEmerald)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FeedEmerald)
            ) {
                Text("Concluir", fontWeight = FontWeight.Bold)
            }
        }
    }
}
