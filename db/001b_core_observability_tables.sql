-- 补齐第 5~7 步已投入使用的核心可观测表（与当前 Java 实体映射一致）。
-- 在空库上按文件名顺序执行：001 -> 001b -> 002。
-- 在已运行的 tracepilotDb 上执行同样安全（均带 IF NOT EXISTS）。

CREATE TABLE IF NOT EXISTS obs_issue (
    id               BIGSERIAL PRIMARY KEY,
    project_id       BIGINT NOT NULL REFERENCES obs_project(id),
    fingerprint      CHAR(64) NOT NULL,
    error_type       VARCHAR(64) NOT NULL,
    error_message    TEXT NOT NULL,
    culprit          VARCHAR(255),
    occurrence_count BIGINT NOT NULL DEFAULT 1,
    affected_users   BIGINT NOT NULL DEFAULT 1,
    status           VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    resolution_note  TEXT,
    first_seen_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (project_id, fingerprint)
);

CREATE INDEX IF NOT EXISTS idx_obs_issue_proj_status
    ON obs_issue(project_id, status, last_seen_at DESC);

CREATE TABLE IF NOT EXISTS obs_error_event (
    id              BIGSERIAL PRIMARY KEY,
    issue_id        BIGINT NOT NULL REFERENCES obs_issue(id),
    project_id      BIGINT NOT NULL,
    release_version VARCHAR(64),
    session_id      VARCHAR(64) NOT NULL,
    user_identifier VARCHAR(128),
    page_url        VARCHAR(512) NOT NULL,
    raw_stack       TEXT,
    breadcrumbs     TEXT NOT NULL DEFAULT '[]',
    occurred_at     TIMESTAMPTZ NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_obs_event_issue_time
    ON obs_error_event(issue_id, occurred_at DESC);

CREATE TABLE IF NOT EXISTS obs_perf_metric (
    id              BIGSERIAL PRIMARY KEY,
    project_id      BIGINT NOT NULL REFERENCES obs_project(id),
    release_version VARCHAR(64),
    page_url        VARCHAR(512) NOT NULL,
    lcp_ms          DOUBLE PRECISION,
    inp_ms          DOUBLE PRECISION,
    cls_score       DOUBLE PRECISION,
    fps_avg         DOUBLE PRECISION,
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_obs_perf_proj_time
    ON obs_perf_metric(project_id, recorded_at DESC);
