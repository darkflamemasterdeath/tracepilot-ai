CREATE EXTENSION IF NOT EXISTS vector;

-- 维度必须和 embedding 模型一致：bge-m3 是 1024。换模型要重建这一列。
ALTER TABLE obs_issue ADD COLUMN IF NOT EXISTS embedding vector(1024);