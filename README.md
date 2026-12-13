# CookTok

Aplicação móvel Android (**Kotlin + Jetpack Compose + MVVM multi-módulo**) para visualização, criação, avaliação e partilha social de receitas em vídeos curtos e fotografias, suportada por uma infraestrutura distribuída de **4 microsserviços independentes** em Docker Compose com **API Gateway Nginx** e autenticação **JWT HS256**.

---

## Arquitetura

### 1. Backend (4 Microsserviços Isolados + 4 BDs PostgreSQL + API Gateway)
- **API Gateway (`nginx:alpine` — única porta exposta `:8080`)**: resolução dinâmica interna (`127.0.0.11`), encaminhamento com headers `Authorization`, timeouts defensivos (`90s` em `/api/media`, limite `50 MB`), headers de segurança (`X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`) e bloqueio externo da rota interna `/api/recipes/*/metrics` (`403`).
- **`user-service` (`users-db`)**: registo/login com hash `scrypt` + comparação em tempo constante (`timingSafeEqual`), emissão/validação de **JWT HS256**, *rate limiting* no login (`429`), pesquisa de utilizadores por nome/`@username`, edição de perfil + `avatarUrl`, **amigos mútuos** (`GET /friends`), seguidos (`GET /following`) e `POST/DELETE /follow`.
- **`recipe-service` (`recipes-db`)**: receitas categorizadas, feed ordenável, criação autenticada (`POST /api/recipes` vinculada ao `sub` do JWT), pesquisa por texto + inventário inclusivo + filtros, GPS (`latitude`, `longitude`), incremento real de visualizações e sincronização interna protegida (`PATCH /:id/metrics` com `X-Internal-Secret`).
- **`social-service` (`social-db`)**: likes por utilizador, comentários, avaliações `0..5★`, listas de favoritos personalizadas (com verificação anti-IDOR), conversas diretas (`GET /conversations/:peerId/messages`, `PATCH /conversations/:peerId/read`, `POST /messages`) e Dashboard de estatísticas (`0..5★`) com degradação graciosa caso `recipe-service` esteja offline.
- **`media-service` (`media-db` + volume `media_uploads`)**: upload `multipart/form-data` autenticado até `50 MB` com *whitelist* de MIME + validação binária (**magic bytes**), proteção contra *Path Traversal*, headers `nosniff` + `CSP: default-src 'none'`, e streaming com **HTTP `Range` (`206 Partial Content`)** para Media3 ExoPlayer.

### 2. Aplicação Android (11 Módulos Gradle — MVVM + Hilt + Room Offline-First)
- `:app` — `CookTokApplication` (WorkManager), `MainActivity` (barra flutuante de 5 separadores, rota unificada `user_profile/{userId}`, rota `chat/{friendId}`, deep-links de notificações), `AuthScreen`.
- `:core:model` — modelos de domínio puros (`Recipe`, `Ingredient`, `User`, `UserSession`, `Comment`, `FavoriteList`, `DirectMessage`, `UserDashboardStats`).
- `:core:database` — cache offline Room (`CookTokDatabase` v2) com serialização **JSON (`Gson`)** retrocompatível.
- `:core:network` — Retrofit + OkHttp (`AuthInterceptor` Bearer JWT, timeouts `10s/30s/90s`, deteção automática Emulador `10.0.2.2` vs. LAN), `MediaPartFactory`, `NetworkErrorParser`.
- `:core:data` — `SessionManager` (excluído de backups Android), `OfflineFirstRecipeRepository` (inclui conversão automática HEIC → JPEG), `NetworkUserRepository` (HEIC → JPEG na foto de perfil), `NetworkSocialRepository`, `CookTokNotificationHelper` e `NewContentSyncWorker`.
- `:core:designsystem` — base visual Material 3 (identidade Esmeralda `#1E8E52`).
- `:feature:feed` — `VerticalPager` full-screen com **Media3 ExoPlayer (`TextureView`)** + **Coil**, *double-tap* like, algoritmo *Para Ti* (Registados) vs. ranking (Visitantes), `SaveRecipeBottomSheet` (Favoritos Gerais + Listas Personalizadas), comentários, rating `0..5★`, amigos mútuos e partilha.
- `:feature:search` — pesquisa condicional de receitas (texto + inventário inclusivo + filtros) e utilizadores (`nome`/`@username`), com histórico de recentes persistido (`SearchHistoryStore`).
- `:feature:creation` — captura via Câmara (foto/vídeo com `FileProvider` e permissão runtime), Photo Picker, GPS (`FusedLocationProviderClient` + `Geocoder`), **ingredientes estruturados** (seletor do Inventário, escrita livre, especificação/marca, unidades e frações `1/4..3/4`), upload e partilha externa (`ACTION_SEND`).
- `:feature:chat` — **5.ª página dedicada a Conversas com Amigos**: lista de conversas existentes com contagem de não lidas, modal **Nova Conversa** (amigos mútuos), chat em balões com *polling* automático e envio/abertura direta de receitas partilhadas.
- `:feature:profile` — perfil pessoal (foto de perfil customizável, Dashboard + histograma `0..5★`, receitas criadas, listas de favoritos, amigos mútuos) + **página pública unificada** (`PublicUserProfileScreen`) para qualquer outro utilizador.

---

## Como Executar

### 1. Configurar Variáveis de Ambiente (Opcional)
O `docker-compose.yml` tem valores *default* prontos para execução imediata em ambiente local. Para personalizar segredos:
```bash
cp .env.example .env
```

### 2. Arrancar Infraestrutura Docker
```bash
docker compose up -d --build
docker compose ps
```

Verificar saúde dos 4 serviços via API Gateway (`:8080`):
- `http://localhost:8080/health`
- `http://localhost:8080/api/users/health`
- `http://localhost:8080/api/recipes/health`
- `http://localhost:8080/api/social/health`
- `http://localhost:8080/api/media/health`

### 3. População das Bases de Dados (Seed Data)
As 4 bases de dados PostgreSQL isoladas são **populadas automaticamente no primeiro arranque** através dos ficheiros `init.sql` montados em `/docker-entrypoint-initdb.d/init.sql` (`user-service/init.sql`, `recipe-service/init.sql`, `social-service/init.sql` e `media-service/init.sql`). No arranque do `user-service`, as palavras-passe iniciais são automaticamente convertidas para *hash* `scrypt`.

Para limpar os volumes e **repopular todas as bases de dados de raiz** (por exemplo, após testes):
```bash
docker compose down -v
docker compose up -d --build
```

#### Contas de Demonstração (Seed Data)
Todas as contas iniciais usam a password **`123456`**:
- `@chef_bruno` (`user_1`) — amigo mútuo de `@maria_cook`
- `@maria_cook` (`user_2`) — amiga mútua de `@chef_bruno`
- `@chef_tiago` (`user_3`)
- `@ines_pastelaria` (`user_4`)

### 4. Compilar, Testar e Executar a App Android
```bash
./gradlew testDebugUnitTest :app:assembleDebug
```
Abrir o projeto no **Android Studio** e executar num emulador Android (recomendado **Android 14 / API 34** ou **Android 12–16**, `minSdk = 26`).

---

## Testar Segurança & Degradação Graciosa
- **Segurança:** `PATCH http://localhost:8080/api/recipes/rec_1/metrics` devolve `403 Forbidden`; `PUT http://localhost:8080/api/users/user_1` sem JWT devolve `401 Unauthorized`; tentativas de alterar recursos de outro utilizador devolvem `403 Forbidden`.
- **Degradação Graciosa:**
  - `docker compose stop media-service` → Feed, Pesquisa, Ingredientes, Comentários, Conversas e Perfil continuam operacionais com fallback visual.
  - `docker compose stop recipe-service` → `social-service` continua a responder nas estatísticas (`degraded: true`) e a app continua navegável via cache Room.
  - Repor tudo: `docker compose start media-service recipe-service`.
