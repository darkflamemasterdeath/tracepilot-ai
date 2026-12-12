-- 用户体系：控制台登录（人通道）。机器通道（SDK 上报 / 源图上传）继续走 appKey，不在此表。
-- admin / admin123 为本地开发种子账号（BCrypt），生产必须改掉或禁用。
CREATE TABLE IF NOT EXISTS auth_user (
    id            BIGSERIAL PRIMARY KEY,
    username      VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    display_name  VARCHAR(64),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO auth_user (username, password_hash, display_name)
VALUES ('admin', '$2b$10$6gjfl/rexm1rWIwc4jXDS.IE0ChmdKHe/j5ahUABNf6FhIwQErLKm', '管理员')
ON CONFLICT (username) DO NOTHING;
