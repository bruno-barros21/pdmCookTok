const express = require('express');
const cors = require('cors');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const multer = require('multer');
const { Pool } = require('pg');

const app = express();
app.use(cors());
app.use(express.json());

const UPLOAD_DIR = process.env.UPLOAD_DIR || '/app/uploads';
fs.mkdirSync(UPLOAD_DIR, { recursive: true });

const pool = new Pool({
  host: process.env.DB_HOST || 'media-db',
  user: process.env.DB_USER || 'media_admin',
  password: process.env.DB_PASSWORD || 'media_secret',
  database: process.env.DB_NAME || 'cooktok_media_db',
  port: parseInt(process.env.DB_PORT || '5432', 10),
});

const storage = multer.diskStorage({
  destination: (_req, _file, cb) => cb(null, UPLOAD_DIR),
  filename: (_req, file, cb) => {
    const ext = path.extname(file.originalname || '').toLowerCase() || '.bin';
    const safeExt = ext.replace(/[^a-z0-9.]/g, '').slice(0, 10) || '.bin';
    const id = `med_${Date.now()}_${crypto.randomBytes(6).toString('hex')}`;
    cb(null, `${id}${safeExt}`);
  },
});

const upload = multer({
  storage,
  limits: { fileSize: 50 * 1024 * 1024 }, // 50 MB
  fileFilter: (_req, file, cb) => {
    const allowed =
      file.mimetype.startsWith('image/') ||
      file.mimetype.startsWith('video/') ||
      file.mimetype === 'application/octet-stream';
    if (allowed) cb(null, true);
    else cb(new Error('Apenas ficheiros de imagem ou vídeo são suportados.'));
  },
});

// Health check
app.get(['/health', '/api/media/health'], async (_req, res) => {
  try {
    await pool.query('SELECT 1');
    res.json({ status: 'ok', service: 'media-service' });
  } catch (err) {
    res.status(503).json({ status: 'degraded', service: 'media-service', error: err.message });
  }
});

// 1. POST /api/media/upload (Multipart upload de foto ou vídeo curto)
app.post('/api/media/upload', (req, res) => {
  upload.single('file')(req, res, async (uploadErr) => {
    if (uploadErr) {
      return res.status(400).json({ error: uploadErr.message });
    }
    if (!req.file) {
      return res.status(400).json({ error: 'Ficheiro (campo "file") é obrigatório.' });
    }

    try {
      const id = path.parse(req.file.filename).name;
      const ownerId = (req.body.ownerId || '').trim() || null;
      const mimeType = req.file.mimetype || 'application/octet-stream';
      const sizeBytes = req.file.size;
      const storagePath = req.file.path;
      const createdAt = Date.now();

      await pool.query(
        `INSERT INTO media_files (id, owner_id, original_name, mime_type, size_bytes, storage_path, created_at)
         VALUES ($1, $2, $3, $4, $5, $6, $7)`,
        [id, ownerId, req.file.originalname || req.file.filename, mimeType, sizeBytes, storagePath, createdAt]
      );

      res.status(201).json({
        id,
        url: `/api/media/files/${id}`,
        mimeType,
        sizeBytes,
        createdAt,
      });
    } catch (err) {
      res.status(500).json({ error: err.message });
    }
  });
});

// 2. GET /api/media/files/:id (Serve imagem ou vídeo com suporte a HTTP Range 206 para ExoPlayer)
app.get('/api/media/files/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('SELECT * FROM media_files WHERE id = $1', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Media not found' });

    const media = rows[0];
    if (!fs.existsSync(media.storage_path)) {
      return res.status(404).json({ error: 'File missing on storage volume' });
    }

    const stat = fs.statSync(media.storage_path);
    const fileSize = stat.size;
    const range = req.headers.range;

    res.setHeader('Accept-Ranges', 'bytes');
    res.setHeader('Cache-Control', 'public, max-age=86400');

    if (range) {
      const parts = range.replace(/bytes=/, '').split('-');
      const start = parseInt(parts[0], 10);
      const end = parts[1] ? parseInt(parts[1], 10) : fileSize - 1;

      if (Number.isNaN(start) || start >= fileSize || end >= fileSize || start > end) {
        res.status(416).setHeader('Content-Range', `bytes */${fileSize}`);
        return res.end();
      }

      const chunkSize = end - start + 1;
      res.writeHead(206, {
        'Content-Range': `bytes ${start}-${end}/${fileSize}`,
        'Content-Length': chunkSize,
        'Content-Type': media.mime_type,
      });
      fs.createReadStream(media.storage_path, { start, end }).pipe(res);
    } else {
      res.writeHead(200, {
        'Content-Length': fileSize,
        'Content-Type': media.mime_type,
      });
      fs.createReadStream(media.storage_path).pipe(res);
    }
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

// 3. GET /api/media/:id (Metadados do ficheiro)
app.get('/api/media/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('SELECT * FROM media_files WHERE id = $1', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Media not found' });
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
    res.status(500).json({ error: err.message });
  }
});

// 4. DELETE /api/media/:id
app.delete('/api/media/:id', async (req, res) => {
  try {
    const { rows } = await pool.query('DELETE FROM media_files WHERE id = $1 RETURNING *', [req.params.id]);
    if (rows.length === 0) return res.status(404).json({ error: 'Media not found' });
    const storagePath = rows[0].storage_path;
    if (storagePath && fs.existsSync(storagePath)) {
      fs.unlinkSync(storagePath);
    }
    res.json({ deleted: true, id: req.params.id });
  } catch (err) {
    res.status(500).json({ error: err.message });
  }
});

app.listen(8080, () => {
  console.log('Media Service a correr no porto 8080');
});
