-- ==========================================
-- SOCIAL-SERVICE: BASE DE DADOS ISOLADA
-- ==========================================

CREATE TABLE IF NOT EXISTS recipe_likes (
    recipe_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    created_at BIGINT NOT NULL,
    PRIMARY KEY (recipe_id, user_id)
);

CREATE TABLE IF NOT EXISTS comments (
    id VARCHAR(50) PRIMARY KEY,
    recipe_id VARCHAR(50) NOT NULL,
    author_id VARCHAR(50) NOT NULL,
    author_name VARCHAR(150) NOT NULL,
    author_username VARCHAR(100) NOT NULL DEFAULT '',
    author_avatar_url TEXT,
    text TEXT NOT NULL,
    rating INT CHECK (rating IS NULL OR (rating >= 0 AND rating <= 5)),
    created_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS recipe_ratings (
    recipe_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    stars INT NOT NULL CHECK (stars >= 0 AND stars <= 5),
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (recipe_id, user_id)
);

CREATE TABLE IF NOT EXISTS favorite_lists (
    id VARCHAR(50) PRIMARY KEY,
    user_id VARCHAR(50) NOT NULL,
    name VARCHAR(120) NOT NULL,
    created_at BIGINT NOT NULL,
    UNIQUE (user_id, name)
);

CREATE TABLE IF NOT EXISTS favorite_list_items (
    list_id VARCHAR(50) REFERENCES favorite_lists(id) ON DELETE CASCADE,
    recipe_id VARCHAR(50) NOT NULL,
    added_at BIGINT NOT NULL,
    PRIMARY KEY (list_id, recipe_id)
);

CREATE TABLE IF NOT EXISTS direct_messages (
    id VARCHAR(50) PRIMARY KEY,
    sender_id VARCHAR(50) NOT NULL,
    sender_name VARCHAR(150) NOT NULL,
    sender_username VARCHAR(100) NOT NULL DEFAULT '',
    recipient_id VARCHAR(50) NOT NULL,
    recipe_id VARCHAR(50),
    recipe_title VARCHAR(200),
    text TEXT DEFAULT '',
    is_read BOOLEAN DEFAULT FALSE,
    created_at BIGINT NOT NULL
);

-- Seed data inicial consistente com user-service e recipe-service
INSERT INTO recipe_likes (recipe_id, user_id, created_at)
VALUES
    ('rec_1', 'user_2', 1731541000000),
    ('rec_1', 'user_3', 1731541200000),
    ('rec_2', 'user_1', 1731544000000),
    ('rec_2', 'user_3', 1731544100000),
    ('rec_3', 'user_1', 1731548000000),
    ('rec_4', 'user_2', 1731551000000)
ON CONFLICT (recipe_id, user_id) DO NOTHING;

INSERT INTO recipe_ratings (recipe_id, user_id, stars, updated_at)
VALUES
    ('rec_1', 'user_2', 5, 1731541000000),
    ('rec_1', 'user_3', 4, 1731541500000),
    ('rec_2', 'user_1', 5, 1731544000000),
    ('rec_3', 'user_1', 4, 1731548000000),
    ('rec_4', 'user_2', 5, 1731551000000)
ON CONFLICT (recipe_id, user_id) DO NOTHING;

INSERT INTO comments (id, recipe_id, author_id, author_name, author_username, text, rating, created_at)
VALUES
    ('com_1', 'rec_1', 'user_2', 'Maria Silva', 'maria_cook', 'Fiz ontem ao jantar e ficou incrível!', 5, 1731541000000),
    ('com_2', 'rec_2', 'user_1', 'Chef Bruno', 'chef_bruno', 'Finalmente uma carbonara autêntica sem natas!', 5, 1731544000000),
    ('com_3', 'rec_3', 'user_1', 'Chef Bruno', 'chef_bruno', 'A batata ficou mesmo estaladiça, excelente dica.', 4, 1731548000000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO favorite_lists (id, user_id, name, created_at)
VALUES
    ('list_1', 'user_1', 'Massas Favoritas', 1731545000000),
    ('list_2', 'user_1', 'Sobremesas', 1731545100000)
ON CONFLICT (id) DO NOTHING;

INSERT INTO favorite_list_items (list_id, recipe_id, added_at)
VALUES
    ('list_1', 'rec_2', 1731545200000),
    ('list_2', 'rec_4', 1731545300000)
ON CONFLICT (list_id, recipe_id) DO NOTHING;

INSERT INTO direct_messages (id, sender_id, sender_name, sender_username, recipient_id, recipe_id, recipe_title, text, is_read, created_at)
VALUES
    ('msg_1', 'user_2', 'Maria Silva', 'maria_cook', 'user_1', 'rec_2', 'Massa Carbonara Autêntica', 'Tens de experimentar esta carbonara no fim de semana!', false, 1731549000000)
ON CONFLICT (id) DO NOTHING;
