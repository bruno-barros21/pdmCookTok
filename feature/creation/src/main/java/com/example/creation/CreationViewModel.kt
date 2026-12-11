package com.example.creation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.RecipeRepository
import com.example.data.SessionManager
import com.example.model.Difficulty
import com.example.model.Ingredient
import com.example.model.Recipe
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CreationViewModel @Inject constructor(
    private val recipeRepository: RecipeRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreationUiState(isGuest = sessionManager.currentSession.isGuest))
    val uiState: StateFlow<CreationUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            sessionManager.session.collect { session ->
                _uiState.update { it.copy(isGuest = session.isGuest) }
            }
        }
        viewModelScope.launch {
            recipeRepository.observeFeed().collect { recipes ->
                val dynamicIngredients = recipes
                    .flatMap { it.ingredients }
                    .map { it.name.substringBefore(" (").trim().replaceFirstChar { c -> c.uppercase() } }
                    .filter { it.isNotBlank() }

                val mergedCatalog = (defaultCreationInventoryIngredients() + dynamicIngredients)
                    .distinctBy { it.lowercase() }
                    .sorted()

                _uiState.update { it.copy(availableInventoryIngredients = mergedCatalog) }
            }
        }
    }

    // --- Seletor de Média (Galeria vs. Câmara para Foto e Vídeo Curto) ---
    fun openMediaPickerSheet() {
        _uiState.update { it.copy(isMediaPickerSheetOpen = true) }
    }

    fun closeMediaPickerSheet() {
        _uiState.update { it.copy(isMediaPickerSheetOpen = false) }
    }

    fun onMediaSelected(uriString: String, type: MediaType, source: MediaSource) {
        _uiState.update { state ->
            state.copy(
                selectedMedia = SelectedMedia(uriString = uriString, type = type, source = source),
                isMediaPickerSheetOpen = false,
                pendingCameraMediaType = null,
                validationErrors = state.validationErrors.filterNot { it.contains("foto ou vídeo", ignoreCase = true) },
                userMessage = "${type.label} carregado(a) a partir da ${source.label}."
            )
        }
    }

    fun removeSelectedMedia() {
        _uiState.update { it.copy(selectedMedia = null) }
    }

    // --- Gestão do Fluxo de Permissão da Câmara (Semana 8) ---
    fun requestCameraWithRationale(mediaType: MediaType) {
        _uiState.update {
            it.copy(
                isMediaPickerSheetOpen = false,
                pendingCameraMediaType = mediaType,
                showCameraRationaleDialog = true
            )
        }
    }

    fun dismissCameraRationale() {
        _uiState.update {
            it.copy(
                showCameraRationaleDialog = false,
                pendingCameraMediaType = null
            )
        }
    }

    fun onCameraPermissionGranted() {
        _uiState.update {
            it.copy(
                showCameraRationaleDialog = false,
                cameraPermissionState = CameraPermissionState.GRANTED
            )
        }
    }

    fun onCameraPermissionDenied() {
        _uiState.update {
            it.copy(
                showCameraRationaleDialog = false,
                pendingCameraMediaType = null,
                cameraPermissionState = CameraPermissionState.DENIED_WITH_FALLBACK,
                userMessage = "Permissão de câmara recusada. Podes continuar usando a Galeria."
            )
        }
    }

    fun clearPendingCameraAction() {
        _uiState.update { it.copy(pendingCameraMediaType = null) }
    }

    // --- Campos do Formulário de Detalhes da Receita ---
    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value) }
    }

    fun onDescriptionChange(value: String) {
        _uiState.update { it.copy(description = value) }
    }

    fun onCuriositiesChange(value: String) {
        _uiState.update { it.copy(curiosities = value) }
    }

    fun onCategorySelected(category: String) {
        _uiState.update { it.copy(category = category) }
    }

    fun onPrepTimeChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(4)
        _uiState.update { it.copy(prepTimeMinutesInput = digitsOnly) }
    }

    fun onServingsChange(value: String) {
        val digitsOnly = value.filter { it.isDigit() }.take(2)
        _uiState.update { it.copy(servingsInput = digitsOnly) }
    }

    fun onDifficultySelected(difficulty: RecipeDifficultyOption) {
        _uiState.update { it.copy(difficulty = difficulty) }
    }

    // --- Ingredientes Dinâmicos (Inventário + Livre + Especificação + Quantidade/Unidade) ---
    fun addIngredientRow() {
        _uiState.update { state ->
            state.copy(ingredients = state.ingredients + DraftIngredient())
        }
    }

    fun openIngredientPicker(rowId: String) {
        _uiState.update { it.copy(activeIngredientPickerRowId = rowId) }
    }

    fun closeIngredientPicker() {
        _uiState.update { it.copy(activeIngredientPickerRowId = null) }
    }

    fun selectInventoryIngredient(rowId: String, ingredientName: String) {
        val clean = ingredientName.trim().replaceFirstChar { it.uppercase() }
        if (clean.isBlank()) return
        _uiState.update { state ->
            val updated = state.ingredients.map { item ->
                if (item.id == rowId) item.copy(name = clean) else item
            }
            val updatedCatalog = if (state.availableInventoryIngredients.none { it.equals(clean, ignoreCase = true) }) {
                (state.availableInventoryIngredients + clean).sorted()
            } else {
                state.availableInventoryIngredients
            }
            state.copy(
                ingredients = updated,
                availableInventoryIngredients = updatedCatalog,
                activeIngredientPickerRowId = null
            )
        }
    }

    fun updateIngredient(
        id: String,
        name: String? = null,
        detail: String? = null,
        quantity: String? = null,
        unit: String? = null
    ) {
        _uiState.update { state ->
            val updated = state.ingredients.map { item ->
                if (item.id == id) {
                    item.copy(
                        name = name ?: item.name,
                        detail = detail ?: item.detail,
                        quantity = quantity ?: item.quantity,
                        unit = unit ?: item.unit
                    )
                } else {
                    item
                }
            }
            state.copy(ingredients = updated)
        }
    }

    fun removeIngredientRow(id: String) {
        _uiState.update { state ->
            if (state.ingredients.size <= 1) return@update state
            state.copy(ingredients = state.ingredients.filterNot { it.id == id })
        }
    }

    // --- Passos de Preparação Dinâmicos ---
    fun addPreparationStep() {
        _uiState.update { state ->
            state.copy(preparationSteps = state.preparationSteps + DraftPreparationStep())
        }
    }

    fun updatePreparationStep(id: String, instruction: String) {
        _uiState.update { state ->
            val updated = state.preparationSteps.map { step ->
                if (step.id == id) step.copy(instruction = instruction) else step
            }
            state.copy(preparationSteps = updated)
        }
    }

    fun removePreparationStep(id: String) {
        _uiState.update { state ->
            if (state.preparationSteps.size <= 1) return@update state
            state.copy(preparationSteps = state.preparationSteps.filterNot { it.id == id })
        }
    }

    // --- Botão Post: Validação e Submissão ---
    fun postRecipe(onPublishSuccess: (NewRecipePayload) -> Unit) {
        val state = _uiState.value
        val errors = validateForm(state)

        if (errors.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    validationErrors = errors,
                    userMessage = "Preenche os campos obrigatórios antes de publicar."
                )
            }
            return
        }

        val media = state.selectedMedia ?: return
        val validIngredients = state.ingredients.filter { it.name.isNotBlank() }
        val validSteps = state.preparationSteps.filter { it.instruction.isNotBlank() }

        val session = sessionManager.currentSession
        if (session.isGuest || session.userId.isNullOrBlank()) {
            _uiState.update { it.copy(userMessage = "Inicia sessão para publicar receitas.") }
            return
        }

        val payload = NewRecipePayload(
            authorId = session.userId!!,
            title = state.title.trim(),
            description = state.description.trim(),
            curiosities = state.curiosities.trim(),
            category = state.category,
            prepTimeMinutes = state.prepTimeMinutesInput.toIntOrNull() ?: 30,
            servings = state.servingsInput.toIntOrNull() ?: 2,
            difficulty = state.difficulty,
            ingredients = validIngredients,
            preparationSteps = validSteps,
            media = media,
            locationTag = state.locationTag.trim(),
            latitude = state.latitude,
            longitude = state.longitude
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isPosting = true, validationErrors = emptyList()) }

            // Passo 1: Upload do ficheiro multimédia para o media-service (com fallback gracioso)
            val uploadResult = recipeRepository.uploadMedia(
                uriString = payload.media.uriString,
                isVideo = payload.media.type == MediaType.VIDEO,
                ownerId = payload.authorId
            )
            val resolvedMediaUrl = uploadResult.getOrElse { payload.media.uriString }

            // Passo 2: Publicar a receita no recipe-service (e guardar localmente em Room)
            val domainRecipe = Recipe(
                id = payload.id,
                title = payload.title,
                description = payload.description.ifBlank { "Receita de ${payload.title}" },
                category = payload.category,
                authorId = payload.authorId,
                authorName = session.displayName ?: "Chef CookTok",
                authorUsername = session.username ?: payload.authorId,
                videoUrl = if (payload.media.type == MediaType.VIDEO) resolvedMediaUrl else null,
                photoUrl = if (payload.media.type == MediaType.PHOTO) resolvedMediaUrl else null,
                ingredients = payload.ingredients.map {
                    Ingredient(
                        id = it.id,
                        name = it.formattedName(),
                        quantity = it.quantity.trim(),
                        unit = it.unit.trim()
                    )
                },
                steps = payload.preparationSteps.map { it.instruction.trim() },
                durationMinutes = payload.prepTimeMinutes,
                portions = payload.servings,
                difficulty = when (payload.difficulty) {
                    RecipeDifficultyOption.EASY -> Difficulty.EASY
                    RecipeDifficultyOption.MEDIUM -> Difficulty.MEDIUM
                    RecipeDifficultyOption.HARD -> Difficulty.HARD
                },
                curiosities = payload.curiosities.ifBlank { null },
                locationName = payload.locationTag.ifBlank { null },
                latitude = payload.latitude,
                longitude = payload.longitude
            )

            val result = recipeRepository.createRecipe(domainRecipe)
            val feedbackMessage = when {
                result.isSuccess && uploadResult.isSuccess ->
                    "Receita \"${payload.title}\" publicada com sucesso!"
                result.isSuccess && uploadResult.isFailure ->
                    "Receita publicada (media-service indisponível: media mantida localmente)."
                else ->
                    "Receita \"${payload.title}\" guardada localmente (servidor offline)."
            }

            _uiState.update { current ->
                current.copy(
                    isPosting = false,
                    publishedRecipesSession = listOf(payload) + current.publishedRecipesSession,
                    selectedMedia = null,
                    title = "",
                    description = "",
                    curiosities = "",
                    prepTimeMinutesInput = "30",
                    servingsInput = "2",
                    difficulty = RecipeDifficultyOption.MEDIUM,
                    ingredients = listOf(DraftIngredient()),
                    preparationSteps = listOf(DraftPreparationStep()),
                    locationTag = "",
                    latitude = null,
                    longitude = null,
                    userMessage = feedbackMessage
                )
            }
            onPublishSuccess(payload)
        }
    }

    private fun validateForm(state: CreationUiState): List<String> {
        val errors = mutableListOf<String>()
        if (state.selectedMedia == null) {
            errors += "Seleciona ou captura uma foto ou vídeo curto da receita."
        }
        if (state.title.isBlank()) {
            errors += "O título da receita é obrigatório."
        }
        val prepMinutes = state.prepTimeMinutesInput.toIntOrNull()
        if (prepMinutes == null || prepMinutes <= 0) {
            errors += "Indica um tempo de preparação válido (em minutos)."
        }
        val servings = state.servingsInput.toIntOrNull()
        if (servings == null || servings <= 0) {
            errors += "Indica o número de porções (mínimo 1)."
        }
        if (state.ingredients.none { it.name.isNotBlank() }) {
            errors += "Adiciona pelo menos um ingrediente."
        }
        if (state.preparationSteps.none { it.instruction.isNotBlank() }) {
            errors += "Descreve pelo menos um passo de preparação."
        }
        return errors
    }

    // --- Modo Visitante (Sem Conta) ---
    fun setGuestMode(isGuest: Boolean) {
        _uiState.update { it.copy(isGuest = isGuest) }
    }

    fun clearUserMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }
    fun onLocationTagChange(value: String) {
        _uiState.update { it.copy(locationTag = value) }
    }

    fun onGpsLocationResolved(label: String, latitude: Double, longitude: Double) {
        _uiState.update {
            it.copy(
                locationTag = label,
                latitude = latitude,
                longitude = longitude
            )
        }
    }

}