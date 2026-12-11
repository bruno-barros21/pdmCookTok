package com.example.creation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val FormEmerald = Color(0xFF1E8E52)

/**
 * Helper de FileProvider:
 * Cria um ficheiro temporário na cache privada da app e devolve um content:// URI seguro.
 */
object CreationMediaFileHelper {
    fun createTempMediaUri(context: Context, mediaType: MediaType): Uri {
        val dir = File(context.cacheDir, "creation_media").apply { mkdirs() }
        val extension = if (mediaType == MediaType.PHOTO) ".jpg" else ".mp4"
        val prefix = if (mediaType == MediaType.PHOTO) "cooktok_photo_" else "cooktok_video_"
        val tempFile = File.createTempFile(prefix, extension, dir)
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, tempFile)
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Ecrã de bloqueio para Visitantes (sem conta).
 */
@Composable
fun GuestCreationGate(
    onCreateAccountClick: () -> Unit,
    onBackClick: () -> Unit,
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
            modifier = Modifier.size(84.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(38.dp),
                    tint = FormEmerald
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Cria conta para publicares receitas",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Visitantes podem explorar o Feed e pesquisar receitas, mas apenas utilizadores registados podem publicar novos CookToks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onCreateAccountClick,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FormEmerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Criar Conta / Iniciar Sessão", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onBackClick,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.5.dp, FormEmerald),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = FormEmerald),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Voltar Atrás")
        }
    }
}

/**
 * Cartão de seleção e pré-visualização de Foto ou Vídeo Curto.
 */
@Composable
fun MediaCaptureCard(
    selectedMedia: SelectedMedia?,
    onSelectMediaClick: () -> Unit,
    onRemoveMediaClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var previewBitmap by remember(selectedMedia?.uriString) { mutableStateOf<ImageBitmap?>(null) }
    var videoDurationLabel by remember(selectedMedia?.uriString) { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedMedia) {
        previewBitmap = null
        videoDurationLabel = null
        if (selectedMedia == null) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(selectedMedia.uriString)
                if (selectedMedia.type == MediaType.PHOTO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bmp = BitmapFactory.decodeStream(stream, null, options)
                        previewBitmap = bmp?.asImageBitmap()
                    }
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val frame = retriever.getFrameAtTime(0)
                        previewBitmap = frame?.asImageBitmap()
                        val durationMs = retriever.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION
                        )?.toLongOrNull()
                        if (durationMs != null) {
                            val totalSeconds = (durationMs / 1000).toInt()
                            val mins = totalSeconds / 60
                            val secs = totalSeconds % 60
                            videoDurationLabel = String.format(Locale.US, "%d:%02d", mins, secs)
                        }
                    } finally {
                        retriever.release()
                    }
                }
            } catch (_: Exception) {
                previewBitmap = null
            }
        }
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 3.dp)
    ) {
        if (selectedMedia == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectMediaClick)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AddAPhoto,
                            contentDescription = null,
                            modifier = Modifier.size(30.dp),
                            tint = FormEmerald
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Seleciona uma foto ou vídeo curto",
                    style = MaterialTheme.typography.titleMedium,
                    color = FormEmerald,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Toca para escolher da Galeria ou abrir a Câmara em direto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Column(modifier = Modifier.padding(14.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Pré-visualização da receita",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (selectedMedia.type == MediaType.VIDEO) {
                                    Icons.Default.Videocam
                                } else {
                                    Icons.Default.Image
                                },
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = FormEmerald
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${selectedMedia.type.label} pronto(a) para publicar",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    if (selectedMedia.type == MediaType.VIDEO) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.68f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = videoDurationLabel ?: "Vídeo Curto",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.58f)
                    ) {
                        Text(
                            text = "${selectedMedia.type.label} • ${selectedMedia.source.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onSelectMediaClick,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, FormEmerald),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = FormEmerald),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Alterar Média")
                    }
                    OutlinedButton(
                        onClick = onRemoveMediaClick,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remover")
                    }
                }
            }
        }
    }
}

/**
 * UI de Fallback quando o utilizador recusa a permissão de Câmara.
 */
@Composable
fun CameraPermissionDeniedFallbackCard(
    onUseGalleryFallbackClick: () -> Unit,
    onOpenAppSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.NoPhotography,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Acesso à Câmara Indisponível",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Sem permissão de câmara não é possível gravar em direto, mas podes escolher qualquer foto ou vídeo curto da tua Galeria, ou ativar nas Definições.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onUseGalleryFallbackClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FormEmerald),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escolher da Galeria")
                }
                OutlinedButton(
                    onClick = onOpenAppSettingsClick,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Definições")
                }
            }
        }
    }
}

/**
 * BottomSheet que dá a escolher entre Galeria e Câmara.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaSourcePickerBottomSheet(
    onPickPhotoFromGallery: () -> Unit,
    onTakePhotoWithCamera: () -> Unit,
    onPickVideoFromGallery: () -> Unit,
    onRecordVideoWithCamera: () -> Unit,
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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Adicionar Conteúdo da Receita",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Fotografia",
                style = MaterialTheme.typography.labelLarge,
                color = FormEmerald,
                fontWeight = FontWeight.SemiBold
            )
            MediaOptionRow(
                icon = Icons.Default.PhotoLibrary,
                title = "Escolher Foto da Galeria",
                subtitle = "Usa o Photo Picker do Android (sem permissões invasivas)",
                onClick = onPickPhotoFromGallery
            )
            MediaOptionRow(
                icon = Icons.Default.PhotoCamera,
                title = "Tirar Foto com a Câmara",
                subtitle = "Captura em direto (requer permissão de Câmara)",
                onClick = onTakePhotoWithCamera
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "Vídeo Curto (CookTok)",
                style = MaterialTheme.typography.labelLarge,
                color = FormEmerald,
                fontWeight = FontWeight.SemiBold
            )
            MediaOptionRow(
                icon = Icons.Default.VideoLibrary,
                title = "Escolher Vídeo Curto da Galeria",
                subtitle = "Seleciona um vídeo já gravado no dispositivo",
                onClick = onPickVideoFromGallery
            )
            MediaOptionRow(
                icon = Icons.Default.Videocam,
                title = "Gravar Vídeo Curto com a Câmara",
                subtitle = "Gravação em direto (requer permissão de Câmara)",
                onClick = onRecordVideoWithCamera
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun MediaOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FormEmerald,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

/**
 * Diálogo de Rationale claro e em contexto para permissão de Câmara.
 */
@Composable
fun CameraPermissionRationaleDialog(
    mediaType: MediaType,
    onConfirmRequest: () -> Unit,
    onFallbackToGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        icon = { Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = FormEmerald) },
        title = { Text("Permissão de Câmara Necessária", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "O CookTok precisa de acesso à câmara apenas neste momento para ${
                    if (mediaType == MediaType.PHOTO) "tirares a fotografia" else "gravares o vídeo curto"
                } da tua receita. Se preferires não conceder acesso, podes escolher um ficheiro da Galeria."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmRequest,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FormEmerald)
            ) {
                Text("Permitir Câmara")
            }
        },
        dismissButton = {
            TextButton(onClick = onFallbackToGallery) {
                Text("Usar Galeria")
            }
        }
    )
}

/**
 * Formulário completo de detalhes da receita com key(id) estável para escrita sem perda de foco.
 */
@Composable
fun RecipeDetailsFormSection(
    state: CreationUiState,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCuriositiesChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onPrepTimeChange: (String) -> Unit,
    onServingsChange: (String) -> Unit,
    onDifficultySelected: (RecipeDifficultyOption) -> Unit,
    onAddIngredient: () -> Unit,
    onOpenIngredientPicker: (String) -> Unit,
    onUpdateIngredient: (String, String?, String?, String?, String?) -> Unit,
    onRemoveIngredient: (String) -> Unit,
    onAddStep: () -> Unit,
    onUpdateStep: (String, String) -> Unit,
    onRemoveStep: (String) -> Unit
) {
    val fieldShape = RoundedCornerShape(12.dp)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Completa os detalhes da receita",
            style = MaterialTheme.typography.titleMedium,
            color = FormEmerald,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = state.title,
            onValueChange = onTitleChange,
            label = { Text("Título da Receita *") },
            placeholder = { Text("Ex: Lasanha de Frango Cremosa") },
            shape = fieldShape,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.description,
            onValueChange = onDescriptionChange,
            label = { Text("Descrição") },
            placeholder = { Text("Breve apresentação do prato...") },
            shape = fieldShape,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = state.curiosities,
            onValueChange = onCuriositiesChange,
            label = { Text("Curiosidades / Dicas do Chef") },
            placeholder = { Text("Ex: Origem do prato ou segredo de confeção...") },
            shape = fieldShape,
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
        )

        // Categoria
        Column {
            Text(
                text = "Categoria",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(defaultCreationCategories) { cat ->
                    val selected = state.category == cat
                    FilterChip(
                        selected = selected,
                        onClick = { onCategorySelected(cat) },
                        shape = RoundedCornerShape(50),
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = FormEmerald,
                            selectedLabelColor = Color.White
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = FormEmerald.copy(alpha = 0.6f),
                            selectedBorderColor = FormEmerald
                        )
                    )
                }
            }
        }

        // Tempo (min) e Porções
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = state.prepTimeMinutesInput,
                onValueChange = onPrepTimeChange,
                label = { Text("Tempo (min) *") },
                shape = fieldShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, tint = FormEmerald) },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.servingsInput,
                onValueChange = onServingsChange,
                label = { Text("Porções *") },
                shape = fieldShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                leadingIcon = { Icon(Icons.Default.People, contentDescription = null, tint = FormEmerald) },
                modifier = Modifier.weight(1f)
            )
        }

        // Dificuldade
        Column {
            Text(
                text = "Dificuldade",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecipeDifficultyOption.entries.forEach { diff ->
                    val selected = state.difficulty == diff
                    Surface(
                        onClick = { onDifficultySelected(diff) },
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp),
                        shape = RoundedCornerShape(50),
                        color = if (selected) FormEmerald else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.3.dp, FormEmerald)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = diff.label,
                                color = if (selected) Color.White else FormEmerald,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // Ingredientes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ingredientes *",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onAddIngredient) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = FormEmerald)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Adicionar", color = FormEmerald, fontWeight = FontWeight.SemiBold)
            }
        }

        state.ingredients.forEachIndexed { index, item ->
            key(item.id) {
                IngredientDraftCard(
                    index = index,
                    item = item,
                    availableInventoryIngredients = state.availableInventoryIngredients,
                    canRemove = state.ingredients.size > 1,
                    onOpenInventoryPicker = { onOpenIngredientPicker(item.id) },
                    onNameChange = { onUpdateIngredient(item.id, it, null, null, null) },
                    onDetailChange = { onUpdateIngredient(item.id, null, it, null, null) },
                    onQuantityChange = { onUpdateIngredient(item.id, null, null, it, null) },
                    onUnitChange = { onUpdateIngredient(item.id, null, null, null, it) },
                    onRemove = { onRemoveIngredient(item.id) }
                )
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // Preparação (Passos)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Preparação *",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onAddStep) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp), tint = FormEmerald)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Adicionar Passo", color = FormEmerald, fontWeight = FontWeight.SemiBold)
            }
        }

        state.preparationSteps.forEachIndexed { index, step ->
            key(step.id) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OutlinedTextField(
                        value = step.instruction,
                        onValueChange = { onUpdateStep(step.id, it) },
                        label = { Text("Passo ${index + 1}") },
                        shape = fieldShape,
                        minLines = 2,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.preparationSteps.size > 1) {
                        IconButton(
                            onClick = { onRemoveStep(step.id) },
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RemoveCircleOutline,
                                contentDescription = "Remover passo",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Cartão estruturado para cada ingrediente da receita:
 * - Seleção rápida a partir do catálogo de Inventário ou escrita livre à mão;
 * - Campo opcional de especificação (marca, corte, variedade);
 * - Quantidade livre ou por frações rápidas (1/4, 1/3, 1/2, 2/3, 3/4);
 * - Unidade selecionável (g, kg, ml, L, un, dentes, c. sopa, etc.) ou escrita à mão.
 */
@Composable
private fun IngredientDraftCard(
    index: Int,
    item: DraftIngredient,
    availableInventoryIngredients: List<String>,
    canRemove: Boolean,
    onOpenInventoryPicker: () -> Unit,
    onNameChange: (String) -> Unit,
    onDetailChange: (String) -> Unit,
    onQuantityChange: (String) -> Unit,
    onUnitChange: (String) -> Unit,
    onRemove: () -> Unit
) {
    val fieldShape = RoundedCornerShape(12.dp)
    var unitMenuExpanded by remember { mutableStateOf(false) }

    val inlineSuggestions = remember(item.name, availableInventoryIngredients) {
        val q = item.name.trim()
        if (q.length < 1) {
            emptyList()
        } else {
            availableInventoryIngredients
                .filter { it.contains(q, ignoreCase = true) && !it.equals(q, ignoreCase = true) }
                .take(6)
        }
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Cabeçalho do ingrediente + botão rápido "Inventário"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ingrediente ${index + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = FormEmerald
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = onOpenInventoryPicker,
                        shape = RoundedCornerShape(50),
                        color = FormEmerald.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, FormEmerald.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Checklist,
                                contentDescription = null,
                                tint = FormEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Inventário",
                                color = FormEmerald,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    if (canRemove) {
                        IconButton(
                            onClick = onRemove,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.RemoveCircleOutline,
                                contentDescription = "Remover ingrediente",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 1. Ingrediente (Inventário ou escrito à mão)
            OutlinedTextField(
                value = item.name,
                onValueChange = onNameChange,
                label = { Text("Ingrediente *") },
                placeholder = { Text("Escolhe do Inventário ou escreve à mão") },
                shape = fieldShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            // Sugestões inline do Inventário enquanto escreve
            if (inlineSuggestions.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(inlineSuggestions) { suggestion ->
                        AssistChip(
                            onClick = { onNameChange(suggestion) },
                            shape = RoundedCornerShape(50),
                            label = {
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FormEmerald
                                )
                            },
                            border = BorderStroke(1.dp, FormEmerald.copy(alpha = 0.5f))
                        )
                    }
                }
            }

            // 2. Especificação opcional (marca, corte, variedade)
            OutlinedTextField(
                value = item.detail,
                onValueChange = onDetailChange,
                label = { Text("Especificação / Marca (opcional)") },
                placeholder = { Text("Ex: Mimosa, virgem extra, picado...") },
                shape = fieldShape,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )

            // 3. Quantidade + Unidade (seleção ou escrita livre à mão)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = item.quantity,
                    onValueChange = onQuantityChange,
                    label = { Text("Quantidade") },
                    placeholder = { Text("200, 1/2...") },
                    shape = fieldShape,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.weight(0.95f)
                )

                Box(modifier = Modifier.weight(1.15f)) {
                    OutlinedTextField(
                        value = item.unit,
                        onValueChange = onUnitChange,
                        label = { Text("Unidade") },
                        placeholder = { Text("g, ml, un...") },
                        shape = fieldShape,
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { unitMenuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Default.ArrowDropDown,
                                    contentDescription = "Escolher unidade",
                                    tint = FormEmerald
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    DropdownMenu(
                        expanded = unitMenuExpanded,
                        onDismissRequest = { unitMenuExpanded = false }
                    ) {
                        defaultIngredientUnits.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontWeight = if (item.unit.equals(option.value, ignoreCase = true)) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        },
                                        color = if (item.unit.equals(option.value, ignoreCase = true)) {
                                            FormEmerald
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                onClick = {
                                    onUnitChange(option.value)
                                    unitMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            // 4. Atalhos rápidos de frações (1/4, 1/3, 1/2, 2/3, 3/4)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Frações:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(defaultQuantityFractions) { fraction ->
                        val selected = item.quantity.trim() == fraction
                        Surface(
                            onClick = {
                                onQuantityChange(if (selected) "" else fraction)
                            },
                            shape = RoundedCornerShape(50),
                            color = if (selected) FormEmerald else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) FormEmerald else MaterialTheme.colorScheme.outline
                            )
                        ) {
                            Text(
                                text = fraction,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 5. Pré-visualização final do ingrediente
            val preview = item.formattedPreview()
            if (preview.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = FormEmerald.copy(alpha = 0.11f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = FormEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.labelMedium,
                            color = FormEmerald,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * BottomSheet pesquisável para escolher um ingrediente a partir do catálogo do Inventário
 * (ou criar um ingrediente personalizado na hora).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryIngredientPickerSheet(
    availableIngredients: List<String>,
    currentSelectedName: String,
    onSelectIngredient: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filtered = remember(searchQuery, availableIngredients) {
        val q = searchQuery.trim()
        if (q.isBlank()) availableIngredients
        else availableIngredients.filter { it.contains(q, ignoreCase = true) }
    }
    val cleanQuery = searchQuery.trim()
    val hasExactMatch = availableIngredients.any { it.equals(cleanQuery, ignoreCase = true) }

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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Escolher do Inventário",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Seleciona um ingrediente do inventário (compatível com os filtros de pesquisa) ou escreve um novo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filtrar ou escrever novo ingrediente...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = FormEmerald) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (cleanQuery.isNotBlank() && !hasExactMatch) {
                Surface(
                    onClick = { onSelectIngredient(cleanQuery) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = FormEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, FormEmerald)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = FormEmerald)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Usar ingrediente personalizado: \"$cleanQuery\"",
                            color = FormEmerald,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered.chunked(2)) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { ing ->
                            val selected = currentSelectedName.equals(ing, ignoreCase = true)
                            Surface(
                                onClick = { onSelectIngredient(ing) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp),
                                shape = RoundedCornerShape(50),
                                color = if (selected) FormEmerald else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = 1.3.dp,
                                    color = if (selected) FormEmerald else FormEmerald.copy(alpha = 0.55f)
                                )
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                ) {
                                    Text(
                                        text = ing,
                                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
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
    }
}
