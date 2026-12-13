-- ==========================================
-- RECIPE-SERVICE: BASE DE DADOS ISOLADA
-- ==========================================

CREATE TABLE IF NOT EXISTS recipes (
    id VARCHAR(50) PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'Prato Principal',
    author_id VARCHAR(50) NOT NULL,
    author_name VARCHAR(150) NOT NULL,
    author_username VARCHAR(100) NOT NULL DEFAULT '',
    video_url TEXT,
    photo_url TEXT,
    ingredients JSONB DEFAULT '[]'::jsonb,
    steps JSONB DEFAULT '[]'::jsonb,
    duration_minutes INT DEFAULT 0,
    portions INT DEFAULT 1,
    difficulty VARCHAR(20) DEFAULT 'MEDIUM',
    curiosities TEXT,
    location_name VARCHAR(150),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    views_count INT DEFAULT 0,
    likes_count INT DEFAULT 0,
    comments_count INT DEFAULT 0,
    average_rating REAL DEFAULT 0.0,
    ratings_count INT DEFAULT 0,
    created_at BIGINT NOT NULL
);

INSERT INTO recipes (
    id, title, description, category, author_id, author_name, author_username, video_url, photo_url,
    ingredients, steps, duration_minutes, portions, difficulty,
    curiosities, location_name, latitude, longitude,
    views_count, likes_count, comments_count, average_rating, ratings_count, created_at
)
VALUES
(
    'rec_1',
    'Frango com Arroz Cremoso',
    'Perfeito para aproveitar sobras do frigorífico em 20 minutos.',
    'Tradicional',
    'user_1',
    'Chef Bruno',
    'chef_bruno',
    'https://assets.mixkit.co/videos/49231/49231-720.mp4',
    'https://images.unsplash.com/photo-1604908176997-125f25cc6f3d?w=800',
    '[{"id":"ing_1","name":"Frango","quantity":"300","unit":"g"},{"id":"ing_2","name":"Arroz","quantity":"200","unit":"g"},{"id":"ing_3","name":"Alho","quantity":"2","unit":"dentes"},{"id":"ing_4","name":"Natas","quantity":"100","unit":"ml"}]'::jsonb,
    '["Cortar o frango em cubos e dourar com alho e azeite.", "Juntar o arroz e envolver bem durante 2 minutos.", "Adicionar água a ferver, cozinhar 15 minutos e finalizar com natas."]'::jsonb,
    20, 2, 'EASY',
    'Prato muito popular nas cozinhas universitárias portuguesas.',
    'Porto, Portugal', 41.1579, -8.6291,
    340, 2, 1, 4.5, 2, 1731540000000
),
(
    'rec_2',
    'Massa Carbonara Autêntica',
    'Sem natas! Apenas ovos, queijo pecorino e guanciale bem estaladiço.',
    'Massas',
    'user_2',
    'Maria Silva',
    'maria_cook',
    'https://assets.mixkit.co/videos/16589/16589-720.mp4',
    'https://images.unsplash.com/photo-1612874742237-6526221588e3?w=800',
    '[{"id":"ing_5","name":"Massa","quantity":"250","unit":"g"},{"id":"ing_6","name":"Ovo","quantity":"3","unit":"un"},{"id":"ing_7","name":"Queijo","quantity":"80","unit":"g"},{"id":"ing_8","name":"Bacon","quantity":"150","unit":"g"}]'::jsonb,
    '["Cozer a massa al dente em água com sal.", "Fritar o bacon/guanciale até ficar bem estaladiço.", "Misturar gemas com queijo pecorino e envolver na massa fora do lume."]'::jsonb,
    15, 2, 'MEDIUM',
    'Originária da região do Lácio, em Itália.',
    'Roma, Itália', 41.9028, 12.4964,
    512, 2, 1, 5.0, 1, 1731543600000
),
(
    'rec_3',
    'Bacalhau à Brás Crocante',
    'O clássico português com batata palha estaladiça e ovos cremosos.',
    'Tradicional',
    'user_3',
    'Tiago Mendes',
    'chef_tiago',
    'https://assets.mixkit.co/videos/42909/42909-720.mp4',
    'https://images.unsplash.com/photo-1555939594-58d7cb561ad1?w=800',
    '[{"id":"ing_9","name":"Bacalhau","quantity":"400","unit":"g"},{"id":"ing_10","name":"Batata","quantity":"250","unit":"g"},{"id":"ing_11","name":"Cebola","quantity":"2","unit":"un"},{"id":"ing_12","name":"Ovo","quantity":"4","unit":"un"},{"id":"ing_13","name":"Azeite","quantity":"3","unit":"c.s."}]'::jsonb,
    '["Refogar a cebola em azeite até ficar translúcida.", "Juntar o bacalhau desfiado e envolver com a batata palha.", "Adicionar os ovos batidos em lume brando até ficar cremoso e finalizar com salsa."]'::jsonb,
    30, 4, 'MEDIUM',
    'Criado no Bairro Alto em Lisboa no século XIX.',
    'Lisboa, Portugal', 38.7223, -9.1393,
    420, 1, 1, 4.0, 1, 1731547200000
),
(
    'rec_4',
    'Mousse de Chocolate Caseira',
    'Apenas 3 ingredientes para uma mousse intensa e aveludada.',
    'Sobremesas',
    'user_4',
    'Inês Costa',
    'ines_pastelaria',
    'https://assets.mixkit.co/videos/46770/46770-720.mp4',
    'https://images.unsplash.com/photo-1541783245831-57d6fb0926d3?w=800',
    '[{"id":"ing_14","name":"Chocolate","quantity":"200","unit":"g"},{"id":"ing_15","name":"Ovo","quantity":"4","unit":"un"},{"id":"ing_16","name":"Açúcar","quantity":"60","unit":"g"}]'::jsonb,
    '["Derreter o chocolate em banho-maria e deixar arrefecer ligeiramente.", "Envolver as gemas no chocolate derretido.", "Bater as claras em castelo com açúcar e incorporar suavemente antes de levar ao frio."]'::jsonb,
    25, 4, 'EASY',
    'Fica ainda melhor após 4 horas no frigorífico.',
    'Coimbra, Portugal', 40.2033, -8.4103,
    290, 1, 0, 4.8, 1, 1731550800000
),
(
    'rec_tacos',
    'Tacos Mexicanos Crocantes',
    'Tortilhas estaladiças recheadas com carne temperada, lima fresca e coentros.',
    'Rápidas & Snacks',
    'user_1',
    'Chef Bruno',
    'chef_bruno',
    'https://assets.mixkit.co/videos/47555/47555-720.mp4',
    'https://images.unsplash.com/photo-1551504734-5ee1c4a1479b?w=900',
    '[{"id":"ing_t1","name":"Carne Picada","quantity":"350","unit":"g"},{"id":"ing_t2","name":"Tortilhas de Milho","quantity":"6","unit":"un"},{"id":"ing_t3","name":"Queijo","quantity":"100","unit":"g"},{"id":"ing_t4","name":"Cebola","quantity":"1","unit":"un"},{"id":"ing_t5","name":"Tomate","quantity":"2","unit":"un"}]'::jsonb,
    '["Saltear a carne picada com cebola, alho, cominhos e paprica fumada.", "Aquecer as tortilhas numa frigideira com um fio de azeite até ficarem ligeiramente crocantes.", "Rechear com carne, queijo derretido, tomate picado e finalizar com lima fresca."]'::jsonb,
    25, 2, 'MEDIUM',
    'A palavra ''taco'' deriva de um termo espanhol antigo que significava ''pedaço'' — referindo-se à forma como o recheio é envolvido pela tortilha.',
    'Cidade do México', 19.4326, -99.1332,
    640, 2, 0, 4.9, 1, 1731554400000
)
ON CONFLICT (id) DO NOTHING;
