-- ==========================================
-- USER-SERVICE: BASE DE DADOS ISOLADA
-- ==========================================

CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(50) PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    display_name VARCHAR(150) NOT NULL,
    password_hash TEXT NOT NULL,
    bio TEXT DEFAULT '',
    avatar_url TEXT,
    preferred_categories JSONB DEFAULT '[]'::jsonb,
    followers_count INT DEFAULT 0,
    following_count INT DEFAULT 0,
    created_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS user_follows (
    follower_id VARCHAR(50) REFERENCES users(id) ON DELETE CASCADE,
    followed_id VARCHAR(50) REFERENCES users(id) ON DELETE CASCADE,
    created_at BIGINT NOT NULL,
    PRIMARY KEY (follower_id, followed_id)
);

-- Seed data inicial (password padrão: 123456 — convertida para scrypt hash no arranque do serviço)
INSERT INTO users (id, username, display_name, password_hash, bio, avatar_url, preferred_categories, followers_count, following_count, created_at)
VALUES
    ('user_1', 'chef_bruno', 'Chef Bruno', 'INIT_123456', 'Apaixonado por cozinha portuguesa, receitas rápidas e experiências gastronómicas no CookTok.', NULL, '["Massas","Tradicional"]'::jsonb, 1, 2, 1731540000000),
    ('user_2', 'maria_cook', 'Maria Silva', 'INIT_123456', 'Especialista em massas frescas, lasanhas e cozinha mediterrânica.', NULL, '["Massas","Sobremesas"]'::jsonb, 1, 1, 1731540100000),
    ('user_3', 'chef_tiago', 'Tiago Mendes', 'INIT_123456', 'Grelhados, petiscos tradicionais e pratos rápidos do dia a dia.', NULL, '["Tradicional","Prato Principal"]'::jsonb, 1, 0, 1731540200000),
    ('user_4', 'ines_pastelaria', 'Inês Costa', 'INIT_123456', 'Doces conventuais, sobremesas fáceis e bolos caseiros.', NULL, '["Sobremesas","Rápidas & Snacks"]'::jsonb, 0, 0, 1731540300000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO user_follows (follower_id, followed_id, created_at)
VALUES
    ('user_1', 'user_2', 1731540500000),
    ('user_1', 'user_3', 1731540600000),
    ('user_2', 'user_1', 1731540700000)
ON CONFLICT (follower_id, followed_id) DO NOTHING;
