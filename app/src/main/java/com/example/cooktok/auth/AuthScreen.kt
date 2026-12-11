package com.example.cooktok.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SessionManager
import com.example.data.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isRegisterMode: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val password: String = "",
    val bio: String = "",
    val selectedCategories: Set<String> = setOf("Massas", "Tradicional"),
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

private val availableInterests = listOf(
    "Prato Principal",
    "Massas",
    "Tradicional",
    "Rápidas & Snacks",
    "Sobremesas",
    "Vegetariano"
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun setRegisterMode(register: Boolean) {
        _uiState.update { it.copy(isRegisterMode = register, errorMessage = null) }
    }

    fun onUsernameChange(value: String) {
        _uiState.update { it.copy(username = value, errorMessage = null) }
    }

    fun onDisplayNameChange(value: String) {
        _uiState.update { it.copy(displayName = value, errorMessage = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun onBioChange(value: String) {
        _uiState.update { it.copy(bio = value) }
    }

    fun toggleCategory(category: String) {
        _uiState.update { state ->
            val updated = if (category in state.selectedCategories) {
                state.selectedCategories - category
            } else {
                state.selectedCategories + category
            }
            state.copy(selectedCategories = updated)
        }
    }

    fun fillDemoCredentials(username: String) {
        _uiState.update {
            it.copy(
                isRegisterMode = false,
                username = username,
                password = "123456",
                errorMessage = null
            )
        }
    }

    fun continueAsGuest(onDone: () -> Unit) {
        sessionManager.enterGuestMode()
        onDone()
    }

    fun submit(onAuthSuccess: () -> Unit) {
        val state = _uiState.value
        val cleanUser = state.username.trim().removePrefix("@")
        val cleanPass = state.password

        val minPassLen = if (state.isRegisterMode) 6 else 4
        if (cleanUser.isBlank() || cleanPass.length < minPassLen) {
            _uiState.update {
                it.copy(errorMessage = "Introduz o @username e uma password (mín. $minPassLen caracteres).")
            }
            return
        }
        if (state.isRegisterMode && state.displayName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Indica o teu nome de exibição.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = if (state.isRegisterMode) {
                userRepository.register(
                    username = cleanUser,
                    displayName = state.displayName.trim(),
                    password = cleanPass,
                    bio = state.bio.trim(),
                    preferredCategories = state.selectedCategories.toList()
                )
            } else {
                userRepository.login(username = cleanUser, password = cleanPass)
            }

            result.onSuccess {
                _uiState.update { it.copy(isLoading = false) }
                onAuthSuccess()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message?.takeIf { m -> m.isNotBlank() }
                            ?: "Erro ao autenticar. Verifica o servidor Docker e as credenciais."
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: AuthViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                title = {
                    Text(
                        text = "Conta CookTok",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Icon(
                imageVector = Icons.Default.RestaurantMenu,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
            Text(
                text = if (state.isRegisterMode) "Criar Conta CookTok" else "Iniciar Sessão",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !state.isRegisterMode,
                    onClick = { viewModel.setRegisterMode(false) },
                    label = { Text("Iniciar Sessão") },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = state.isRegisterMode,
                    onClick = { viewModel.setRegisterMode(true) },
                    label = { Text("Criar Conta") },
                    modifier = Modifier.weight(1f)
                )
            }

            if (state.errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = state.username,
                onValueChange = viewModel::onUsernameChange,
                label = { Text("Username") },
                prefix = { Text("@") },
                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.isRegisterMode) {
                OutlinedTextField(
                    value = state.displayName,
                    onValueChange = viewModel::onDisplayNameChange,
                    label = { Text("Nome de Exibição") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = state.password,
                onValueChange = viewModel::onPasswordChange,
                label = { Text("Password") },
                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (state.isRegisterMode) {
                OutlinedTextField(
                    value = state.bio,
                    onValueChange = viewModel::onBioChange,
                    label = { Text("Sobre mim (opcional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Os teus interesses gastronómicos:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(availableInterests) { category ->
                            val selected = category in state.selectedCategories
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.toggleCategory(category) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                label = { Text(category) }
                            )
                        }
                    }
                }
            }

            Button(
                onClick = { viewModel.submit(onAuthSuccess) },
                enabled = !state.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (state.isRegisterMode) "Criar Conta" else "Entrar")
                }
            }

            if (!state.isRegisterMode) {
                Text(
                    text = "Contas de demonstração (password: 123456):",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.fillDemoCredentials("chef_bruno") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("@chef_bruno")
                    }
                    OutlinedButton(
                        onClick = { viewModel.fillDemoCredentials("maria_cook") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("@maria_cook")
                    }
                }
            }

            TextButton(
                onClick = { viewModel.continueAsGuest(onNavigateBack) }
            ) {
                Text("Continuar como Visitante")
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
