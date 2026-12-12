import { useEffect, useState } from "react";
import { Alert, Button, Card, Select, Space, Steps, Tag, Typography } from "antd";
import {
  diagnoseStream,
  fetchDiagnoses,
  type DiagnosisRecord,
  type SimilarIssue,
} from "../apis/api";
import "./AiDiagnosis.less";
import Markdown from "react-markdown";
import DiffView from "./DiffView";

type Phase = "idle" | "running" | "done" | "error";

const STEP_TITLES = ["提取上下文", "匹配相似故障", "生成诊断", "完成"];

export default function AiDiagnosis({ issueId }: { issueId: number }) {
  const [phase, setPhase] = useState<Phase>("idle");
  const [doneNodes, setDoneNodes] = useState(0);
  const [chunkCount, setChunkCount] = useState(0);
  const [similar, setSimilar] = useState<SimilarIssue[]>([]);
  const [analysis, setAnalysis] = useState("");
  const [suggestion, setSuggestion] = useState("");
  const [confidence, setConfidence] = useState("");
  const [patch, setPatch] = useState("");
  const [error, setError] = useState("");
  const [history, setHistory] = useState<DiagnosisRecord[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [similarIds, setSimilarIds] = useState<number[]>([]);

  // 把一条历史诊断灌进展示区（刷新回看、切换历史都走这里）
  const applyRecord = (r: DiagnosisRecord) => {
    setAnalysis(r.root_cause ?? "");
    setSuggestion(r.suggestion ?? "");
    setPatch(r.suggested_patch ?? "");
    setConfidence(r.confidence ?? "");
    setSimilarIds(r.similar_issue_ids ?? []);
    setSimilar([]);
    setError("");
    setPhase("done");
    setDoneNodes(4);
  };

  const loadHistory = () => fetchDiagnoses(issueId).then((rows) => {
    setHistory(rows);
    return rows;
  });

  // 刷新页面不丢：进页面先回看库里最新一次诊断
  useEffect(() => {
    loadHistory()
      .then((rows) => {
        if (rows.length > 0) {
          setSelectedId(rows[0].id);
          applyRecord(rows[0]);
        }
      })
      .catch(() => {});
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [issueId]);

  const run = async () => {
    setPhase("running");
    setDoneNodes(0);
    setChunkCount(0);
    setSimilar([]);
    setSimilarIds([]);
    setAnalysis("");
    setSuggestion("");
    setConfidence("");
    setPatch("");
    setError("");
    try {
      await diagnoseStream(issueId, (e) => {
        if (e.type === "step") setDoneNodes((n) => n + 1);
        else if (e.type === "chunk") setChunkCount((c) => c + 1);
        else if (e.type === "similar_issues") setSimilar(e.items);
        else if (e.type === "result") {
          setAnalysis(e.analysis);
          setSuggestion(e.suggestion);
          setConfidence(e.confidence);
        } else if (e.type === "patch") setPatch(e.patch);
        else if (e.type === "error") setError(e.message);
      });
      setPhase("done");
      // 新诊断已落库：刷新历史列表——追加成新的一条，旧记录都在下拉里
      loadHistory()
        .then((rows) => setSelectedId(rows[0]?.id ?? null))
        .catch(() => {});
    } catch (err) {
      setError(String(err));
      setPhase("error");
    }
  };

  return (
    <Card
      className="ai-diagnosis"
      title="AI 根因诊断"
      style={{ marginTop: 24 }}
      extra={
        <Space>
          {history.length > 0 && (
            <Select
              size="small"
              style={{ width: 300 }}
              value={selectedId}
              onChange={(id) => {
                const r = history.find((h) => h.id === id);
                if (r) {
                  setSelectedId(id);
                  applyRecord(r);
                }
              }}
              options={history.map((h) => ({
                value: h.id,
                label: `诊断 #${h.id} · ${h.created_at ? new Date(h.created_at).toLocaleString() : ""} · ${h.confidence ?? "-"}`,
              }))}
            />
          )}
          <Button type="primary" loading={phase === "running"} onClick={run}>
            {phase === "idle"
              ? "开始诊断"
              : phase === "done"
                ? "重新诊断"
                : "诊断中…"}
          </Button>
        </Space>
      }
    >
      <Steps
        size="small"
        current={doneNodes}
        items={STEP_TITLES.map((t) => ({ title: t }))}
      />

      {phase === "running" && (
        <Typography.Text
          type="secondary"
          style={{ display: "block", marginTop: 12 }}
        >
          模型生成中…（已接收 {chunkCount} 个片段）
        </Typography.Text>
      )}
      {error && (
        <Alert
          type="error"
          message={error}
          showIcon
          style={{ marginTop: 12 }}
        />
      )}

      {analysis && (
        <div className="report-block">
          <Space>
            <Typography.Title level={5}>根因分析</Typography.Title>
            {confidence && (
              <Tag
                color={confidence === "high" ? "green" : confidence === "low" ? "red" : "orange"}
              >
                置信度 {confidence}
              </Tag>
            )}
          </Space>
          {/* react-markdown 不接受 className（它不渲染外层容器），样式挂在包裹 div 上 */}
          <div className="report-text">
            <Markdown>{analysis}</Markdown>
          </div>
          <Typography.Title level={5}>修复建议</Typography.Title>
          <div className="report-text">
            <Markdown>{suggestion}</Markdown>
          </div>
        </div>
      )}

      {patch && (
        <div className="report-block">
          <Typography.Title level={5}>修复补丁</Typography.Title>
          <DiffView patch={patch} />
        </div>
      )}

      {similar.length > 0 && (
        <div className="report-block">
          <Typography.Title level={5}>相似历史故障</Typography.Title>
          <ul>
            {similar.map((s) => (
              <li key={s.id}>
                #{s.id} {s.error_type}: {s.error_message}（相似度{" "}
                {(s.score * 100).toFixed(1)}%）
                {s.resolution_note ? ` — 修复记录：${s.resolution_note}` : ""}
              </li>
            ))}
          </ul>
        </div>
      )}
      {similarIds.length > 0 && (
        <div className="report-block">
          <Typography.Title level={5}>相似历史故障</Typography.Title>
          <Typography.Text type="secondary">
            引用了 {similarIds.map((i) => `#${i}`).join("、")}
          </Typography.Text>
        </div>
      )}
    </Card>
  );
}
