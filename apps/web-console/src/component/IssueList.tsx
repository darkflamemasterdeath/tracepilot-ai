import { useEffect, useState } from "react";
import { Button, DatePicker, Space, Table, Tag } from "antd";
import type { ColumnsType } from "antd/es/table";
import dayjs, { type Dayjs } from "dayjs";
import { fetchIssues, type IssueItem } from "../apis/api";

const { RangePicker } = DatePicker;

export default function IssueList({ onSelect }: { onSelect: (id: number) => void }) {
  const [rows, setRows] = useState<IssueItem[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  // 默认当天（本地时区 00:00 ~ 23:59:59），清空则不限时间
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>([
    dayjs().startOf("day"),
    dayjs().endOf("day"),
  ]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // 分页 + 时间过滤都在服务端做（SQL 里 LIMIT/OFFSET + lastSeenAt 范围）
  useEffect(() => {
    setLoading(true);
    fetchIssues({
      start: range ? range[0].valueOf() : undefined,
      end: range ? range[1].valueOf() : undefined,
      page,
      pageSize,
    })
      .then((p) => {
        setRows(p.items);
        setTotal(p.total);
        setError(null);
      })
      .catch((e) => setError(String(e)))
      .finally(() => setLoading(false));
  }, [range, page, pageSize]);

  // 注意：列上的 sorter/filters 目前只作用于当前页（客户端行为）——
  // 要全量排序/筛选需下推服务端，留待需要时补
  const columns: ColumnsType<IssueItem> = [
    { title: "ID", dataIndex: "id", width: 80 },
    { title: "类型", dataIndex: "errorType", width: 120 },
    { title: "消息", dataIndex: "errorMessage", ellipsis: true },
    {
      title: "次数",
      dataIndex: "occurrenceCount",
      width: 100,
      sorter: (a, b) => a.occurrenceCount - b.occurrenceCount,
    },
    {
      title: "影响人数",
      dataIndex: "affectedUsers",
      width: 110,
      sorter: (a, b) => a.affectedUsers - b.affectedUsers,
    },
    {
      title: "状态",
      dataIndex: "status",
      width: 110,
      filters: [
        { text: "待处理", value: "OPEN" },
        { text: "已解决", value: "RESOLVED" },
      ],
      onFilter: (value, record) => record.status === value,
      render: (s: string) => (
        <Tag color={s === "RESOLVED" ? "green" : "orange"}>
          {s === "RESOLVED" ? "已解决" : "待处理"}
        </Tag>
      ),
    },
    {
      title: "最近发生",
      dataIndex: "lastSeenAt",
      width: 180,
      sorter: (a, b) => a.lastSeenAt.localeCompare(b.lastSeenAt),
      render: (t: string) => new Date(t).toLocaleString(),
    },
    {
      title: "操作",
      width: 90,
      render: (_, it) => (
        <Button type="link" size="small" onClick={() => onSelect(it.id)}>
          详情
        </Button>
      ),
    },
  ];

  if (error) return <p>出错了：{error}</p>;

  return (
    <div>
      <Space style={{ marginBottom: 12 }}>
        <RangePicker
          value={range}
          showTime
          allowClear
          onChange={(dates) => {
            setRange(dates as [Dayjs, Dayjs] | null);
            setPage(1); // 换时间窗从第一页看起
          }}
        />
      </Space>
      <Table<IssueItem>
        rowKey="id"
        columns={columns}
        dataSource={rows}
        loading={loading}
        // 表体内部滚动：内容面板已断滚（overflow:hidden），滚动条只贴在表格上。
        // 高度 = 视口减去所有固定块（顶栏/边距/指标卡/图表卡/筛选行/表头/分页）
        scroll={{ y: "calc(100vh - 760px)" }}
        pagination={{
          current: page,
          pageSize,
          total,
          showSizeChanger: true,
          pageSizeOptions: [10, 20, 50],
          showTotal: (t) => `共 ${t} 条`,
          onChange: (p, ps) => {
            setPage(p);
            setPageSize(ps);
          },
        }}
        locale={{ emptyText: "该时间范围内暂无 Issue" }}
      />
    </div>
  );
}
