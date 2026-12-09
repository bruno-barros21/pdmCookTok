const express = require('express');
const cors = require('cors');
const { Pool } = require('pg');

const app = express();
app.use(cors());
app.use(express.json());

const RECIPE_SERVICE_URL = process.env.RECIPE_SERVICE_URL || 'http://recipe-service:8080';

const pool = new Pool({
  host: process.env.DB_HOST || 'social-db',
  user: process.env.DB_USER || 'social_admin',
  password: process.env.DB_PASSWORD || 'social_secret',
  database: process.env.DB_NAME || 'cooktok_social_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

// Comunicação inter-serviço defensiva com timeout curto (graceful degradation)
async function syncRecipeMetricsBestEffort(recipeId) {
  try {
    const [likesRes, commentsRes, ratingRes] = await Promise.all([
      pool.query('SELECT COUNT(*) AS count FROM recipe_likes WHERE recipe_id = $1', [recipeId]),
      pool.query('SELECT COUNT(*) AS count FROM comments WHERE recipe_id = $1', [recipeId]),
      pool.query('SELECT COALESCE(AVG(stars), 0) AS avg, COUNT(*) AS count FROM recipe_ratings WHERE recipe_id = $1', [recipeId]),
    ]);

    const payload = {
      likesCount: parseInt(likesRes.rows[0].count, 10) || 0,
      commentsCount: parseInt(commentsRes.rows[0].count, 10) || 0,
      averageRating: parseFloat(ratingRes.rows[0].avg) || 0.0,
      ratingsCount: parseInt(ratingRes.rows[0].count, 10) || 0,
    };

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 2000);
    await fetch(`${RECIPE_SERVICE_URL}/api/recipes/${encodeURIComponent(recipeId)}/metrics`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload),
      signal: controller.signal,
    });
    clearTimeout(timer);
    return payload;
  } catch (err) {
    console.warn(`Sync metrics with recipe-service skipped (${recipeId}): ${err.message}`);
    return null;
  }
}

async function fetchAuthorRecipeSummaryBestEffort(authorId) {
  try {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 2500);
    const res = await fetch(
      `${RECIPE_SERVICE_URL}/api/recipes/author/${encodeURIComponent(authorId)}/summary`,
      { signal: controller.signal }
    );
    clearTimeout(timer);
    if (!res.ok) return { degraded: true, recipeIds: [], totalViews: 0 };
    const data = await res.json();
    return {
      degraded: false,
      recipeIds: Array.isArray(data.recipeIds) ? data.recipeIds : [],
      totalViews: parseInt(data.totalViews, 10) || 0,
    };
  } catch (err) {
    console.warn(`recipe-service unavailable for stats (${authorId}): ${err.message}`);
    return { degraded: true, recipeIds: [], totalViews: 0 };
  }
}

// Health check
app.get(['/health', '/api/social/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'social-service' });
  } catch (err) {
    res.status(503).json({ status: 'degraded', service: 'social-service', error: err.message });
  }
});

// ==========================================
// 1. LIKES POR UTILIZADOR
// ==========================================
app.post('/api/social/recipes/:id/like', async (req, res) => {
  try {
    const recipeId = req.params.id;
    const userId = (req.body.userId || '').trim();
    if (!userId) return res.status(400).json({ error: 'userId é obrigatório.' });

    const existing = await pool.query(
      'SELECT 1 FROM recipe_likes WHERE recipe_id = $1 AND user_id = $2',
      [recipeId, userId]
    );

    let isLiked;
    if (existing.rows.length > 0) {
      await pool.query('DELETE FROM recipe_likes WHERE recipe_id = $1 AND user_id = $2', [recipeId, userId]);
      isLiked = false;
    } else {
      await pool.query(
        'INSERT INTO recipe_likes (recipe_id, user_id, created_at) VALUES ($1, $2, $3)',
        [recipeId, userId, Date.now()]
      );
      isLiked = true;
    }

    const countRes = await pool.query(
      'SELECT COUNT(*) AS count FROM recipe_likes WHERE recipe_id = $1',
      [recipeId]
    );
    const likesCount = parseInt(countRes.rows[0].count, 10) || 0;

    await syncRecipeMetricsBestEffort(recipeId);
    res.json({ recipeId, isLiked, likesCount });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.get('/api/social/users/:userId/likes', async (req, res) => {
  try {
    const { rows } = await pool.query(
      'SELECT recipe_id FROM recipe_likes WHERE user_id = $1 ORDER BY created_at DESC',
      [req.params.userId]
    );
    res.json(rows.map((r) => r.recipe_id));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// ==========================================
// 2. COMENTÁRIOS
// ==========================================
app.get('/api/social/recipes/:id/comments', async (req, res) => {
  try {
    const { rows } = await pool.query(
      'SELECT * FROM comments WHERE recipe_id = $1 ORDER BY created_at DESC',
      [req.params.id]
    );
    res.json(
      rows.map((c) => ({
        id: c.id,
        recipeId: c.recipe_id,
        authorId: c.author_id,
        authorName: c.author_name,
        authorUsername: c.author_username || c.author_id,
        authorAvatarUrl: c.author_avatar_url || null,
        text: c.text,
        rating: c.rating,
        createdAt: parseInt(c.created_at, 10) || Date.now(),
      }))
    );
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.post('/api/social/recipes/:id/comments', async (req, res) => {
  try {
    const recipeId = req.params.id;
    const c = req.body;
    const text = (c.text || '').trim();
    if (!text) return res.status(400).json({ error: 'O texto do comentário é obrigatório.' });

    const id = c.id || `com_${Date.now()}`;
    const createdAt = c.createdAt || Date.now();
    const rating =
      c.rating !== null && c.rating !== undefined
        ? Math.max(0, Math.min(5, parseInt(c.rating, 10)))
        : null;

    const { rows } = await pool.query(
      `INSERT INTO comments (id, recipe_id, author_id, author_name, author_username, author_avatar_url, text, rating, created_at)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)
       RETURNING *`,
      [
        id,
        recipeId,
        c.authorId || 'user_1',
        c.authorName || 'Chef Bruno',
        c.authorUsername || c.authorId || 'chef_bruno',
        c.authorAvatarUrl || null,
        text,
        rating,
        createdAt,
      ]
    );

    if (rating !== null && c.authorId) {
      await pool.query(
        `INSERT INTO recipe_ratings (recipe_id, user_id, stars, updated_at)
         VALUES ($1, $2, $3, $4)
         ON CONFLICT (recipe_id, user_id) DO UPDATE SET stars = EXCLUDED.stars, updated_at = EXCLUDED.updated_at`,
        [recipeId, c.authorId, rating, createdAt]
      );
    }

    await syncRecipeMetricsBestEffort(recipeId);

    const saved = rows[0];
    res.status(201).json({
      id: saved.id,
      recipeId: saved.recipe_id,
      authorId: saved.author_id,
      authorName: saved.author_name,
      authorUsername: saved.author_username || saved.author_id,
      authorAvatarUrl: saved.author_avatar_url || null,
      text: saved.text,
      rating: saved.rating,
      createdAt: parseInt(saved.created_at, 10),
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// ==========================================
// 3. AVALIAÇÕES (0 A 5 ESTRELAS)
// ==========================================
app.post('/api/social/recipes/:id/rating', async (req, res) => {
  try {
    const recipeId = req.params.id;
    const userId = (req.body.userId || '').trim();
    const rawStars = parseInt(req.body.stars, 10);

    if (!userId || Number.isNaN(rawStars) || rawStars < 0 || rawStars > 5) {
      return res.status(400).json({ error: 'userId e stars (0 a 5) são obrigatórios.' });
    }

    await pool.query(
      `INSERT INTO recipe_ratings (recipe_id, user_id, stars, updated_at)
       VALUES ($1, $2, $3, $4)
       ON CONFLICT (recipe_id, user_id) DO UPDATE SET stars = EXCLUDED.stars, updated_at = EXCLUDED.updated_at`,
      [recipeId, userId, rawStars, Date.now()]
    );

    const agg = await pool.query(
      'SELECT COALESCE(AVG(stars), 0) AS avg, COUNT(*) AS count FROM recipe_ratings WHERE recipe_id = $1',
      [recipeId]
    );
    const averageRating = parseFloat(agg.rows[0].avg) || 0.0;
    const ratingsCount = parseInt(agg.rows[0].count, 10) || 0;

    await syncRecipeMetricsBestEffort(recipeId);

    res.json({
      recipeId,
      userRating: rawStars,
      averageRating,
      ratingsCount,
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.get('/api/social/users/:userId/ratings', async (req, res) => {
  try {
    const { rows } = await pool.query(
      'SELECT recipe_id, stars FROM recipe_ratings WHERE user_id = $1',
      [req.params.userId]
    );
    const map = {};
    rows.forEach((r) => {
      map[r.recipe_id] = parseInt(r.stars, 10);
    });
    res.json(map);
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// ==========================================
// 4. LISTAS DE FAVORITOS PERSONALIZADAS
// ==========================================
app.get('/api/social/users/:userId/lists', async (req, res) => {
  try {
    const listsRes = await pool.query(
      'SELECT * FROM favorite_lists WHERE user_id = $1 ORDER BY created_at ASC',
      [req.params.userId]
    );
    const listIds = listsRes.rows.map((l) => l.id);

    let itemsByList = {};
    if (listIds.length > 0) {
      const itemsRes = await pool.query(
        'SELECT list_id, recipe_id FROM favorite_list_items WHERE list_id = ANY($1::varchar[]) ORDER BY added_at DESC',
        [listIds]
      );
      itemsRes.rows.forEach((item) => {
        if (!itemsByList[item.list_id]) itemsByList[item.list_id] = [];
        itemsByList[item.list_id].push(item.recipe_id);
      });
    }

    res.json(
      listsRes.rows.map((l) => ({
        id: l.id,
        userId: l.user_id,
        name: l.name,
        recipeIds: itemsByList[l.id] || [],
        createdAt: parseInt(l.created_at, 10),
      }))
    );
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.post('/api/social/users/:userId/lists', async (req, res) => {
  try {
    const userId = req.params.userId;
    const name = (req.body.name || '').trim();
    if (!name) return res.status(400).json({ error: 'Nome da lista é obrigatório.' });

    const id = `list_${Date.now()}`;
    const createdAt = Date.now();
    const { rows } = await pool.query(
      `INSERT INTO favorite_lists (id, user_id, name, created_at)
       VALUES ($1, $2, $3, $4)
       ON CONFLICT (user_id, name) DO UPDATE SET name = EXCLUDED.name
       RETURNING *`,
      [id, userId, name, createdAt]
    );

    const saved = rows[0];
    res.status(201).json({
      id: saved.id,
      userId: saved.user_id,
      name: saved.name,
      recipeIds: [],
      createdAt: parseInt(saved.created_at, 10),
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.delete('/api/social/lists/:listId', async (req, res) => {
  try {
    await pool.query('DELETE FROM favorite_lists WHERE id = $1', [req.params.listId]);
    res.json({ deleted: true, id: req.params.listId });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.post('/api/social/lists/:listId/recipes', async (req, res) => {
  try {
    const listId = req.params.listId;
    const recipeId = (req.body.recipeId || '').trim();
    if (!recipeId) return res.status(400).json({ error: 'recipeId é obrigatório.' });

    await pool.query(
      `INSERT INTO favorite_list_items (list_id, recipe_id, added_at)
       VALUES ($1, $2, $3)
       ON CONFLICT (list_id, recipe_id) DO NOTHING`,
      [listId, recipeId, Date.now()]
    );
    res.status(201).json({ listId, recipeId, added: true });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.delete('/api/social/lists/:listId/recipes/:recipeId', async (req, res) => {
  try {
    await pool.query(
      'DELETE FROM favorite_list_items WHERE list_id = $1 AND recipe_id = $2',
      [req.params.listId, req.params.recipeId]
    );
    res.json({ listId: req.params.listId, recipeId: req.params.recipeId, removed: true });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// ==========================================
// 5. PARTILHAS DIRETAS & MENSAGENS
// ==========================================
app.post('/api/social/messages', async (req, res) => {
  try {
    const m = req.body;
    if (!m.senderId || !m.recipientId) {
      return res.status(400).json({ error: 'senderId e recipientId são obrigatórios.' });
    }
    if (!m.recipeId && !(m.text || '').trim()) {
      return res.status(400).json({ error: 'Indica uma receita para partilhar ou uma mensagem.' });
    }

    const id = `msg_${Date.now()}`;
    const createdAt = Date.now();
    const { rows } = await pool.query(
      `INSERT INTO direct_messages (id, sender_id, sender_name, sender_username, recipient_id, recipe_id, recipe_title, text, is_read, created_at)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, false, $9)
       RETURNING *`,
      [
        id,
        m.senderId,
        m.senderName || 'Chef CookTok',
        m.senderUsername || m.senderId,
        m.recipientId,
        m.recipeId || null,
        m.recipeTitle || null,
        (m.text || '').trim(),
        createdAt,
      ]
    );

    const saved = rows[0];
    res.status(201).json({
      id: saved.id,
      senderId: saved.sender_id,
      senderName: saved.sender_name,
      senderUsername: saved.sender_username,
      recipientId: saved.recipient_id,
      recipeId: saved.recipe_id,
      recipeTitle: saved.recipe_title,
      text: saved.text,
      isRead: saved.is_read,
      createdAt: parseInt(saved.created_at, 10),
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.get('/api/social/users/:userId/messages', async (req, res) => {
  try {
    const userId = req.params.userId;
    const since = req.query.since ? parseInt(req.query.since, 10) : null;

    let query = `
      SELECT * FROM direct_messages
      WHERE recipient_id = $1 OR sender_id = $1
    `;
    const params = [userId];
    if (since && !Number.isNaN(since)) {
      params.push(since);
      query += ` AND created_at > $2`;
    }
    query += ' ORDER BY created_at DESC LIMIT 100';

    const { rows } = await pool.query(query, params);
    res.json(
      rows.map((m) => ({
        id: m.id,
        senderId: m.sender_id,
        senderName: m.sender_name,
        senderUsername: m.sender_username,
        recipientId: m.recipient_id,
        recipeId: m.recipe_id,
        recipeTitle: m.recipe_title,
        text: m.text,
        isRead: m.is_read,
        createdAt: parseInt(m.created_at, 10),
      }))
    );
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// ==========================================
// 6. ESTATÍSTICAS DO CRIADOR (DASHBOARD + HISTOGRAMA 0..5)
// ==========================================
app.get('/api/social/users/:userId/stats', async (req, res) => {
  try {
    const userId = req.params.userId;
    const fallbackIds = (req.query.recipeIds || '')
      .toString()
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);

    const summary = await fetchAuthorRecipeSummaryBestEffort(userId);
    const recipeIds = summary.recipeIds.length > 0 ? summary.recipeIds : fallbackIds;

    const histogram = { 0: 0, 1: 0, 2: 0, 3: 0, 4: 0, 5: 0 };
    if (recipeIds.length === 0) {
      return res.json({
        totalViews: summary.totalViews,
        totalLikes: 0,
        totalComments: 0,
        averageRating: 0.0,
        ratingsHistogram: histogram,
        degraded: summary.degraded,
      });
    }

    const [likesRes, commentsRes, histRes] = await Promise.all([
      pool.query('SELECT COUNT(*) AS count FROM recipe_likes WHERE recipe_id = ANY($1::varchar[])', [recipeIds]),
      pool.query('SELECT COUNT(*) AS count FROM comments WHERE recipe_id = ANY($1::varchar[])', [recipeIds]),
      pool.query(
        'SELECT stars, COUNT(*) AS count FROM recipe_ratings WHERE recipe_id = ANY($1::varchar[]) GROUP BY stars',
        [recipeIds]
      ),
    ]);

    let weightedSum = 0;
    let totalRatings = 0;
    histRes.rows.forEach((r) => {
      const s = parseInt(r.stars, 10);
      const cnt = parseInt(r.count, 10);
      if (s >= 0 && s <= 5) {
        histogram[s] = cnt;
        weightedSum += s * cnt;
        totalRatings += cnt;
      }
    });

    res.json({
      totalViews: summary.totalViews,
      totalLikes: parseInt(likesRes.rows[0].count, 10) || 0,
      totalComments: parseInt(commentsRes.rows[0].count, 10) || 0,
      averageRating: totalRatings > 0 ? parseFloat((weightedSum / totalRatings).toFixed(2)) : 0.0,
      ratingsHistogram: histogram,
      degraded: summary.degraded,
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.listen(8080, () => {
  console.log('Social Service a correr no porto 8080');
});
