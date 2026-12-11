# Guia Completo para o Relatório Técnico — CookTok

Este documento reúne **toda a construção geral da aplicação CookTok** e o **histórico detalhado de todas as fases, decisões arquiteturais, funcionalidades, correções de bugs, melhorias de segurança e testes** realizados ao longo do desenvolvimento, para servir de base direta ao relatório académico e à apresentação/vídeo de demonstração.

---

## 1. Enquadramento e Objetivos do Projeto

O **CookTok** é uma aplicação móvel Android para descoberta, criação, avaliação e partilha social de receitas culinárias em formato de vídeos curtos e fotografias (estilo *feed* vertical *full-screen*).

### Perfis de Utilização
| Perfil | Capacidades Permitidas | Restrições (Gates) |
| :--- | :--- | :--- |
| **Visitante (sem conta)** | Ver o Feed (ordenado por ratings, vistas e likes), abrir detalhes da receita e comentários, pesquisar receitas (título, inventário, filtros) e utilizadores, abrir páginas públicas de chefs. | Bloqueado em: publicar receitas, dar gosto (*like*), comentar, avaliar (`0..5★`), seguir, guardar em favoritos/listas, partilhar receitas/mensagens e aceder ao separador **Perfil**. |
| **Utilizador Registado (JWT)** | Tudo o anterior + algoritmo **"Para Ti"** personalizado (interesses + chefs seguidos), criar receitas (Câmara/Galeria + GPS + ingredientes estruturados), dar likes, comentar, avaliar, seguir chefs, amigos mútuos, guardar nos Favoritos Gerais ou Listas Personalizadas, personalizar foto/bio/interesses, enviar mensagens/partilhas diretas, ver Dashboard de Estatísticas e receber notificações em background. | Só pode editar/apagar recursos próprios (validação anti-IDOR no backend por JWT). |

---

## 2. Arquitetura Geral do Sistema

### 2.1 Arquitetura Distribuída (4 Microsserviços Isolados + API Gateway)

A infraestrutura corre em **Docker Compose** com **9 containers**: 1 **API Gateway (Nginx)** + **4 microsserviços Node.js/Express** + **4 bases de dados PostgreSQL 15 isoladas** (*database-per-service*).

```mermaid
flowchart LR
    App["App Android (Jetpack Compose + OkHttp JWT)"] -->|"HTTP :8080 (única porta exposta)"| GW["Nginx API Gateway (:8080)"]
    GW -->|"/api/users/*"| US["user-service (:8080 interno)"]
    GW -->|"/api/recipes/*"| RS["recipe-service (:8080 interno)"]
    GW -->|"/api/social/*"| SS["social-service (:8080 interno)"]
    GW -->|"/api/media/*"| MS["media-service (:8080 interno)"]

    US --> UDB[("users-db (PostgreSQL)")]
    RS --> RDB[("recipes-db (PostgreSQL)")]
    SS --> SDB[("social-db (PostgreSQL)")]
    MS --> MDB[("media-db (PostgreSQL)")]
    MS --> VOL[("Volume media_uploads")]

    SS -.->|"PATCH /metrics (X-Internal-Secret) & GET /summary"| RS
```

> Apenas o container `api-gateway` expõe porta ao host (`8080:8080`). Os 4 microsserviços comunicam exclusivamente na rede privada Docker (`expose: ["8080"]`), impedindo o acesso direto externo e garantindo o controlo centralizado no Gateway.

#### Resumo dos 4 Microsserviços

| Microsserviço | Base de Dados Isolada | Responsabilidades & Endpoints Principais |
| :--- | :--- | :--- |
| **`user-service`** | `users-db` (`users`, `user_follows`) | Registo e Login com `scrypt` + emissão de **JWT HS256**, pesquisa de utilizadores estrita por `username`/`display_name`, edição de perfil + `avatarUrl`, `GET /friends` (**seguimento mútuo**), `GET /following` (**todos os seguidos**), `POST/DELETE /follow`. |
| **`recipe-service`** | `recipes-db` (`recipes`) | Feed ordenável (`recent`, `popular`, `rating`, `views`), criação de receitas autenticada (`POST /api/recipes`), pesquisa avançada por texto + inventário inclusivo + filtros (`POST /api/recipes/search`), incremento de visualizações (`POST /api/recipes/:id/view`), resumo por autor (`GET /author/:authorId/summary`) e sincronização interna protegida (`PATCH /:id/metrics`). |
| **`social-service`** | `social-db` (`recipe_likes`, `comments`, `recipe_ratings`, `favorite_lists`, `favorite_list_items`, `direct_messages`) | Likes por utilizador, comentários, avaliações `0..5★`, listas de favoritos personalizadas, mensagens/partilhas diretas, agregação de estatísticas do criador (histograma `0..5★` + total de vistas consultado ao `recipe-service` com *graceful degradation*). |
| **`media-service`** | `media-db` (`media_files`) + volume `media_uploads` | Upload *multipart* até 50 MB (fotos de receitas, vídeos curtos e fotos de perfil), validação de MIME + *magic bytes*, streaming de vídeo com **HTTP `Range` (`206 Partial Content`)** compatível com ExoPlayer, e eliminação protegida pelo dono. |

---

### 2.2 Arquitetura da Aplicação Android (MVVM Multi-Módulo + Offline-First)

A app segue **Jetpack Compose + MVVM + Unidirectional Data Flow (`StateFlow`) + Hilt (DI) + Room (Single Source of Truth)**, organizada em **10 módulos Gradle**:

| Módulo | Camada | Principais Ficheiros e Responsabilidades |
| :--- | :--- | :--- |
| `:app` | Aplicação / Navegação | `CookTokApplication` (WorkManager), `MainActivity` (NavHost global, barra flutuante estilo pílula, rota unificada `user_profile/{userId}`, deep-links de notificações), `AuthScreen` & `AuthViewModel`. |
| `:core:model` | Domínio puro (JVM) | `Recipe`, `Ingredient`, `Difficulty`, `User`, `UserSession`, `Comment`, `FavoriteList`, `DirectMessage`, `UserDashboardStats`. |
| `:core:database` | Persistência local (Room v2) | `CookTokDatabase`, `RecipeEntity` & `RecipeDao`, `FavoriteListEntity` & `FavoriteListDao` com serialização **JSON (`Gson`)** retrocompatível. |
| `:core:network` | Rede REST & Segurança | `NetworkModule` (`BASE_URL = http://10.0.2.2:8080/`), `AuthTokenInterceptor` (`Bearer JWT`), `CookTokApi`, `NetworkDtos`, `MediaPartFactory` (encapsula Multipart), `NetworkErrorParser`. |
| `:core:data` | Repositórios & Sessão | `SessionManager`, `OfflineFirstRecipeRepository`, `NetworkUserRepository`, `NetworkSocialRepository`, `CookTokNotificationHelper`, `NewContentSyncWorker`. |
| `:core:designsystem` | Design System | Recursos partilhados Material 3 (paleta Esmeralda `#1E8E52`). |
| `:feature:feed` | Ecrã Principal (Feed) | `FeedScreen`, `FeedViewModel`, `FeedComponents` (`ExoPlayer`, *double-tap* like, `SaveRecipeBottomSheet`, filtros, comentários, rating `0..5★`, amigos mútuos, partilha), `FeedModels`. |
| `:feature:search` | Pesquisa & Inventário | `SearchScreen`, `SearchViewModel`, `SearchComponents`, `SearchModels`, `SearchHistoryStore` (persistência de recentes). |
| `:feature:creation` | Publicação de Receitas | `CreationScreen`, `CreationViewModel`, `CreationComponents` (cartão de ingredientes estruturado, `InventoryIngredientPickerSheet`, frações e unidades), `RecipeLocationTagCard` (GPS), `ExternalShareHelper` (`ACTION_SEND`). |
| `:feature:profile` | Perfil Pessoal & Público | `ProfileScreen`, `ProfileViewModel`, `ProfileComponents` (foto de perfil customizável, Dashboard, Favoritos, Amigos Mútuos, Inbox), `PublicUserProfileScreen` & `PublicUserProfileViewModel`. |

---

## 3. Cronologia Completa da Construção e Evolução

### Fase 1 — Consolidação da Arquitetura v1 (4 Microsserviços + Offline-First + Hardware)
- **Decisão arquitetural:** Evolução de 2 serviços iniciais (`user-service`, `recipe-service`) para **4 microsserviços independentes** adicionando `social-service` e `media-service`, cada um com a sua base de dados PostgreSQL isolada.
- **Integração completa:** Room v2, Retrofit + Multipart, `SessionManager`, ecrã `AuthScreen`, reprodução real de vídeo com **Media3 ExoPlayer** e imagens com **Coil**, captura com **Câmara (`FileProvider`)** e **Photo Picker**, geolocalização **GPS (`FusedLocationProviderClient` + `Geocoder`)**, e **WorkManager** (`NewContentSyncWorker`) para notificações em background.
- **Resolução de conflito de toolchain:** Forçada a versão `org.jetbrains.kotlin:kotlin-metadata-jvm` no `build.gradle.kts` raiz para compatibilidade entre Hilt 2.57 e Kotlin 2.4.10.

### Fase 2 — Redesign Visual (Figma Esmeralda `#1E8E52`) & Diagnóstico Android 17
- **Integração do redesign visual (commits `23a56fa` e `7e5868e`):**
  - Identidade visual verde esmeralda (`#1E8E52`), barra de navegação flutuante em pílula, gestos *double-tap* para gostar, gestão melhorada de ciclo de vida do `ExoPlayer`, receitas *seed* offline e estabilidade de ordem no `VerticalPager` (`lockedOrderIds`).
- **Problema crítico resolvido no emulador Pixel 8 (Android 17 / API 37):**
  - **Sintoma:** Falha no login/registo apesar do backend Docker operacional.
  - **Causa raiz tripla:** (1) Restrições de rede local do Android 17; (2) permissão `ACCESS_LOCAL_NETWORK` no `AndroidManifest.xml` que ativava bloqueio de LAN mesmo com `targetSdk` inferior; (3) `<domain>10.0.2.2</domain>` no `network_security_config.xml` (o Android ignora IPs em `<domain>`).
  - **Solução aplicada:** `targetSdk = 36` (mantendo `compileSdk = 37`), remoção de `ACCESS_LOCAL_NETWORK`, `<base-config cleartextTrafficPermitted="true">` e adição de `NetworkErrorParser.kt`.

### Fase 3 — Bloco 1 de Refinamentos de Coerência Funcional e UX (commit `356c7e8`)
1. **Amigos = Seguimento Mútuo:** `GET /api/users/:id/friends` exige seguimento bidirecional (`A → B` e `B → A`); criado `GET /api/users/:id/following` para o botão *Seguir*, algoritmo *Para Ti* e *WorkManager*.
2. **Guardar Receitas centralizado no Feed:** `SaveRecipeBottomSheet` no botão *Guardar* do Feed para **Favoritos (Geral)**, **As Minhas Listas** e criação rápida **+ Nova Lista**.
3. **Pesquisa — Recentes vazios inicialmente e persistidos:** Removidos dados hardcoded; persistência real entre reinícios com `SearchHistoryStore`.
4. **Pesquisa de Receitas condicional:** Só apresenta resultados quando pelo menos 1 critério está ativo (**título/texto**, **inventário** ou **filtros**).
5. **Pesquisa de Utilizadores condicional e estrita:** Sem texto não pesquisa nem lista utilizadores; pesquisa apenas por **nome** ou **`@username`** (sem `bio`).
6. **Foto de Perfil Customizável:** Galeria (Photo Picker), Câmara (`TakePicture` + `FileProvider`) ou Remover Foto, com upload ao `media-service`, persistência via `PUT /api/users/:id` e renderização circular via Coil.

### Fase 4 — Bloco 2: Views, Ingredientes Estruturados e Navegação Unificada de Perfis (commit `ad99715`)
1. **Correção do Bug das Visualizações (`views`):**
   - `viewedInSession` limpo na troca de conta, indexado por `userId:recipeId` e sem contar auto-views do autor;
   - `LaunchedEffect` do `FeedScreen` corrigido com `rememberUpdatedState` sobre o ID real da receita visível;
   - Registo de views também ao abrir receitas na **Pesquisa** (`SearchViewModel.openRecipeDetail`);
   - Atualização e reset de estatísticas no **Perfil** ao entrar no separador ou trocar de conta.
2. **Criação de Receitas — Ingredientes, Especificações, Unidades e Frações:**
   - Cartão estruturado `IngredientDraftCard` + `InventoryIngredientPickerSheet` sincronizado com o Inventário;
   - Seleção do inventário, sugestões *inline* ou escrita à mão + campo opcional **Especificação / Marca** (ex.: `Natas (Mimosa)`, mantendo compatibilidade com o filtro de Inventário);
   - Quantidade livre ou por **Frações rápidas** (`1/4`, `1/3`, `1/2`, `2/3`, `3/4`) + seletor/escrita livre de **Unidades** (`g`, `kg`, `ml`, `L`, `un`, `dentes`, `c. sopa`, `c. chá`, `chávena`, `q.b.`).
3. **Página Pública Unificada de Utilizador (`user_profile/{userId}`):**
   - `PublicUserProfileScreen` apresenta apenas **personalização do utilizador** (foto, nome, `@username`, descrição/"Sobre mim", botão Seguir) e as suas **Receitas** clicáveis;
   - Todos os botões/cartões de utilizadores (Feed, Amigos, Pesquisa, Inbox) usam a mesma rota;
   - `popBackStack` limpo para o Feed ao clicar numa receita (com limpeza automática de filtros ativos no Feed se necessário).

### Fase 5 — Segurança (Hardening), Qualidade de Código e Testes Unitários
1. **Autenticação JWT HS256 & Anti-IDOR:**
   - JWT assinado com `HMAC-SHA256` e `timingSafeEqual` nos 4 serviços + `AuthInterceptor` no OkHttp + validação de titularidade (`req.auth.sub`) em todos os endpoints protegidos.
2. **Isolamento de Rede e Proteção de Rotas Internas:**
   - Portas `8081..8084` fechadas ao exterior; `PATCH /api/recipes/:id/metrics` bloqueado no Nginx (`403`) e autenticado internamente com `X-Internal-Secret`; segredos externalizados para `.env` / `.env.example`.
3. **Hardening de Uploads, Login, Room e Backups:**
   - `media-service`: *whitelist* de MIME (exclui `SVG`/HTML), verificação de **magic bytes**, proteção *Path Traversal*, `X-Content-Type-Options: nosniff` e `CSP: default-src 'none'`.
   - `user-service`: *rate limiting* no login (`429`), password mínima de 6 caracteres no registo e mensagens `500` genéricas.
   - Room: serialização **JSON (`Gson`)** retrocompatível em `RecipeEntity` e `FavoriteListEntity`.
   - Backups Android: `cooktok_session_prefs.xml` excluído de cloud backup e device transfer.
4. **Bateria de Testes Unitários (8 módulos):**
   - `DatabaseSerializationTest`, `AuthInterceptorTest`, `SessionManagerTest`, `CreationViewModelTest`, `SearchViewModelTest`, `FeedViewModelTest`, `ProfileViewModelTest`, `CookTokDomainTest`.

---

## 4. Fluxo de Autenticação e Segurança

```mermaid
sequenceDiagram
    participant App as App Android (OkHttp AuthInterceptor)
    participant GW as Nginx API Gateway (:8080)
    participant US as user-service
    participant SS as social-service
    participant RS as recipe-service

    App->>GW: POST /api/users/login (username, password)
    GW->>US: Proxy pedido
    US->>US: Verifica scrypt + timingSafeEqual + Rate Limit
    US-->>App: 200 OK + JWT HS256 (sub, username, exp)
    App->>App: Guarda JWT em SessionManager (excluído de backups)

    App->>GW: POST /api/social/recipes/:id/like (Authorization: Bearer JWT)
    GW->>SS: Encaminha com header Authorization
    SS->>SS: Valida assinatura JWT e extrai req.auth.sub
    SS->>RS: PATCH /api/recipes/:id/metrics (X-Internal-Secret)
    RS-->>SS: 200 OK
    SS-->>App: 200 OK (isLiked, likesCount)

    Note over App,GW: Tentativa externa a /api/recipes/:id/metrics é bloqueada com 403 no Nginx
```

---

## 5. Estratégia de Degradação Graciosa (*Graceful Degradation*)

1. **API Gateway dinâmico:** `resolver 127.0.0.11` com variáveis de upstream no `nginx.conf`.
2. **Timeouts inter-serviços:** `social-service` consulta `recipe-service` com `AbortController` (2s–2.5s) e devolve `degraded: true` se `recipe-service` estiver offline.
3. **Offline-First no Android:** Room mantém cache local de receitas e listas de favoritos; receitas *seed* evitam ecrã vazio sem rede; fallback visual no Feed e persistência local na criação caso o servidor falhe.

---

## 6. Limitações Conhecidas e Trabalho Futuro

- **HTTPS / TLS em produção:** Em ambiente local (emulador `10.0.2.2:8080`), o tráfego usa HTTP *cleartext*; em produção o Nginx terminaria TLS e o Android restringiria *cleartext* a `debug-overrides`.
- **Cifragem do token em repouso:** Uso de `EncryptedSharedPreferences` / DataStore cifrado com Android Keystore em produção.
- **Paginação e pesquisa SQL `JSONB`:** Índices GIN e paginação por cursor no `recipe-service` para escalar acima de centenas de receitas.
- **Adaptação à conectividade (v2):** Ajuste automático da qualidade/pré-carregamento de vídeo consoante Wi-Fi vs. dados móveis (`ConnectivityManager`).
- **Modularização de UI:** Centralizar cores/constantes em `:core:designsystem` e decompor os ficheiros `*Components.kt` maiores.

---

## 7. Estrutura Recomendada para o Relatório Final

1. **Introdução e Requisitos** — Problema, visão do CookTok, requisitos funcionais (Visitante vs. Registado) e não-funcionais.
2. **Arquitetura da Aplicação Móvel** — 10 módulos Gradle, MVVM + `StateFlow` + Hilt, Room JSON Offline-First, Navegação Compose, Hardware e Permissões.
3. **Infraestrutura Distribuída e API REST** — 9 containers Docker Compose, 4 microsserviços + BDs isoladas, Nginx API Gateway e *Graceful Degradation*.
4. **Funcionalidades e Evolução Iterativa (UX)** — Feed + *SaveRecipeBottomSheet*, Pesquisa condicional + Recentes, Criação estruturada de ingredientes/quantidades/frações, Perfil pessoal + Foto customizável + Página Pública Unificada.
5. **Segurança, Desafios Técnicos e Testes** — Caso Android 17 (API 37), Hardening completo (JWT, anti-IDOR, isolamento de portas, `/metrics`, *magic bytes*, *rate limiting*, backups) e cobertura de testes unitários nos 8 módulos.
6. **Conclusão e Trabalho Futuro** — Balanço final e próximos passos.

---

## 8. Guião Sugerido para o Vídeo de Demonstração (4–5 min)

1. **Infraestrutura (25s):** `docker compose ps` (9 containers ativos, apenas `:8080` exposto) e `/health`.
2. **Modo Visitante & Pesquisa Condicional (45s):** Feed, Pesquisa sem recentes/resultados iniciais, filtro por Inventário, pesquisa de utilizadores e bloqueio de visitante.
3. **Autenticação JWT & Foto de Perfil (40s):** Login/registo JWT, abertura do Perfil e alteração da foto de perfil.
4. **Criação Avançada de Receita (55s):** Câmara/Galeria + GPS + ingrediente do **Inventário** com **Especificação/Marca**, **Fração** e **Unidade**, publicação e notificação.
5. **Interação Social, Guardar, Views & Perfil Público Unificado (60s):** *Guardar Receita* no Feed (Favoritos Gerais + Nova Lista), clicar no `@username` → Página Pública → abrir receita no Feed (mostrando incremento de views), Amigos Mútuos, Inbox e Dashboard `0..5★`.
6. **Segurança & Degradação Graciosa (35s):** Demonstrar `401`/`403` em acessos não autorizados/internos e parar `media-service` sem crash da app.
