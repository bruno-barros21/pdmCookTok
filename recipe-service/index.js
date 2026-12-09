const express = require('express');
const cors = require('cors');
const { Pool } = require('pg');

const app = express();
app.use(cors());
app.use(express.json());

const pool = new Pool({
  host: process.env.DB_HOST || 'recipes-db',
  user: process.env.DB_USER || 'recipe_admin',
  password: process.env.DB_PASSWORD || 'recipe_secret',
  database: process.env.DB_NAME || 'cooktok_recipes_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

const mapRecipeRow = (row) => ({
  id: row.id,
  title: row.title,
  description: row.description,
  category: row.category || 'Prato Principal',
  authorId: row.author_id,
  authorName: row.author_name,
  authorUsername: row.author_username || row.author_id,
  videoUrl: row.video_url || null,
  photoUrl: row.photo_url || null,
  ingredients: Array.isArray(row.ingredients) ? row.ingredients : [],
  steps: Array.isArray(row.steps) ? row.steps : [],
  durationMinutes: parseInt(row.duration_minutes, 10) || 0,
  portions: parseInt(row.portions, 10) || 1,
  difficulty: row.difficulty || 'MEDIUM',
  curiosities: row.curiosities || null,
  locationName: row.location_name || null,
  latitude: row.latitude !== null && row.latitude !== undefined ? parseFloat(row.latitude) : null,
  longitude: row.longitude !== null && row.longitude !== undefined ? parseFloat(row.longitude) : null,
  viewsCount: parseInt(row.views_count, 10) || 0,
  likesCount: parseInt(row.likes_count, 10) || 0,
  commentsCount: parseInt(row.comments_count, 10) || 0,
  averageRating: parseFloat(row.average_rating) || 0.0,
  ratingsCount: parseInt(row.ratings_count, 10) || 0,
  isLiked: false,
  isFavorite: false,
  createdAt: parseInt(row.created_at, 10) || Date.now(),
});

// Health check
app.get(['/health', '/api/recipes/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'recipe-service' });
  } catch (err) {
    res.status(503).json({ status: 'degraded', service: 'recipe-service', error: err.message });
  }
});

// 1. GET /api/recipes/feed?filter=recent|popular|rating|views&category=...&authorId=...&since=...
app.get('/api/recipes/feed', async (req, res) => {
  try {
    const filter = (req.query.filter || 'recent').toString();
    const category = (req.query.category || '').toString().trim();
    const authorId = (req.query.authorId || '').toString().trim();
    const since = req.query.since ? parseInt(req.query.since, 10) : null;

    const conditions = [];
    const params = [];

    if (category) {
      params.push(category);
      conditions.push(`LOWER(category) = LOWER($${params.length})`);
    }
    if (authorId) {
      params.push(authorId);
      conditions.push(`author_id = $${params.length}`);
    }
    if (since && !Number.isNaN(since)) {
      params.push(since);
      conditions.push(`created_at > $${params.length}`);
    }

    let orderBy = 'created_at DESC';
    if (filter === 'popular') orderBy = 'likes_count DESC, views_count DESC';
    if (filter === 'rating') orderBy = 'average_rating DESC, ratings_count DESC';
    if (filter === 'views') orderBy = 'views_count DESC';

    const whereClause = conditions.length > 0 ? `WHERE ${conditions.join(' AND ')}` : '';
    const { rows } = await pool.query(
      `SELECT * FROM recipes ${whereClause} ORDER BY ${orderBy}`,
      params
    );
    res.json(rows.map(mapRecipeRow));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 2. GET /api/recipes/author/:authorId/summary (Usado pelo social-service para estatísticas)
app.get('/api/recipes/author/:authorId/summary', async (req, res) => {
  try {
    const authorId = req.params.authorId;
    const { rows } = await pool.query(
      `SELECT id, views_count, likes_count, comments_count FROM recipes WHERE author_id = $1`,
      [authorId]
    );
    const recipeIds = rows.map((r) => r.id);
    const totalViews = rows.reduce((sum, r) => sum + (parseInt(r.views_count, 10) || 0), 0);
    const totalLikes = rows.reduce((sum, r) => sum + (parseInt(r.likes_count, 10) || 0), 0);
    const totalComments = rows.reduce((sum, r) => sum + (parseInt(r.comments_count, 10) || 0), 0);

    res.json({
      authorId,
      recipeIds,
      totalRecipes: rows.length,
      totalViews,
      totalLikes,
      totalComments,
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 3. GET /api/recipes/:id
app.get('/api/recipes/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('SELECT * FROM recipes WHERE id = $1', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Recipe not found' });
    res.json(mapRecipeRow(rows[0]));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 4. POST /api/recipes (Criar nova receita)
app.post('/api/recipes', async (req, res) => {
  try {
    const r = req.body;
    if (!r.title || !String(r.title).trim()) {
      return res.status(400).json({ error: 'Título da receita é obrigatório.' });
    }

    const id = r.id || `rec_${Date.now()}`;
    const createdAt = r.createdAt || Date.now();

    const query = `
      INSERT INTO recipes (
        id, title, description, category, author_id, author_name, author_username,
        video_url, photo_url, ingredients, steps, duration_minutes, portions, difficulty,
        curiosities, location_name, latitude, longitude,
        views_count, likes_count, comments_count, average_rating, ratings_count, created_at
      ) VALUES (
        $1, $2, $3, $4, $5, $6, $7, $8, $9, $10::jsonb, $11::jsonb, $12, $13, $14,
        $15, $16, $17, $18, $19, $20, $21, $22, $23, $24
      )
      ON CONFLICT (id) DO UPDATE SET
        title = EXCLUDED.title,
        description = EXCLUDED.description,
        category = EXCLUDED.category,
        video_url = COALESCE(EXCLUDED.video_url, recipes.video_url),
        photo_url = COALESCE(EXCLUDED.photo_url, recipes.photo_url)
      RETURNING *
    `;

    const values = [
      id,
      String(r.title).trim(),
      r.description || '',
      r.category || 'Prato Principal',
      r.authorId || 'user_1',
      r.authorName || 'Chef Bruno',
      r.authorUsername || r.authorId || 'chef_bruno',
      r.videoUrl || null,
      r.photoUrl || null,
      JSON.stringify(r.ingredients || []),
      JSON.stringify(r.steps || []),
      parseInt(r.durationMinutes, 10) || 0,
      parseInt(r.portions, 10) || 1,
      r.difficulty || 'MEDIUM',
      r.curiosities || null,
      r.locationName || null,
      r.latitude !== undefined ? r.latitude : null,
      r.longitude !== undefined ? r.longitude : null,
      parseInt(r.viewsCount, 10) || 0,
      parseInt(r.likesCount, 10) || 0,
      parseInt(r.commentsCount, 10) || 0,
      parseFloat(r.averageRating) || 0.0,
      parseInt(r.ratingsCount, 10) || 0,
      createdAt,
    ];

    const { rows } = await pool.query(query, values);
    res.status(201).json(mapRecipeRow(rows[0]));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 5. POST /api/recipes/search (Pesquisa por texto + Inventário inclusivo + Filtros)
app.post('/api/recipes/search', async (req, res) => {
  try {
    const queryText = (req.body.query || '').toString().toLowerCase().trim();
    const searchTerms = (req.body.ingredients || []).map((i) => String(i).toLowerCase().trim()).filter(Boolean);
    const maxDuration = req.body.maxDurationMinutes ? parseInt(req.body.maxDurationMinutes, 10) : null;
    const difficulties = (req.body.difficulties || []).map((d) => String(d).toLowerCase());
    const categories = (req.body.categories || []).map((c) => String(c).toLowerCase());
    const sortBy = (req.body.sortBy || 'recent').toString();

    const { rows } = await pool.query('SELECT * FROM recipes ORDER BY created_at DESC');
    const allRecipes = rows.map(mapRecipeRow);

    const diffLabelMap = { easy: 'fácil', medium: 'média', hard: 'difícil' };

    let filtered = allRecipes.filter((recipe) => {
      const ingNames = (recipe.ingredients || []).map((ing) => (ing.name || '').toLowerCase());

      const matchesQuery =
        !queryText ||
        recipe.title.toLowerCase().includes(queryText) ||
        recipe.description.toLowerCase().includes(queryText) ||
        recipe.category.toLowerCase().includes(queryText) ||
        recipe.authorName.toLowerCase().includes(queryText) ||
        ingNames.some((n) => n.includes(queryText));

      const matchesInventory =
        searchTerms.length === 0 ||
        searchTerms.every(
          (term) =>
            ingNames.some((rIng) => rIng.includes(term)) ||
            recipe.title.toLowerCase().includes(term)
        );

      const matchesDuration = maxDuration === null || recipe.durationMinutes <= maxDuration;

      const recipeDiffLower = recipe.difficulty.toLowerCase();
      const matchesDifficulty =
        difficulties.length === 0 ||
        difficulties.includes(recipeDiffLower) ||
        difficulties.includes(diffLabelMap[recipeDiffLower] || '');

      const matchesCategory =
        categories.length === 0 || categories.includes(recipe.category.toLowerCase());

      return matchesQuery && matchesInventory && matchesDuration && matchesDifficulty && matchesCategory;
    });

    if (sortBy === 'rating') filtered.sort((a, b) => b.averageRating - a.averageRating);
    else if (sortBy === 'popular') filtered.sort((a, b) => b.likesCount - a.likesCount);
    else if (sortBy === 'duration') filtered.sort((a, b) => a.durationMinutes - b.durationMinutes);
    else if (sortBy === 'recent') filtered.sort((a, b) => b.createdAt - a.createdAt);

    res.json(filtered);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 6. POST /api/recipes/:id/view (Incrementa visualizações reais)
app.post('/api/recipes/:id/view', async (req, res) => {
  try {
    const { rows } = await pool.query(
      'UPDATE recipes SET views_count = views_count + 1 WHERE id = $1 RETURNING *',
      [req.params.id]
    );
    if (rows.length === 0) return res.status(404).json({ error: 'Recipe not found' });
    res.json(mapRecipeRow(rows[0]));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 7. PATCH /api/recipes/:id/metrics (Sincronização de métricas vinda do social-service)
app.patch('/api/recipes/:id/metrics', async (req, res) => {
  try {
    const { likesCount, commentsCount, averageRating, ratingsCount } = req.body;
    const { rows } = await pool.query(
      `UPDATE recipes SET
         likes_count = COALESCE($1, likes_count),
         comments_count = COALESCE($2, comments_count),
         average_rating = COALESCE($3, average_rating),
         ratings_count = COALESCE($4, ratings_count)
       WHERE id = $5
       RETURNING *`,
      [
        likesCount !== undefined ? parseInt(likesCount, 10) : null,
        commentsCount !== undefined ? parseInt(commentsCount, 10) : null,
        averageRating !== undefined ? parseFloat(averageRating) : null,
        ratingsCount !== undefined ? parseInt(ratingsCount, 10) : null,
        req.params.id,
      ]
    );
    if (rows.length === 0) return res.status(404).json({ error: 'Recipe not found' });
    res.json(mapRecipeRow(rows[0]));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.listen(8080, () => {
  console.log('Recipe Service a correr no porto 8080');
});
