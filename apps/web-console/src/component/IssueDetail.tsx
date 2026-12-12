import { useEffect, useState } from "react";
import { Button, Descriptions, Space, Timeline, Typography } from "antd";
import {
  fetchIssueDetail,
  resolveIssue,
  type Breadcrumb,
  type IssueDetail,
} from "../apis/api";
import "./IssueDetail.less";
import SourceViewer from "./SourceViewer";
import AiDiagnosis from "./AiDiagnosis";
function crumbText(b: Breadcrumb): string {
  const d = b.data;
  if (b.type === "click") return `点击「${d.text || d.target}」`;
  if (b.type === "route") return `路由 ${d.from} → ${d.to}`;
  return `HTTP ${d.method} ${d.url} → ${d.status}（${d.duration}ms）`;
}

const crumbColor: Record<Breadcrumb["type"], string> = {
  click: "blue",
  route: "gray",
  http: "red",
};

export default function IssueDetailView({
  id,
  onBack,
}: {
  id: number;
  onBack: () => void;
}) {
  const [detail, setDetail] = useState<IssueDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [frameIdx, setFrameIdx] = useState(0);

  useEffect(() => {
    fetchIssueDetail(id)
      .then(setDetail)
      .catch((e) => setError(String(e)));
  }, [id]);

  // 标记已解决：Java 侧会顺带触发向量写回（经验沉淀）
  const resolve = async () => {
    await resolveIssue(id, "");
    const fresh = await fetchIssueDetail(id);
    setDetail(fresh);
  };

  if (error)
    return <Typography.Text type="danger">出错了：{error}</Typography.Text>;
  if (!detail)
    return (
      <Typography.Paragraph type="secondary">加载中…</Typography.Paragraph>
    );

  // 面包屑按时间升序——报错前的操作顺序
  const crumbs = [...detail.breadcrumbs].sort((a, b) => a.ts - b.ts);

  return (
    <div className="issue-detail">
      <Space direction="vertical" size="middle" style={{ width: "100%" }}>
        <div className="detail-header">
          <Button onClick={onBack}>← 返回列表</Button>
          <Typography.Title level={4}>
            #{detail.id} {detail.errorType}: {detail.errorMessage}
          </Typography.Title>
          {detail.status === "OPEN" && (
            <Button type="primary" onClick={resolve}>
              标记已解决
            </Button>
          )}
        </div>

        <Descriptions
          bordered
          size="small"
          column={2}
          items={[
            {
              key: "status",
              label: "状态",
              children: detail.status === "RESOLVED" ? "已解决" : "待处理",
            },
            {
              key: "count",
              label: "发生次数",
              children: detail.occurrenceCount,
            },
            { key: "users", label: "影响人数", children: detail.affectedUsers },
            { key: "culprit", label: "位置", children: detail.culprit ?? "无" },
          ]}
        />
        <Typography.Title level={5}>还原源码</Typography.Title>
        {detail.resolvedFrames.length === 0 ? (
          <Typography.Text type="secondary">无还原帧</Typography.Text>
        ) : (
          <>
            {detail.resolvedFrames.length > 1 && (
              <Space wrap style={{ marginBottom: 8 }}>
                {detail.resolvedFrames.map((f, i) => (
                  <Button
                    key={i}
                    size="small"
                    type={i === frameIdx ? "primary" : "default"}
                    onClick={() => setFrameIdx(i)}
                  >
                    {f.fileName}:{f.line}
                  </Button>
                ))}
              </Space>
            )}
            <SourceViewer frame={detail.resolvedFrames[frameIdx]} />
          </>
        )}

        <Typography.Title level={5}>操作时间线</Typography.Title>
        {crumbs.length === 0 ? (
          <Typography.Text type="secondary">
            暂无操作记录（待 demo-shop 产生真实数据）
          </Typography.Text>
        ) : (
          <Timeline
            items={crumbs.map((b, i) => ({
              key: i,
              color: crumbColor[b.type],
              children: (
                <>
                  <span className="timeline-time">
                    {new Date(b.ts).toLocaleTimeString()}
                  </span>
                  {crumbText(b)}
                </>
              ),
            }))}
          />
        )}
        <AiDiagnosis issueId={id} />
      </Space>
    </div>
  );
}
