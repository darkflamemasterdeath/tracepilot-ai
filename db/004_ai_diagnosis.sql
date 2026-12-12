-- 第 14 步后新增：AI 诊断结果落库（save_result 节点写入）
-- 字段基线遵循 docs/02 的 obs_ai_diagnosis 设计；
-- 额外加 suggestion / confidence 两列：诊断输出里它们是独立字段，不合进 root_cause。
CREATE TABLE IF NOT EXISTS obs_ai_diagnosis (
    id                BIGSERIAL PRIMARY KEY,
    issue_id          BIGINT NOT NULL REFERENCES obs_issue(id),
    event_id          BIGINT NOT NULL REFERENCES obs_error_event(id),
    status            VARCHAR(16) NOT NULL,        -- RUNNING / COMPLETED / FAILED
    root_cause        TEXT,
    suggestion        TEXT,
    confidence        VARCHAR(8),                  -- high / medium / low
    suggested_patch   TEXT,
    similar_issue_ids JSONB DEFAULT '[]',
    latency_ms        INT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ai_diagnosis_issue
    ON obs_ai_diagnosis(issue_id, created_at DESC);
