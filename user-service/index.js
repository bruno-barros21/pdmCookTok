const express = require('express');
const cors = require('cors');
const crypto = require('crypto');
const { Pool } = require('pg');

const app = express();
app.disable('x-powered-by');
app.use(cors());
app.use(express.json({ limit: '256kb' }));

const JWT_SECRET = process.env.JWT_SECRET || 'cooktok_jwt_hmac_sha256_secret_key_2026';

const pool = new Pool({
  host: process.env.DB_HOST || 'users-db',
  user: process.env.DB_USER || 'user_admin',
  password: process.env.DB_PASSWORD || 'user_secret',
  database: process.env.DB_NAME || 'cooktok_users_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

// ==========================================
// SEGURANÇA: PASSWORD SCRYPT + JWT HS256 + RATE LIMITING
// ==========================================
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

function toBase64Url(input) {
  return Buffer.from(input)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

function fromBase64Url(str) {
  const normalized = str.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  return Buffer.from(padded, 'base64');
}

function signJwt(payload, expiresInSeconds = 7 * 24 * 3600) {
  const nowSec = Math.floor(Date.now() / 1000);
  const headerB64 = toBase64Url(JSON.stringify({ alg: 'HS256', typ: 'JWT' }));
  const payloadB64 = toBase64Url(
    JSON.stringify({ ...payload, iat: nowSec, exp: nowSec + expiresInSeconds })
  );
  const signingInput = `${headerB64}.${payloadB64}`;
  const sig = crypto
    .createHmac('sha256', JWT_SECRET)
    .update(signingInput)
    .digest('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
  return `${signingInput}.${sig}`;
}

function verifyJwt(token) {
  if (!token || typeof token !== 'string') return null;
  const parts = token.split('.');
  if (parts.length !== 3) return null;
  const [headerB64, payloadB64, sigB64] = parts;
  const signingInput = `${headerB64}.${payloadB64}`;
  const expectedSig = crypto
    .createHmac('sha256', JWT_SECRET)
    .update(signingInput)
    .digest('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
  const actualBuf = Buffer.from(sigB64);
  const expectedBuf = Buffer.from(expectedSig);
  if (actualBuf.length !== expectedBuf.length || !crypto.timingSafeEqual(actualBuf, expectedBuf)) {
    return null;
  }
  try {
    const payload = JSON.parse(fromBase64Url(payloadB64).toString('utf8'));
    if (!payload || !payload.sub) return null;
    if (payload.exp && Math.floor(Date.now() / 1000) > payload.exp) return null;
    return payload;
  } catch (_err) {
    return null;
  }
}

function requireAuth(req, res, next) {
  const authHeader = req.headers.authorization || '';
  if (!authHeader.startsWith('Bearer ')) {
    return res.status(401).json({ error: 'Autenticação obrigatória (token Bearer em falta).' });
  }
  const token = authHeader.slice(7).trim();
  const decoded = verifyJwt(token);
  if (!decoded) {
    return res.status(401).json({ error: 'Sessão inválida ou expirada. Inicia sessão novamente.' });
  }
  req.auth = decoded;
  next();
}

// Rate limiter em memória contra tentativas de força bruta no login (máx. 10 falhas / 5 min)
const loginAttempts = new Map();
const LOGIN_WINDOW_MS = 5 * 60 * 1000;
const MAX_FAILED_ATTEMPTS = 10;

function checkLoginRateLimit(key) {
  const now = Date.now();
  const entry = loginAttempts.get(key);
  if (!entry) return { blocked: false };
  if (now - entry.firstAt > LOGIN_WINDOW_MS) {
    loginAttempts.delete(key);
    return { blocked: false };
  }
  return { blocked: entry.count >= MAX_FAILED_ATTEMPTS };
}

function recordFailedLogin(key) {
  const now = Date.now();
  const entry = loginAttempts.get(key);
  if (!entry || now - entry.firstAt > LOGIN_WINDOW_MS) {
    loginAttempts.set(key, { count: 1, firstAt: now });
  } else {
    entry.count += 1;
  }
}

function clearFailedLogin(key) {
  loginAttempts.delete(key);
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

function handleServerError(res, context, err) {
  console.error(`[user-service] ${context}:`, err.message);
  return res.status(500).json({ error: 'Erro interno no serviço de utilizadores.' });
}

// Health check
app.get(['/health', '/api/users/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'user-service' });
  } catch (err) {
    console.error('[user-service] healthcheck degraded:', err.message);
    res.status(503).json({ status: 'degraded', service: 'user-service' });
  }
});

// 1. POST /api/users/register
app.post('/api/users/register', async (req, res) => {
  try {
    const username = (req.body.username || '').trim().replace(/^@/, '').toLowerCase();
    const displayName = (req.body.displayName || '').trim();
    const password = String(req.body.password || '');
    const bio = (req.body.bio || '').trim().slice(0, 500);
    const preferredCategories = Array.isArray(req.body.preferredCategories)
      ? req.body.preferredCategories.slice(0, 12)
      : ['Prato Principal', 'Massas'];

    if (!username || !displayName || password.length < 6) {
      return res.status(400).json({
        error: 'Username, nome e password (mínimo 6 caracteres) são obrigatórios.',
      });
    }

    if (!/^[a-z0-9_.-]{2,32}$/.test(username)) {
      return res.status(400).json({
        error: 'O @username deve ter 2 a 32 caracteres (letras, números, _, . ou -).',
      });
    }

    const existing = await pool.query('SELECT id FROM users WHERE LOWER(username) = LOWER($1)', [username]);
    if (existing.rows.length > 0) {
      return res.status(409).json({ error: 'Este @username já está registado.' });
    }

    const id = `user_${Date.now()}_${crypto.randomBytes(3).toString('hex')}`;
    const passwordHash = hashPassword(password);
    const createdAt = Date.now();

    const { rows } = await pool.query(
      `INSERT INTO users (id, username, display_name, password_hash, bio, preferred_categories, followers_count, following_count, created_at)
       VALUES ($1, $2, $3, $4, $5, $6::jsonb, 0, 0, $7)
       RETURNING *`,
      [id, username, displayName.slice(0, 80), passwordHash, bio, JSON.stringify(preferredCategories), createdAt]
    );

    res.status(201).json({
      token: signJwt({ sub: id, username }),
      user: mapUserRow(rows[0], false),
    });
  } catch (err) {
    return handleServerError(res, 'register', err);
  }
});

// 2. POST /api/users/login
app.post('/api/users/login', async (req, res) => {
  try {
    const username = (req.body.username || '').trim().replace(/^@/, '').toLowerCase();
    const password = String(req.body.password || '');

    if (!username || !password) {
      return res.status(400).json({ error: 'Username e password são obrigatórios.' });
    }

    const clientIp = (req.headers['x-real-ip'] || req.ip || 'unknown').toString();
    const rateKey = `${clientIp}:${username}`;
    if (checkLoginRateLimit(rateKey).blocked) {
      return res.status(429).json({
        error: 'Demasiadas tentativas falhadas. Aguarda alguns minutos antes de tentar novamente.',
      });
    }

    const { rows } = await pool.query(
      'SELECT * FROM users WHERE LOWER(username) = LOWER($1)',
      [username]
    );
    if (rows.length === 0) {
      recordFailedLogin(rateKey);
      return res.status(401).json({ error: 'Credenciais inválidas.' });
    }

    const userRow = rows[0];
    if (!verifyPassword(password, userRow.password_hash)) {
      recordFailedLogin(rateKey);
      return res.status(401).json({ error: 'Credenciais inválidas.' });
    }

    clearFailedLogin(rateKey);
    res.json({
      token: signJwt({ sub: userRow.id, username: userRow.username }),
      user: mapUserRow(userRow, false),
    });
  } catch (err) {
    return handleServerError(res, 'login', err);
  }
});

// 3. GET /api/users?q=...&requesterId=... (Pesquisa de utilizadores por nome ou @username)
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
         ORDER BY followers_count DESC, display_name ASC
         LIMIT 50`,
        [pattern]
      );
      rows = result.rows;
    } else {
      const result = await pool.query(
        'SELECT * FROM users ORDER BY followers_count DESC, display_name ASC LIMIT 50'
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
    return handleServerError(res, 'searchUsers', err);
  }
});

// 4. GET /api/users/:id?requesterId=...
app.get('/api/users/:id', async (req, res) => {
  try {
    const userId = req.params.id;
    const requesterId = (req.query.requesterId || '').trim();

    const { rows } = await pool.query('SELECT * FROM users WHERE id = $1', [userId]);
    if (rows.length === 0) return res.status(404).json({ error: 'Utilizador não encontrado.' });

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
    return handleServerError(res, 'getUser', err);
  }
});

// 5. PUT /api/users/:id (PROTEGIDO JWT + verificação de titularidade contra IDOR)
app.put('/api/users/:id', requireAuth, async (req, res) => {
  try {
    const userId = req.params.id;
    if (req.auth.sub !== userId) {
      return res.status(403).json({ error: 'Não tens permissão para editar o perfil de outro utilizador.' });
    }

    const existingRes = await pool.query('SELECT * FROM users WHERE id = $1', [userId]);
    if (existingRes.rows.length === 0) {
      return res.status(404).json({ error: 'Utilizador não encontrado.' });
    }
    const current = existingRes.rows[0];

    const displayName = req.body.displayName !== undefined
      ? String(req.body.displayName).trim().slice(0, 80)
      : current.display_name;
    const username = req.body.username !== undefined
      ? String(req.body.username).trim().replace(/^@/, '').toLowerCase()
      : current.username;
    const bio = req.body.bio !== undefined ? String(req.body.bio).trim().slice(0, 500) : current.bio;
    const avatarUrl = req.body.avatarUrl !== undefined
      ? (req.body.avatarUrl ? String(req.body.avatarUrl).trim() : null)
      : current.avatar_url;
    const preferredCategories = Array.isArray(req.body.preferredCategories)
      ? req.body.preferredCategories.slice(0, 12)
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
    return handleServerError(res, 'updateUser', err);
  }
});

// 6. GET /api/users/:id/friends (APENAS amigos mútuos)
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
    return handleServerError(res, 'getFriends', err);
  }
});

// 6b. GET /api/users/:id/following (Todos os utilizadores seguidos)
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
    return handleServerError(res, 'getFollowing', err);
  }
});

// 7. POST /api/users/:id/follow (PROTEGIDO JWT)
app.post('/api/users/:id/follow', requireAuth, async (req, res) => {
  try {
    const followerId = req.params.id;
    if (req.auth.sub !== followerId) {
      return res.status(403).json({ error: 'Operação não autorizada para outro utilizador.' });
    }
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
      return res.status(404).json({ error: 'Utilizador de destino não encontrado.' });
    }

    res.json(mapUserRow(targetRes.rows[0], true));
  } catch (err) {
    return handleServerError(res, 'followUser', err);
  }
});

// 8. DELETE /api/users/:id/follow/:targetUserId (PROTEGIDO JWT)
app.delete('/api/users/:id/follow/:targetUserId', requireAuth, async (req, res) => {
  try {
    const followerId = req.params.id;
    if (req.auth.sub !== followerId) {
      return res.status(403).json({ error: 'Operação não autorizada para outro utilizador.' });
    }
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
    return handleServerError(res, 'unfollowUser', err);
  }
});

app.listen(8080, async () => {
  await upgradeSeedPasswords();
  console.log('User Service (JWT secured) a correr no porto 8080');
});
