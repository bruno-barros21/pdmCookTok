-- ==========================================
-- MEDIA-SERVICE: BASE DE DADOS ISOLADA
-- ==========================================

CREATE TABLE IF NOT EXISTS media_files (
    id VARCHAR(64) PRIMARY KEY,
    owner_id VARCHAR(50),
    original_name VARCHAR(255),
    mime_type VARCHAR(100) NOT NULL,
    size_bytes BIGINT NOT NULL,
    storage_path TEXT NOT NULL,
    created_at BIGINT NOT NULL
);
