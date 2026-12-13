const express = require('express');
const cors = require('cors');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const multer = require('multer');
const { Pool } = require('pg');

const app = express();
app.disable('x-powered-by');
app.use(cors());
app.use(express.json({ limit: '128kb' }));

const UPLOAD_DIR = process.env.UPLOAD_DIR || '/app/uploads';
const JWT_SECRET = process.env.JWT_SECRET || 'cooktok_jwt_hmac_sha256_secret_key_2026';
fs.mkdirSync(UPLOAD_DIR, { recursive: true });

const pool = new Pool({
  host: process.env.DB_HOST || 'media-db',
  user: process.env.DB_USER || 'media_admin',
  password: process.env.DB_PASSWORD || 'media_secret',
  database: process.env.DB_NAME || 'cooktok_media_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

// Whitelist explícita de MIME types seguros (exclui image/svg+xml, text/html e binários genéricos)
const ALLOWED_MIME_TO_EXT = {
  'image/jpeg': '.jpg',
  'image/jpg': '.jpg',
  'image/png': '.png',
  'image/webp': '.webp',
  'video/mp4': '.mp4',
  'video/x-m4v': '.mp4',
  'video/3gpp': '.3gp',
  'video/3gp': '.3gp',
  'video/quicktime': '.mov',
  'video/webm': '.webm',
};

function normalizeMimeType(rawMime) {
  return String(rawMime || '').split(';')[0].trim().toLowerCase();
}

function fromBase64Url(str) {
  const normalized = str.replace(/-/g, '+').replace(/_/g, '/');
  const padded = normalized + '='.repeat((4 - (normalized.length % 4)) % 4);
  return Buffer.from(padded, 'base64');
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
    return res.status(401).json({ error: 'Autenticação obrigatória para upload ou gestão de media.' });
  }
  const decoded = verifyJwt(authHeader.slice(7).trim());
  if (!decoded) {
    return res.status(401).json({ error: 'Sessão inválida ou expirada. Inicia sessão novamente.' });
  }
  req.auth = decoded;
  next();
}

// Verificação de assinatura binária (magic bytes) para prevenir ficheiros maliciosos disfarçados
function hasValidMediaSignature(filePath, mimeType) {
  try {
    const fd = fs.openSync(filePath, 'r');
    const header = Buffer.alloc(16);
    const bytesRead = fs.readSync(fd, header, 0, 16, 0);
    fs.closeSync(fd);
    if (bytesRead < 4) return false;

    if (mimeType === 'image/jpeg' || mimeType === 'image/jpg') {
      return header[0] === 0xff && header[1] === 0xd8 && header[2] === 0xff;
    }
    if (mimeType === 'image/png') {
      return (
        header[0] === 0x89 &&
        header[1] === 0x50 &&
        header[2] === 0x4e &&
        header[3] === 0x47
      );
    }
    if (mimeType === 'image/webp') {
      return (
        header.slice(0, 4).toString('ascii') === 'RIFF' &&
        header.slice(8, 12).toString('ascii') === 'WEBP'
      );
    }
    if (
      mimeType === 'video/mp4' ||
      mimeType === 'video/x-m4v' ||
      mimeType === 'video/3gpp' ||
      mimeType === 'video/3gp' ||
      mimeType === 'video/quicktime'
    ) {
      const boxType = header.slice(4, 8).toString('ascii');
      return ['ftyp', 'moov', 'mdat', 'wide', 'free'].includes(boxType);
    }
    if (mimeType === 'video/webm') {
      return header[0] === 0x1a && header[1] === 0x45 && header[2] === 0xdf && header[3] === 0xa3;
    }
    return false;
  } catch (_err) {
    return false;
  }
}

function handleServerError(res, context, err) {
  console.error(`[media-service] ${context}:`, err.message);
  return res.status(500).json({ error: 'Erro interno no serviço de multimédia.' });
}

const storage = multer.diskStorage({
  destination: (_req, _file, cb) => cb(null, UPLOAD_DIR),
  filename: (_req, file, cb) => {
    const safeExt = ALLOWED_MIME_TO_EXT[normalizeMimeType(file.mimetype)] || '.bin';
    const id = `med_${Date.now()}_${crypto.randomBytes(6).toString('hex')}`;
    cb(null, `${id}${safeExt}`);
  },
});

const upload = multer({
  storage,
  limits: { fileSize: 50 * 1024 * 1024 }, // 50 MB
  fileFilter: (_req, file, cb) => {
    const normalizedMime = normalizeMimeType(file.mimetype);
    if (Object.prototype.hasOwnProperty.call(ALLOWED_MIME_TO_EXT, normalizedMime)) {
      cb(null, true);
    } else {
      cb(new Error('Formato não suportado. Usa JPEG, PNG, WebP ou vídeo MP4/WebM/MOV.'));
    }
  },
});

// Health check
app.get(['/health', '/api/media/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'media-service' });
  } catch (err) {
    console.error('[media-service] healthcheck degraded:', err.message);
    res.status(503).json({ status: 'degraded', service: 'media-service' });
  }
});

// 1. POST /api/media/upload (PROTEGIDO JWT + whitelist MIME + validação magic bytes)
app.post('/api/media/upload', requireAuth, (req, res) => {
  upload.single('file')(req, res, async (uploadErr) => {
    if (uploadErr) {
      return res.status(400).json({ error: uploadErr.message });
    }
    if (!req.file) {
      return res.status(400).json({ error: 'Ficheiro (campo "file") é obrigatório.' });
    }

    const mimeType = normalizeMimeType(req.file.mimetype);
    if (!hasValidMediaSignature(req.file.path, mimeType)) {
      try {
        fs.unlinkSync(req.file.path);
      } catch (_e) {
        // ignore cleanup failure
      }
      return res.status(400).json({
        error: 'O conteúdo binário do ficheiro não corresponde a uma imagem ou vídeo válido.',
      });
    }

    try {
      const id = path.parse(req.file.filename).name;
      const ownerId = req.auth.sub;
      const sizeBytes = req.file.size;
      const storagePath = req.file.path;
      const createdAt = Date.now();

      await pool.query(
        `INSERT INTO media_files (id, owner_id, original_name, mime_type, size_bytes, storage_path, created_at)
         VALUES ($1, $2, $3, $4, $5, $6, $7)`,
        [id, ownerId, path.basename(req.file.originalname || req.file.filename).slice(0, 120), mimeType, sizeBytes, storagePath, createdAt]
      );

      res.status(201).json({
        id,
        url: `/api/media/files/${id}`,
        mimeType,
        sizeBytes,
        createdAt,
      });
    } catch (err) {
      return handleServerError(res, 'upload', err);
    }
  });
});

// 2. GET /api/media/files/:id (Serve imagem ou vídeo com nosniff + CSP + HTTP Range 206)
app.get('/api/media/files/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('SELECT * FROM media_files WHERE id = $1', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Ficheiro não encontrado.' });

    const media = rows[0];
    const resolvedPath = path.resolve(media.storage_path);
    const resolvedUploadRoot = path.resolve(UPLOAD_DIR);
    if (!resolvedPath.startsWith(resolvedUploadRoot) || !fs.existsSync(resolvedPath)) {
      return res.status(404).json({ error: 'Ficheiro indisponível no volume.' });
    }

    const stat = fs.statSync(resolvedPath);
    const fileSize = stat.size;
    const range = req.headers.range;
    const safeMime = ALLOWED_MIME_TO_EXT[media.mime_type] ? media.mime_type : 'application/octet-stream';

    res.setHeader('Accept-Ranges', 'bytes');
    res.setHeader('Cache-Control', 'public, max-age=86400');
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Content-Security-Policy', "default-src 'none'");

    if (range) {
      const parts = range.replace(/bytes=/, '').split('-');
      const start = parseInt(parts[0], 10);
      const parsedEnd = parts[1] ? parseInt(parts[1], 10) : fileSize - 1;
      const end = Number.isNaN(parsedEnd) ? fileSize - 1 : Math.min(parsedEnd, fileSize - 1);

      if (Number.isNaN(start) || start < 0 || start >= fileSize || start > end) {
        res.status(416).setHeader('Content-Range', `bytes */${fileSize}`);
        return res.end();
      }

      const chunkSize = end - start + 1;
      res.writeHead(206, {
        'Content-Range': `bytes ${start}-${end}/${fileSize}`,
        'Content-Length': chunkSize,
        'Content-Type': safeMime,
      });
      fs.createReadStream(resolvedPath, { start, end }).pipe(res);
    } else {
      res.writeHead(200, {
        'Content-Length': fileSize,
        'Content-Type': safeMime,
      });
      fs.createReadStream(resolvedPath).pipe(res);
    }
  } catch (err) {
    return handleServerError(res, 'serveFile', err);
  }
});

// 3. GET /api/media/:id
app.get('/api/media/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('SELECT * FROM media_files WHERE id = $1', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Media não encontrada.' });
    const m = rows[0];
    res.json({
      id: m.id,
      ownerId: m.owner_id,
      originalName: m.original_name,
      mimeType: m.mime_type,
      sizeBytes: parseInt(m.size_bytes, 10),
      url: `/api/media/files/${m.id}`,
      createdAt: parseInt(m.created_at, 10),
    });
  } catch (err) {
    return handleServerError(res, 'getMetadata', err);
  }
});

// 4. DELETE /api/media/:id (PROTEGIDO JWT + verificação de dono contra IDOR)
app.delete('/api/media/:id', requireAuth, async (req, res) => {
  try {
    const checkRes = await pool.query('SELECT owner_id, storage_path FROM media_files WHERE id = $1', [req.params.id]);
    if (checkRes.rows.length === 0) return res.status(404).json({ error: 'Media não encontrada.' });

    const media = checkRes.rows[0];
    if (media.owner_id && media.owner_id !== req.auth.sub) {
      return res.status(403).json({ error: 'Não tens permissão para apagar ficheiros de outro utilizador.' });
    }

    await pool.query('DELETE FROM media_files WHERE id = $1', [req.params.id]);
    const resolvedPath = path.resolve(media.storage_path || '');
    if (resolvedPath.startsWith(path.resolve(UPLOAD_DIR)) && fs.existsSync(resolvedPath)) {
      fs.unlinkSync(resolvedPath);
    }
    res.json({ deleted: true, id: req.params.id });
  } catch (err) {
    return handleServerError(res, 'deleteMedia', err);
  }
});

app.listen(8080, () => {
  console.log('Media Service (JWT + Magic Bytes + nosniff secured) a correr no porto 8080');
});
