-- 已在运行中的 tracepilotDb 执行过。
-- 删卷或换机器后，在空库上按文件名顺序执行 db/ 下的脚本重建。
-- 其余表用到时再加新文件，不要把还没执行的表写进这里。

-- 被监控的前端项目
CREATE TABLE obs_project (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(64) NOT NULL,
    app_key         VARCHAR(64) NOT NULL UNIQUE,
    app_secret_hash VARCHAR(128) NOT NULL,
    owner_id        BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 某个版本上传的 SourceMap
CREATE TABLE obs_release_sourcemap (
    id              BIGSERIAL PRIMARY KEY,
    project_id      BIGINT NOT NULL REFERENCES obs_project(id),
    release_version VARCHAR(64) NOT NULL,
    file_name       VARCHAR(255) NOT NULL,
    storage_path    VARCHAR(512) NOT NULL,
    sha256          CHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (project_id, release_version, file_name)
);