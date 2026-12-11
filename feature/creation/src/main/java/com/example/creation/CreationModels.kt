package com.example.creation

import java.util.UUID

enum class MediaType(val label: String) {
    PHOTO("Fotografia"),
    VIDEO("Vídeo Curto")
}

enum class MediaSource(val label: String) {
    GALLERY("Galeria"),
    CAMERA("Câmara")
}

enum class RecipeDifficultyOption(val label: String) {
    EASY("Fácil"),
    MEDIUM("Média"),
    HARD("Difícil")
}

enum class CameraPermissionState {
    NOT_REQUESTED,
    GRANTED,
    DENIED_WITH_FALLBACK
}

data class SelectedMedia(
    val uriString: String,
    val type: MediaType,
    val source: MediaSource
)

data class IngredientUnitOption(
    val value: String,
    val label: String
)

val defaultIngredientUnits = listOf(
    IngredientUnitOption("", "Sem unidade"),
    IngredientUnitOption("g", "g (gramas)"),
    IngredientUnitOption("kg", "kg (quilos)"),
    IngredientUnitOption("ml", "ml (mililitros)"),
    IngredientUnitOption("L", "L (litros)"),
    IngredientUnitOption("un", "un (unidades)"),
    IngredientUnitOption("dentes", "dentes"),
    IngredientUnitOption("c. sopa", "c. sopa"),
    IngredientUnitOption("c. chá", "c. chá"),
    IngredientUnitOption("chávena", "chávena"),
    IngredientUnitOption("q.b.", "q.b.")
)

val defaultQuantityFractions = listOf("1/4", "1/3", "1/2", "2/3", "3/4")

data class DraftIngredient(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val detail: String = "",
    val quantity: String = "",
    val unit: String = ""
) {
    /** Nome persistido na receita (compatível com o filtro de Inventário da Pesquisa). */
    fun formattedName(): String {
        val base = name.trim()
        val extra = detail.trim()
        return if (extra.isNotBlank() && base.isNotBlank()) "$base ($extra)" else base
    }

    /** Pré-visualização legível no formulário de criação (ex: "1/2 Alho" ou "200 ml • Natas (Mimosa)"). */
    fun formattedPreview(): String {
        val label = formattedName()
        val qtyPart = listOf(quantity.trim(), unit.trim()).filter { it.isNotBlank() }.joinToString(" ")
        return when {
            qtyPart.isNotBlank() && label.isNotBlank() -> "$qtyPart • $label"
            label.isNotBlank() -> label
            else -> qtyPart
        }
    }
}

data class DraftPreparationStep(
    val id: String = UUID.randomUUID().toString(),
    val instruction: String = ""
)

/**
 * Representação pronta a enviar ao RecipeRepository / API quando o utilizador carrega em "Post".
 */
data class NewRecipePayload(
    val id: String = UUID.randomUUID().toString(),
    val authorId: String = "user_1",
    val title: String,
    val description: String,
    val curiosities: String,
    val category: String,
    val prepTimeMinutes: Int,
    val servings: Int,
    val difficulty: RecipeDifficultyOption,
    val ingredients: List<DraftIngredient>,
    val preparationSteps: List<DraftPreparationStep>,
    val media: SelectedMedia,
    val locationTag: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
)

data class CreationUiState(
    /** Regra global: utilizadores sem conta não podem publicar receitas */
    val isGuest: Boolean = true,
    /** Média selecionada (foto ou vídeo curto, vindo da Galeria ou da Câmara) */
    val selectedMedia: SelectedMedia? = null,
    /** Controla o BottomSheet que dá a escolher entre Galeria e Câmara (para foto e vídeo curto) */
    val isMediaPickerSheetOpen: Boolean = false,
    /** Tipo de captura pendente enquanto se aguarda resposta da permissão CAMERA */
    val pendingCameraMediaType: MediaType? = null,
    /** Estado da permissão perigosa CAMERA (fluxo Check -> Explain -> Request -> Handle Result) */
    val cameraPermissionState: CameraPermissionState = CameraPermissionState.NOT_REQUESTED,
    /** Controla o diálogo de justificação (Rationale) antes de pedir acesso à câmara */
    val showCameraRationaleDialog: Boolean = false,
    /** Campos do formulário completo de detalhes da receita */
    val title: String = "",
    val description: String = "",
    val curiosities: String = "",
    val category: String = "Prato Principal",
    val prepTimeMinutesInput: String = "30",
    val servingsInput: String = "2",
    val difficulty: RecipeDifficultyOption = RecipeDifficultyOption.MEDIUM,
    val ingredients: List<DraftIngredient> = listOf(
        DraftIngredient()
    ),
    /** Catálogo partilhado de ingredientes do Inventário (para seleção ou autocomplete) */
    val availableInventoryIngredients: List<String> = defaultCreationInventoryIngredients(),
    /** ID da linha de ingrediente cujo seletor de Inventário está aberto */
    val activeIngredientPickerRowId: String? = null,
    val preparationSteps: List<DraftPreparationStep> = listOf(
        DraftPreparationStep(instruction = "")
    ),
    /** Validação e submissão */
    val validationErrors: List<String> = emptyList(),
    val isPosting: Boolean = false,
    val publishedRecipesSession: List<NewRecipePayload> = emptyList(),
    val userMessage: String? = null,
    val locationTag: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null
)

val defaultCreationCategories = listOf(
    "Prato Principal",
    "Massas",
    "Tradicional",
    "Rápidas & Snacks",
    "Sobremesas",
    "Vegetariano"
)

fun defaultCreationInventoryIngredients(): List<String> = listOf(
    "Alho",
    "Arroz",
    "Atum",
    "Azeite",
    "Açúcar",
    "Bacalhau",
    "Bacon",
    "Batata",
    "Carne Picada",
    "Cebola",
    "Chocolate",
    "Coentros",
    "Cogumelos",
    "Espinafres",
    "Farinha",
    "Fiambre",
    "Frango",
    "Leite",
    "Limão",
    "Manteiga",
    "Massa",
    "Natas",
    "Ovo",
    "Pimenta",
    "Queijo",
    "Sal",
    "Salmão",
    "Salsa",
    "Tomate"
)