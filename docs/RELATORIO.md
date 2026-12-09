# Relatório Técnico — CookTok (Trabalho Prático)

## 1. Visão Geral da Aplicação
O **CookTok** é uma aplicação móvel Android para visualização, publicação e partilha de receitas culinárias em formato de vídeos curtos e fotografias, inspirada em feeds verticais modernos. Foi concebida de raiz para tirar partido das especificidades de dispositivos móveis (câmara, GPS, interações táteis, notificações em background, cache local) e suportada por uma infraestrutura distribuída baseada em **4 microsserviços independentes** orquestrados em Docker Compose.

### Perfis de Utilização
- **Visitantes (não registados):** podem navegar no Feed (ordenado por ratings, visualizações e interações), pesquisar receitas e utilizadores registados, filtrar por categoria/duração/dificuldade/inventário e ver comentários/detalhes. Ações de escrita (publicar, gostar, comentar, avaliar, seguir, listas de favoritos, partilhar, aceder ao perfil) apresentam um gate que redireciona para o ecrã de Login/Registo.
- **Utilizadores registados:** possuem perfil completo (username, nome, "Sobre mim", interesses culinários, histórico de receitas), algoritmo "Para Ti" baseado em interesses e chefs seguidos, criação de receitas com Câmara/Galeria e GPS, comentários, avaliação `0..5★`, likes, listas personalizadas de favoritos, partilhas/mensagens diretas e Dashboard de estatísticas.

---

## 2. Arquitetura da Aplicação Móvel (MVVM Multi-Módulo)

A aplicação segue o padrão **Model-View-ViewModel (MVVM)** com separação estrita de responsabilidades em 9 módulos Gradle:

| Módulo | Responsabilidade | Componentes Principais |
| :--- | :--- | :--- |
| `:app` | Ponto de entrada, navegação global, autenticação e deep-links | `CookTokApplication`, `MainActivity`, `AuthScreen`, `AuthViewModel` |
| `:core:model` | Entidades de domínio puras (Kotlin JVM) | `Recipe`, `Ingredient`, `User`, `Comment`, `FavoriteList`, `DirectMessage`, `UserSession`, `UserDashboardStats` |
| `:core:database` | Persistência local offline (Room v2) | `CookTokDatabase`, `RecipeEntity`, `RecipeDao`, `FavoriteListEntity`, `FavoriteListDao` |
| `:core:network` | Cliente HTTP REST & Multipart (Retrofit + OkHttp com timeouts) | `NetworkModule`, `NetworkConfig`, `CookTokApi`, `NetworkDtos`, `MediaPartFactory` |
| `:core:data` | Repositórios Offline-First, Sessão e Notificações Background | `SessionManager`, `RecipeRepository`, `UserRepository`, `SocialRepository`, `CookTokNotificationHelper`, `NewContentSyncWorker` |
| `:core:designsystem` | Recursos partilhados de design | Tema Material 3 |
| `:feature:feed` | Feed vertical full-screen com vídeo/foto e interações sociais | `FeedScreen`, `FeedViewModel`, `FeedComponents` (`ExoPlayer` + `Coil`), `FeedModels` |
| `:feature:search` | Pesquisa de receitas (texto + inventário + filtros) e utilizadores | `SearchScreen`, `SearchViewModel`, `SearchComponents`, `SearchModels` |
| `:feature:creation` | Publicação com Câmara, Galeria, GPS, upload e partilha externa | `CreationScreen`, `CreationViewModel`, `RecipeLocationHelper`, `ExternalShareHelper` |
| `:feature:profile` | Perfil pessoal, Dashboard, Listas de Favoritos, Amigos e Inbox | `ProfileScreen`, `ProfileViewModel`, `ProfileComponents`, `ProfileModels` |

### Uso de Hardware e Permissões Android
- **Câmara (`CAMERA` + `FileProvider`):** captura de fotografias (`TakePicture`) e vídeos curtos (`CaptureVideo`) com fluxo completo *Check → Rationale → Request → Fallback para Galeria*.
- **GPS (`ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION`):** obtenção one-shot via `FusedLocationProviderClient` + `Geocoder`, persistindo tanto o nome da região (`locationName`) como as coordenadas reais (`latitude`, `longitude`).
- **Notificações (`POST_NOTIFICATIONS` + `WorkManager`):** canais dedicados para publicações próprias e novidades de chefs seguidos/partilhas (`NewContentSyncWorker`), com deep-link direto para a receita no Feed.

---

## 3. Infraestrutura Distribuída (4 Microsserviços + Docker Compose)

Cada funcionalidade principal é suportada por um microsserviço Node.js/Express independente no seu próprio container Docker, ligado à sua própria instância PostgreSQL (`postgres:15-alpine`) com `healthcheck` e `restart: unless-stopped`, exposto através de um **API Gateway Nginx** (`:8080`).

### 3.1 `user-service` (`:8081` — BD: `users-db`)
- **Modelo de Dados:**
  - `users(id, username, display_name, password_hash, bio, avatar_url, preferred_categories, followers_count, following_count, created_at)`
  - `user_follows(follower_id, followed_id, created_at)`
- **API REST:**
  - `GET /api/users/health`
  - `POST /api/users/register`, `POST /api/users/login`
  - `GET /api/users?q=&requesterId=`
  - `GET /api/users/:id`, `PUT /api/users/:id`
  - `GET /api/users/:id/friends`, `POST /api/users/:id/follow`, `DELETE /api/users/:id/follow/:targetUserId`

### 3.2 `recipe-service` (`:8082` — BD: `recipes-db`)
- **Modelo de Dados:**
  - `recipes(id, title, description, category, author_id, author_name, author_username, video_url, photo_url, ingredients, steps, duration_minutes, portions, difficulty, curiosities, location_name, latitude, longitude, views_count, likes_count, comments_count, average_rating, ratings_count, created_at)`
- **API REST:**
  - `GET /api/recipes/health`
  - `GET /api/recipes/feed?filter=&category=&authorId=&since=`
  - `GET /api/recipes/:id`, `POST /api/recipes`
  - `POST /api/recipes/search` (texto + inventário inclusivo + duração + dificuldade + categoria)
  - `POST /api/recipes/:id/view`, `PATCH /api/recipes/:id/metrics`
  - `GET /api/recipes/author/:authorId/summary`

### 3.3 `social-service` (`:8083` — BD: `social-db`)
- **Modelo de Dados:**
  - `recipe_likes(recipe_id, user_id, created_at)`
  - `comments(id, recipe_id, author_id, author_name, author_username, author_avatar_url, text, rating, created_at)`
  - `recipe_ratings(recipe_id, user_id, stars [0..5], updated_at)`
  - `favorite_lists(id, user_id, name, created_at)` e `favorite_list_items(list_id, recipe_id, added_at)`
  - `direct_messages(id, sender_id, sender_name, sender_username, recipient_id, recipe_id, recipe_title, text, is_read, created_at)`
- **API REST:**
  - `GET /api/social/health`
  - `POST /api/social/recipes/:id/like`, `GET /api/social/users/:userId/likes`
  - `GET /api/social/recipes/:id/comments`, `POST /api/social/recipes/:id/comments`
  - `POST /api/social/recipes/:id/rating`, `GET /api/social/users/:userId/ratings`
  - `GET/POST /api/social/users/:userId/lists`, `DELETE /api/social/lists/:listId`, `POST/DELETE /api/social/lists/:listId/recipes[/:recipeId]`
  - `POST /api/social/messages`, `GET /api/social/users/:userId/messages?since=`
  - `GET /api/social/users/:userId/stats`

### 3.4 `media-service` (`:8084` — BD: `media-db` + volume `media_uploads`)
- **Modelo de Dados:**
  - `media_files(id, owner_id, original_name, mime_type, size_bytes, storage_path, created_at)`
- **API REST:**
  - `GET /api/media/health`
  - `POST /api/media/upload` (`multipart/form-data`, até 50 MB)
  - `GET /api/media/files/:id` (suporte HTTP `Range` → `206 Partial Content` para streaming de vídeo)
  - `GET /api/media/:id`, `DELETE /api/media/:id`

---

## 4. Estratégia de Degradação Graciosa (*Graceful Degradation*)
1. **Resolução dinâmica no Nginx:** uso do `resolver 127.0.0.11` com variáveis de upstream, garantindo que a queda de um microsserviço não impede o arranque nem o encaminhamento dos restantes.
2. **Isolamento de falhas inter-serviços:** o `social-service` comunica com o `recipe-service` usando `AbortController` (timeouts de 2s–2.5s); se o `recipe-service` estiver offline, `GET /api/social/users/:id/stats` devolve `200 OK` com `degraded: true` e os contadores sociais disponíveis.
3. **Resiliência no cliente Android:** timeouts defensivos no OkHttp (`5s` connect / `15s` read), cache local Room para Feed, Pesquisa e Listas de Favoritos, fallback visual no `CookTokFeedPage` se o `media-service` cair, e fallback local na criação de receitas caso o upload ou servidor falhem.

---

## 5. Guião Sugerido para o Vídeo de Demonstração (3–5 minutos)
1. **Arranque da Infraestrutura (20s):** mostrar `docker compose ps` com os 9 containers ativos e os 4 `/health` a responder `ok`.
2. **Modo Visitante (30s):** navegar no Feed (vídeos reais em reprodução), abrir filtros/ordenação, pesquisar receitas por inventário de ingredientes e pesquisar utilizadores; tentar dar like/comentar/criar/perfil e mostrar o bloqueio.
3. **Registo e Login (30s):** criar uma nova conta (escolhendo interesses) ou entrar com `@chef_bruno` / `123456`.
4. **Criação com Hardware + Media-Service (45s):** abrir "Criar", capturar foto/vídeo com a Câmara (ou escolher da Galeria), carregar em "Usar GPS" para obter cidade + coordenadas, preencher categoria/ingredientes/passos e publicar → mostrar notificação de publicação e a receita a aparecer no Feed e no Perfil.
5. **Interações Sociais, Listas e Mensagens (45s):** dar like, comentar, avaliar (0 a 5★), seguir um chef, criar uma lista de favoritos personalizada ("Jantares Rápidos"), adicionar uma receita e partilhar com um amigo; abrir o separador **Inbox** e o **Dashboard de Estatísticas** (histograma `0..5★`).
6. **Degradação Graciosa (30s):** executar `docker compose stop media-service` e mostrar que o Feed/Pesquisa/Perfil continuam funcionais sem crash; depois repor o container.
