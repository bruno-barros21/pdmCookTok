package com.example.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import java.util.Locale
import kotlin.math.roundToInt

private val Emerald = Color(0xFF1E8E52)
private val EmeraldDark = Color(0xFF156E3E)
private val StarGold = Color(0xFFFFB800)

private fun difficultyPt(raw: String): String = when (raw.uppercase(Locale.US)) {
    "EASY" -> "Fácil"
    "MEDIUM" -> "Média"
    "HARD" -> "Difícil"
    else -> raw
}

/**
 * Seletor prévio explícito estilo pílula segmentada entre "Receitas" e "Utilizadores".
 */
@Composable
fun SearchTargetSelector(
    selectedTarget: SearchTarget,
    onTargetSelected: (SearchTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SearchTarget.entries.forEach { target ->
                val isSelected = selectedTarget == target
                val bg by animateColorAsState(
                    targetValue = if (isSelected) Emerald else Color.Transparent,
                    label = "targetBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "targetFg"
                )
                Surface(
                    onClick = { onTargetSelected(target) },
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp),
                    shape = RoundedCornerShape(50),
                    color = bg
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (target == SearchTarget.RECIPES) {
                                Icons.Default.RestaurantMenu
                            } else {
                                Icons.Default.Person
                            },
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = target.label,
                            color = fg,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

/**
 * Barra de Pesquisa arredondada estilo Figma + botões elegantes de Inventário e Filtros.
 */
@Composable
fun CookTokSearchBar(
    query: String,
    searchTarget: SearchTarget,
    inventoryCount: Int,
    filtersCount: Int,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onSearchSubmit: () -> Unit,
    onOpenInventoryClick: () -> Unit,
    onOpenFiltersClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(50),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                focusedBorderColor = Emerald,
                unfocusedBorderColor = Color.Transparent
            ),
            placeholder = {
                Text(
                    text = if (searchTarget == SearchTarget.RECIPES) {
                        "Pesquisar receitas (ex: lasanha, frango...)"
                    } else {
                        "Pesquisar chefs (@username ou nome)..."
                    }
                )
            },
            leadingIcon = {
                IconButton(onClick = {
                    onSearchSubmit()
                    focusManager.clearFocus()
                }) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Pesquisar",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar Pesquisa"
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    onSearchSubmit()
                    focusManager.clearFocus()
                }
            )
        )

        if (searchTarget == SearchTarget.RECIPES) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val invActive = inventoryCount > 0
                Surface(
                    onClick = onOpenInventoryClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(50),
                    color = if (invActive) Emerald else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.4.dp, Emerald)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Checklist,
                            contentDescription = null,
                            tint = if (invActive) Color.White else Emerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (invActive) "Inventário ($inventoryCount)" else "Inventário",
                            color = if (invActive) Color.White else EmeraldDark,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val filtersActive = filtersCount > 0
                Surface(
                    onClick = onOpenFiltersClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(50),
                    color = if (filtersActive) Emerald else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.4.dp, Emerald)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (filtersActive) Color.White else Emerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (filtersActive) "Filtros ($filtersCount)" else "Filtros",
                            color = if (filtersActive) Color.White else EmeraldDark,
                            style = MaterialTheme.typography.labelLarge,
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
 * Grelha rápida de ingredientes "No teu Inventário" (3 colunas estilo Figma Search).
 */
@Composable
fun QuickInventoryGridSection(
    ingredients: List<String>,
    selectedIngredients: Set<String>,
    onToggleIngredient: (String) -> Unit,
    onSeeMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (ingredients.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "No teu Inventário",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onSeeMoreClick) {
                Text("Ver mais", color = Emerald, fontWeight = FontWeight.SemiBold)
            }
        }

        ingredients.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowItems.forEach { ing ->
                    val selected = selectedIngredients.any { it.equals(ing, ignoreCase = true) }
                    Surface(
                        onClick = { onToggleIngredient(ing) },
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp),
                        shape = RoundedCornerShape(50),
                        color = if (selected) Emerald else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 1.2.dp,
                            color = if (selected) Emerald else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = ing,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
                repeat(3 - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Secção "Recentes": histórico de pesquisas efetuadas anteriormente.
 */
@Composable
fun RecentSearchesSection(
    recentSearches: List<RecentSearchItem>,
    onSelectRecent: (RecentSearchItem) -> Unit,
    onRemoveRecent: (RecentSearchItem) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (recentSearches.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Recentes",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onClearAll) {
                Text("Limpar", color = Emerald, style = MaterialTheme.typography.labelMedium)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(recentSearches) { item ->
                InputChip(
                    selected = false,
                    onClick = { onSelectRecent(item) },
                    shape = RoundedCornerShape(50),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Emerald
                        )
                    },
                    label = { Text("${item.query} • ${item.target.label}") },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remover pesquisa recente",
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onRemoveRecent(item) }
                        )
                    }
                )
            }
        }
    }
}

/**
 * Modal do Botão Inventário (com .imePadding para pesquisa e adição de ingredientes sem falhas).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryBottomSheet(
    availableIngredients: List<String>,
    selectedIngredients: Set<String>,
    onToggleIngredient: (String) -> Unit,
    onAddCustomIngredient: (String) -> Unit,
    onClearInventory: () -> Unit,
    onDismiss: () -> Unit
) {
    var pantryFilter by remember { mutableStateOf("") }
    var customIngredientInput by remember { mutableStateOf("") }

    val filteredPantry = remember(availableIngredients, pantryFilter) {
        if (pantryFilter.isBlank()) {
            availableIngredients
        } else {
            availableIngredients.filter { it.contains(pantryFilter, ignoreCase = true) }
        }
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
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Inventário",
                        style = MaterialTheme.typography.titleLarge,
                        color = Emerald,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Seleciona os ingredientes que tens disponíveis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selectedIngredients.isNotEmpty()) {
                    TextButton(onClick = onClearInventory) {
                        Text("Limpar (${selectedIngredients.size})", color = Emerald)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = pantryFilter,
                onValueChange = { pantryFilter = it },
                placeholder = { Text("Filtrar ingredientes...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                shape = RoundedCornerShape(50),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customIngredientInput,
                    onValueChange = { customIngredientInput = it },
                    placeholder = { Text("Outro ingrediente (ex: Cogumelos)") },
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledIconButton(
                    onClick = {
                        if (customIngredientInput.isNotBlank()) {
                            onAddCustomIngredient(customIngredientInput)
                            customIngredientInput = ""
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = Emerald,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Adicionar Ingrediente")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    items(filteredPantry) { ingredient ->
                        val isChecked = selectedIngredients.any { it.equals(ingredient, ignoreCase = true) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleIngredient(ingredient) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ingredient,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isChecked) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleIngredient(ingredient) },
                                colors = CheckboxDefaults.colors(checkedColor = Emerald)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("Guardar e Ver Receitas", fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Modal do Botão Filtros (alinhado com o Figma: pílulas esmeralda + todas as 6 categorias).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersBottomSheet(
    currentFilters: SearchFilters,
    onApplyFilters: (SearchFilters) -> Unit,
    onResetFilters: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftDuration by remember(currentFilters) { mutableStateOf(currentFilters.maxDurationMinutes) }
    var draftDifficulties by remember(currentFilters) { mutableStateOf(currentFilters.selectedDifficulties) }
    var draftCategories by remember(currentFilters) { mutableStateOf(currentFilters.selectedCategories) }
    var draftSort by remember(currentFilters) { mutableStateOf(currentFilters.sortBy) }

    val difficulties = listOf("Fácil", "Média", "Difícil")
    val categories = listOf("Prato Principal", "Massas", "Tradicional", "Rápidas & Snacks", "Sobremesas", "Vegetariano")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Filtros & Ordenação",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    TextButton(
                        onClick = {
                            onResetFilters()
                            onDismiss()
                        },
                        modifier = Modifier.align(Alignment.CenterEnd)
                    ) {
                        Text("Repor", color = Emerald, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 1. Duração da Receita
            item {
                Column {
                    Text(
                        text = if (draftDuration == null) {
                            "Tempo de Preparação: Qualquer"
                        } else {
                            "Tempo de Preparação: Até $draftDuration min"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val presets = listOf(null to "Qualquer", 15 to "≤ 15m", 30 to "≤ 30m", 45 to "≤ 45m", 60 to "≤ 60m")
                        items(presets) { (minutes, label) ->
                            EmeraldSelectablePill(
                                label = label,
                                selected = draftDuration == minutes,
                                onClick = { draftDuration = minutes }
                            )
                        }
                    }
                    Slider(
                        value = (draftDuration ?: 120).toFloat(),
                        onValueChange = { value ->
                            val rounded = (value / 5f).roundToInt() * 5
                            draftDuration = if (rounded >= 120) null else rounded
                        },
                        valueRange = 10f..120f,
                        colors = SliderDefaults.colors(
                            thumbColor = Emerald,
                            activeTrackColor = Emerald
                        )
                    )
                }
            }

            // 2. Dificuldade
            item {
                Column {
                    Text(
                        text = "Dificuldade",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        difficulties.forEach { diff ->
                            val selected = diff in draftDifficulties
                            EmeraldSelectablePill(
                                label = diff,
                                selected = selected,
                                onClick = {
                                    draftDifficulties = if (selected) {
                                        draftDifficulties - diff
                                    } else {
                                        draftDifficulties + diff
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 3. Categoria
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Categoria de Receita",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    categories.chunked(2).forEach { rowCats ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowCats.forEach { cat ->
                                val selected = cat in draftCategories
                                EmeraldSelectablePill(
                                    label = cat,
                                    selected = selected,
                                    onClick = {
                                        draftCategories = if (selected) {
                                            draftCategories - cat
                                        } else {
                                            draftCategories + cat
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowCats.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 4. Ordenar Resultados
            item {
                Column {
                    Text(
                        text = "Ordenar por",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(RecipeSortOption.entries) { option ->
                            EmeraldSelectablePill(
                                label = option.label,
                                selected = draftSort == option,
                                onClick = { draftSort = option }
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = {
                        onApplyFilters(
                            SearchFilters(
                                maxDurationMinutes = draftDuration,
                                selectedDifficulties = draftDifficulties,
                                selectedCategories = draftCategories,
                                sortBy = draftSort
                            )
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text("Aplicar Filtros", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun EmeraldSelectablePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        shape = RoundedCornerShape(50),
        color = if (selected) Emerald else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.4.dp, Emerald)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp)
        ) {
            Text(
                text = label,
                color = if (selected) Color.White else EmeraldDark,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Cartão de Receita nos resultados da pesquisa com miniatura fotográfica e badge esmeralda.
 */
@Composable
fun SearchRecipeCard(
    item: SearchRecipeItem,
    selectedInventory: Set<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                if (!item.recipe.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.recipe.photoUrl,
                        contentDescription = item.recipe.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.RestaurantMenu,
                        contentDescription = null,
                        tint = Emerald,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.recipe.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f ★", item.rating),
                            color = EmeraldDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = "@${item.authorName} • ${item.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Emerald,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "${item.recipe.durationMinutes} min • ${difficultyPt(item.recipe.difficulty.name)} • ${item.likesCount} gostos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (item.ingredientNames.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.ingredientNames.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (selectedInventory.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Emerald.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "✓ Compatível com o teu inventário",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldDark,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Cartão de Utilizador nos resultados quando o seletor está em "Utilizadores" (estilo Figma Amigos).
 */
@Composable
fun SearchUserCard(
    user: SearchableUser,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Emerald
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.22f),
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.75f))
            ) {
                if (!user.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = user.avatarUrl,
                        contentDescription = "Foto de ${user.displayName}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = user.displayName.take(2).uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "@${user.username} • ${user.followersCount} seguidores",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f)
                )
                if (user.bio.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = user.bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "Ver Perfil de ${user.displayName}",
                    tint = Color.White
                )
            }
        }
    }
}

/**
 * Modal completo de Detalhes da Receita (foto, curiosidades, ingredientes, passos + "Ver no Feed").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchedRecipeDetailSheet(
    item: SearchRecipeItem,
    selectedInventory: Set<String>,
    onOpenAuthorProfile: () -> Unit = {},
    onOpenInFeed: () -> Unit = {},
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
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            if (!item.recipe.photoUrl.isNullOrBlank()) {
                item {
                    AsyncImage(
                        model = item.recipe.photoUrl,
                        contentDescription = item.recipe.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }

            item {
                Text(
                    text = item.recipe.title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Por @${item.authorName} • ${item.category}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Emerald,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenAuthorProfile)
                        .padding(vertical = 2.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("${item.recipe.durationMinutes} min", fontWeight = FontWeight.SemiBold)
                    Text("•")
                    Text(difficultyPt(item.recipe.difficulty.name), fontWeight = FontWeight.SemiBold)
                    Text("•")
                    Text(
                        text = String.format(Locale.US, "%.1f ★", item.rating),
                        color = StarGold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!item.recipe.curiosities.isNullOrBlank()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("Curiosidades", fontWeight = FontWeight.Bold, color = EmeraldDark)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.recipe.curiosities!!, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            item { HorizontalDivider() }

            item {
                Text(
                    text = "Ingredientes (${item.ingredientNames.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(item.recipe.ingredients) { ing ->
                val isFromInventory = selectedInventory.any { ing.name.contains(it, ignoreCase = true) }
                val qtyPart = listOf(ing.quantity.trim(), ing.unit.trim()).filter { it.isNotBlank() }.joinToString(" ")
                val formatted = if (qtyPart.isNotBlank()) "${ing.name} — $qtyPart" else ing.name
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isFromInventory) Icons.Default.CheckCircle else Icons.Default.Circle,
                        contentDescription = null,
                        tint = if (isFromInventory) Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(if (isFromInventory) 18.dp else 8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isFromInventory) "$formatted (no teu inventário)" else formatted,
                        fontWeight = if (isFromInventory) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }

            if (item.recipe.steps.isNotEmpty()) {
                item { HorizontalDivider() }
                item {
                    Text(
                        text = "Modo de Preparação",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(item.recipe.steps.indices.toList()) { idx ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            modifier = Modifier.size(22.dp),
                            shape = CircleShape,
                            color = Emerald
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${idx + 1}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Text(
                            text = item.recipe.steps[idx],
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onOpenInFeed,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ver CookTok no Feed", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Modal de Perfil do Utilizador encontrado na pesquisa por "Utilizadores".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchedUserDetailSheet(
    user: SearchableUser,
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
                        modifier = Modifier.size(52.dp),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        border = BorderStroke(1.5.dp, Color.White)
                    ) {
                        if (!user.avatarUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = user.avatarUrl,
                                contentDescription = "Foto de ${user.displayName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = user.displayName.take(2).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = user.displayName,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${user.username} • ${user.followersCount} seguidores",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = user.bio.ifBlank { "Chef da comunidade CookTok." },
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Receitas Publicadas (${user.publishedRecipes.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (user.publishedRecipes.isEmpty()) {
                Text(
                    text = "Este utilizador ainda não tem receitas públicas visíveis.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                user.publishedRecipes.forEach { recipe ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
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

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
