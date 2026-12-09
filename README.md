# CookTok

Aplicação móvel Android (Kotlin + Jetpack Compose + MVVM multi-módulo) suportada por uma infraestrutura distribuída de **4 microsserviços independentes** em Docker Compose com API Gateway Nginx.

## Arquitetura

### Backend (4 Microsserviços Independentes + API Gateway)
- **API Gateway (`nginx:alpine` — `:8080`)**: encaminha rotas e aplica timeouts defensivos + limite de 50 MB para uploads multimédia.
- **`user-service` (`:8081` + `users-db`)**: registo/login com hash `scrypt`, perfis, interesses (categorias preferidas), pesquisa de utilizadores e relação seguir/amigos.
- **`recipe-service` (`:8082` + `recipes-db`)**: receitas categorizadas, feed ordenado, pesquisa por texto/inventário/filtros, GPS (`latitude`, `longitude`) e contagem real de visualizações.
- **`social-service` (`:8083` + `social-db`)**: likes por utilizador, comentários, avaliações `0..5★`, listas de favoritos personalizadas, partilhas/mensagens diretas e Dashboard de estatísticas com histograma `0..5★` (com degradação graciosa caso `recipe-service` esteja indisponível).
- **`media-service` (`:8084` + `media-db` + volume `media_uploads`)**: upload `multipart/form-data` de fotos/vídeos e streaming com suporte HTTP `Range` (`206 Partial Content`) para o Media3 ExoPlayer.

### Aplicação Android (MVVM Multi-Módulo)
- `:app` — `MainActivity`, `NavHost`, `AuthScreen` (Login/Registo/Visitante), deep-links de notificações.
- `:core:model` — modelos de domínio (`Recipe`, `User`, `Comment`, `FavoriteList`, `DirectMessage`, `UserSession`).
- `:core:database` — cache offline Room (`CookTokDatabase` v2: `RecipeDao`, `FavoriteListDao`).
- `:core:network` — Retrofit + OkHttp (timeouts defensivos) + `MediaPartFactory` para uploads multipart.
- `:core:data` — `SessionManager`, `RecipeRepository`, `UserRepository`, `SocialRepository`, `CookTokNotificationHelper` e `NewContentSyncWorker` (WorkManager).
- `:feature:feed` — `VerticalPager` full-screen com **Media3 ExoPlayer** + **Coil**, algoritmo personalizado (Visitante vs. Registado), filtros, likes, comentários, avaliação `0..5★`, seguir e partilha.
- `:feature:search` — pesquisa de receitas (texto + inventário inclusivo de ingredientes + filtros) e pesquisa de utilizadores registados.
- `:feature:creation` — captura via Câmara (foto/vídeo com `FileProvider` e permissão runtime), Photo Picker, GPS (`FusedLocationProviderClient` + `Geocoder`), upload para `media-service` e partilha externa (`ACTION_SEND`).
- `:feature:profile` — edição de perfil e interesses, Dashboard + histograma `0..5★`, histórico de receitas criadas, listas de favoritos personalizadas, amigos e Inbox de partilhas/mensagens.

## Como Executar

### 1. Arrancar Infraestrutura Docker
```bash
docker compose up -d --build
docker compose ps
```

Verificar saúde dos serviços via API Gateway:
- `http://localhost:8080/health`
- `http://localhost:8080/api/users/health`
- `http://localhost:8080/api/recipes/health`
- `http://localhost:8080/api/social/health`
- `http://localhost:8080/api/media/health`

### 2. Executar App Android
Abrir o projeto no Android Studio (ou executar `./gradlew :app:assembleDebug`) e correr num emulador Android (o `BASE_URL` está pré-configurado para `http://10.0.2.2:8080/`).

### Contas de Demonstração (Seed Data)
Todas as contas iniciais usam a password **`123456`**:
- `@chef_bruno` (`user_1`)
- `@maria_cook` (`user_2`)
- `@chef_tiago` (`user_3`)
- `@ines_pastelaria` (`user_4`)

## Testar Degradação Graciosa
- Parar o `media-service`: `docker compose stop media-service` → o Feed, Pesquisa, Ingredientes, Comentários e Perfil continuam operacionais com fallback visual.
- Parar o `recipe-service`: `docker compose stop recipe-service` → o `social-service` continua a devolver estatísticas (`degraded: true`) e a app continua navegável via cache Room.
- Repor tudo: `docker compose start media-service recipe-service`.
