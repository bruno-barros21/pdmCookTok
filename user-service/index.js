const express = require('express');
const cors = require('cors');
const crypto = require('crypto');
const { Pool } = require('pg');

const app = express();
app.use(cors());
app.use(express.json());

const pool = new Pool({
  host: process.env.DB_HOST || 'users-db',
  user: process.env.DB_USER || 'user_admin',
  password: process.env.DB_PASSWORD || 'user_secret',
  database: process.env.DB_NAME || 'cooktok_users_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

function hashPassword(password) {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(password, salt, 64).toString('hex');
  return `${salt}:${derived}`;
}

function verifyPassword(password, storedHash) {
  if (!storedHash || !storedHash.includes(':')) return false;
  const [salt, keyHex] = storedHash.split(':');
  const derived = crypto.scryptSync(password, salt, 64);
  const keyBuf = Buffer.from(keyHex, 'hex');
  if (derived.length !== keyBuf.length) return false;
  return crypto.timingSafeEqual(derived, keyBuf);
}

function generateSessionToken(userId) {
  return `cooktok_${userId}_${crypto.randomBytes(16).toString('hex')}`;
}

async function upgradeSeedPasswords() {
  try {
    const { rows } = await pool.query("SELECT id FROM users WHERE password_hash = 'INIT_123456'");
    for (const row of rows) {
      const hashed = hashPassword('123456');
      await pool.query('UPDATE users SET password_hash = $1 WHERE id = $2', [hashed, row.id]);
    }
    if (rows.length > 0) {
      console.log(`Seed passwords hashed for ${rows.length} users.`);
    }
  } catch (err) {
    console.error('Error upgrading seed passwords:', err.message);
  }
}

const mapUserRow = (row, isFollowing = false) => ({
  id: row.id,
  username: row.username,
  displayName: row.display_name,
  bio: row.bio || '',
  avatarUrl: row.avatar_url || null,
  preferredCategories: Array.isArray(row.preferred_categories) ? row.preferred_categories : [],
  followersCount: parseInt(row.followers_count, 10) || 0,
  followingCount: parseInt(row.following_count, 10) || 0,
  isFollowing: Boolean(isFollowing),
});

// Health check
app.get(['/health', '/api/users/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'user-service' });
  } catch (err) {
    res.status(503).json({ status: 'degraded', service: 'user-service', error: err.message });
  }
});

// 1. POST /api/users/register
app.post('/api/users/register', async (req, res) => {
  try {
    const username = (req.body.username || '').trim().replace(/^@/, '').toLowerCase();
    const displayName = (req.body.displayName || '').trim();
    const password = req.body.password || '';
    const bio = (req.body.bio || '').trim();
    const preferredCategories = Array.isArray(req.body.preferredCategories)
      ? req.body.preferredCategories
      : ['Prato Principal', 'Massas'];

    if (!username || !displayName || password.length < 4) {
      return res.status(400).json({
        error: 'Username, nome e password (mínimo 4 caracteres) são obrigatórios.',
      });
    }

    const existing = await pool.query('SELECT id FROM users WHERE LOWER(username) = LOWER($1)', [username]);
    if (existing.rows.length > 0) {
      return res.status(409).json({ error: 'Este @username já está registado.' });
    }

    const id = `user_${Date.now()}`;
    const passwordHash = hashPassword(password);
    const createdAt = Date.now();

    const { rows } = await pool.query(
      `INSERT INTO users (id, username, display_name, password_hash, bio, preferred_categories, followers_count, following_count, created_at)
       VALUES ($1, $2, $3, $4, $5, $6::jsonb, 0, 0, $7)
       RETURNING *`,
      [id, username, displayName, passwordHash, bio, JSON.stringify(preferredCategories), createdAt]
    );

    res.status(201).json({
      token: generateSessionToken(id),
      user: mapUserRow(rows[0], false),
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 2. POST /api/users/login
app.post('/api/users/login', async (req, res) => {
  try {
    const username = (req.body.username || '').trim().replace(/^@/, '');
    const password = req.body.password || '';

    if (!username || !password) {
      return res.status(400).json({ error: 'Username e password são obrigatórios.' });
    }

    const { rows } = await pool.query(
      'SELECT * FROM users WHERE LOWER(username) = LOWER($1)',
      [username]
    );
    if (rows.length === 0) {
      return res.status(401).json({ error: 'Credenciais inválidas.' });
    }

    const userRow = rows[0];
    if (!verifyPassword(password, userRow.password_hash)) {
      return res.status(401).json({ error: 'Credenciais inválidas.' });
    }

    res.json({
      token: generateSessionToken(userRow.id),
      user: mapUserRow(userRow, false),
    });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 3. GET /api/users?q=...&requesterId=... (Pesquisa de utilizadores registados)
app.get('/api/users', async (req, res) => {
  try {
    const q = (req.query.q || '').trim();
    const requesterId = (req.query.requesterId || '').trim();

    let rows;
    if (q) {
      const pattern = `%${q}%`;
      const result = await pool.query(
        `SELECT * FROM users
         WHERE username ILIKE $1 OR display_name ILIKE $1
         ORDER BY followers_count DESC, display_name ASC`,
        [pattern]
      );
      rows = result.rows;
    } else {
      const result = await pool.query(
        'SELECT * FROM users ORDER BY followers_count DESC, display_name ASC'
      );
      rows = result.rows;
    }

    let followedIds = new Set();
    if (requesterId) {
      const fRes = await pool.query(
        'SELECT followed_id FROM user_follows WHERE follower_id = $1',
        [requesterId]
      );
      followedIds = new Set(fRes.rows.map((r) => r.followed_id));
    }

    res.json(rows.map((r) => mapUserRow(r, followedIds.has(r.id))));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 4. GET /api/users/:id?requesterId=...
app.get('/api/users/:id', async (req, res) => {
  try {
    const userId = req.params.id;
    const requesterId = (req.query.requesterId || '').trim();

    const { rows } = await pool.query('SELECT * FROM users WHERE id = $1', [userId]);
    if (rows.length === 0) return res.status(404).json({ error: 'User not found' });

    let isFollowing = false;
    if (requesterId && requesterId !== userId) {
      const fRes = await pool.query(
        'SELECT 1 FROM user_follows WHERE follower_id = $1 AND followed_id = $2',
        [requesterId, userId]
      );
      isFollowing = fRes.rows.length > 0;
    }

    res.json(mapUserRow(rows[0], isFollowing));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 5. PUT /api/users/:id (Editar perfil e interesses)
app.put('/api/users/:id', async (req, res) => {
  try {
    const userId = req.params.id;
    const existingRes = await pool.query('SELECT * FROM users WHERE id = $1', [userId]);
    if (existingRes.rows.length === 0) {
      return res.status(404).json({ error: 'User not found' });
    }
    const current = existingRes.rows[0];

    const displayName = req.body.displayName !== undefined
      ? String(req.body.displayName).trim()
      : current.display_name;
    const username = req.body.username !== undefined
      ? String(req.body.username).trim().replace(/^@/, '').toLowerCase()
      : current.username;
    const bio = req.body.bio !== undefined ? String(req.body.bio).trim() : current.bio;
    const avatarUrl = req.body.avatarUrl !== undefined
      ? (req.body.avatarUrl ? String(req.body.avatarUrl).trim() : null)
      : current.avatar_url;
    const preferredCategories = Array.isArray(req.body.preferredCategories)
      ? req.body.preferredCategories
      : current.preferred_categories;

    if (!displayName || !username) {
      return res.status(400).json({ error: 'Nome e username não podem ficar vazios.' });
    }

    if (username.toLowerCase() !== current.username.toLowerCase()) {
      const dup = await pool.query(
        'SELECT id FROM users WHERE LOWER(username) = LOWER($1) AND id <> $2',
        [username, userId]
      );
      if (dup.rows.length > 0) {
        return res.status(409).json({ error: 'Este @username já está em uso.' });
      }
    }

    const { rows } = await pool.query(
      `UPDATE users
       SET display_name = $1, username = $2, bio = $3, avatar_url = $4, preferred_categories = $5::jsonb
       WHERE id = $6
       RETURNING *`,
      [displayName, username, bio, avatarUrl, JSON.stringify(preferredCategories || []), userId]
    );

    res.json(mapUserRow(rows[0], false));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 6. GET /api/users/:id/friends (APENAS amigos mútuos: :id segue o utilizador E o utilizador segue :id)
app.get('/api/users/:id/friends', async (req, res) => {
  try {
    const query = `
      SELECT u.* FROM users u
      INNER JOIN user_follows uf_out ON u.id = uf_out.followed_id AND uf_out.follower_id = $1
      INNER JOIN user_follows uf_in  ON u.id = uf_in.follower_id  AND uf_in.followed_id = $1
      ORDER BY uf_out.created_at DESC
    `;
    const { rows } = await pool.query(query, [req.params.id]);
    res.json(rows.map((r) => mapUserRow(r, true)));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 6b. GET /api/users/:id/following (Todos os utilizadores que :id segue, mesmo unilateralmente)
app.get('/api/users/:id/following', async (req, res) => {
  try {
    const query = `
      SELECT u.* FROM users u
      INNER JOIN user_follows uf ON u.id = uf.followed_id
      WHERE uf.follower_id = $1
      ORDER BY uf.created_at DESC
    `;
    const { rows } = await pool.query(query, [req.params.id]);
    res.json(rows.map((r) => mapUserRow(r, true)));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 7. POST /api/users/:id/follow (Seguir outro utilizador)
app.post('/api/users/:id/follow', async (req, res) => {
  try {
    const followerId = req.params.id;
    const targetUserId = (req.body.targetUserId || '').trim();

    if (!targetUserId || followerId === targetUserId) {
      return res.status(400).json({ error: 'targetUserId inválido.' });
    }

    const insertRes = await pool.query(
      `INSERT INTO user_follows (follower_id, followed_id, created_at)
       VALUES ($1, $2, $3)
       ON CONFLICT (follower_id, followed_id) DO NOTHING
       RETURNING *`,
      [followerId, targetUserId, Date.now()]
    );

    if (insertRes.rows.length > 0) {
      await pool.query(
        'UPDATE users SET following_count = (SELECT COUNT(*) FROM user_follows WHERE follower_id = $1) WHERE id = $1',
        [followerId]
      );
      await pool.query(
        'UPDATE users SET followers_count = (SELECT COUNT(*) FROM user_follows WHERE followed_id = $1) WHERE id = $1',
        [targetUserId]
      );
    }

    const targetRes = await pool.query('SELECT * FROM users WHERE id = $1', [targetUserId]);
    if (targetRes.rows.length === 0) {
      return res.status(404).json({ error: 'Target user not found' });
    }

    res.json(mapUserRow(targetRes.rows[0], true));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 8. DELETE /api/users/:id/follow/:targetUserId (Deixar de seguir)
app.delete('/api/users/:id/follow/:targetUserId', async (req, res) => {
  try {
    const followerId = req.params.id;
    const targetUserId = req.params.targetUserId;

    await pool.query(
      'DELETE FROM user_follows WHERE follower_id = $1 AND followed_id = $2',
      [followerId, targetUserId]
    );

    await pool.query(
      'UPDATE users SET following_count = (SELECT COUNT(*) FROM user_follows WHERE follower_id = $1) WHERE id = $1',
      [followerId]
    );
    await pool.query(
      'UPDATE users SET followers_count = (SELECT COUNT(*) FROM user_follows WHERE followed_id = $1) WHERE id = $1',
      [targetUserId]
    );

    const targetRes = await pool.query('SELECT * FROM users WHERE id = $1', [targetUserId]);
    if (targetRes.rows.length === 0) {
      return res.json({ unfollowed: true, targetUserId });
    }
    res.json(mapUserRow(targetRes.rows[0], false));
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.listen(8080, async () => {
  await upgradeSeedPasswords();
  console.log('User Service a correr no porto 8080');
});
