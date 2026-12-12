import { useEffect, useState } from "react";
import {
  Button,
  ConfigProvider,
  Empty,
  Input,
  Layout,
  message,
  Modal,
  Select,
  Space,
  theme,
  Typography,
} from "antd";
import IssueList from "./component/IssueList";
import Overview from "./component/Overview";
import IssueDetailView from "./component/IssueDetail";
import Login from "./component/Login";
import {
  createProject,
  fetchProjects,
  getAppKey,
  getToken,
  getUsername,
  logout,
  setAppKey,
  type CreatedProject,
  type ProjectItem,
} from "./apis/api";
import "./App.less";

const { Header, Content } = Layout;

// —— 深色观测台主题（色板定义见 index.less 注释）——
// darkAlgorithm 让全部 antd 组件转深色，token 负责品牌化微调
const appTheme = {
  algorithm: theme.darkAlgorithm,
  token: {
    colorPrimary: "#4F8CFF",
    colorInfo: "#4F8CFF",
    colorBgBase: "#0F1115",
    colorBgContainer: "#171A21",
    colorBgElevated: "#1E222B",
    colorBorder: "#2A2F3A",
    colorBorderSecondary: "#232833",
    colorText: "#E6E9EF",
    colorTextSecondary: "#9AA3B2",
    colorTextTertiary: "#6B7383",
    borderRadius: 10,
    fontFamily: '"Inter", "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif',
  },
  components: {
    Layout: { headerBg: "#12151B", bodyBg: "#0F1115" },
    Table: { headerBg: "#1E222B", headerColor: "#9AA3B2", rowHoverBg: "#1E222B" },
    Card: { colorBgContainer: "#171A21" },
  },
};

export default function App() {
  return (
    <ConfigProvider theme={appTheme}>
      <Console />
    </ConfigProvider>
  );
}

function Console() {
  const [token, setToken] = useState<string | null>(getToken());
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [projects, setProjects] = useState<ProjectItem[]>([]);
  const [projectsLoaded, setProjectsLoaded] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [newName, setNewName] = useState("");
  const [created, setCreated] = useState<CreatedProject | null>(null);

  const create = async () => {
    const name = newName.trim();
    if (!name) return;
    const p = await createProject(name);
    setCreated(p);
    setCreateOpen(false);
    setNewName("");
    fetchProjects()
      .then(setProjects)
      .catch(() => {});
  };

  useEffect(() => {
    if (token) {
      fetchProjects()
        .then((rows) => {
          setProjects(rows);
          setProjectsLoaded(true);
          // 账号与项目对齐：localStorage 里的 appKey 不属于当前账号时，切到自己的第一个项目
          const current = getAppKey();
          if (rows.length > 0 && !rows.some((p) => p.appKey === current)) {
            setAppKey(rows[0].appKey);
            window.location.reload();
          }
        })
        .catch(() => setProjectsLoaded(true));
    }
  }, [token]);

  // 未登录 → 登录页；这道闸就是「人通道」的门
  if (!token) {
    return <Login onLogin={() => setToken(getToken())} />;
  }

  return (
    <Layout
      className="console"
      // 内联样式兜底：优先级高于一切样式表/运行时注入，确保外壳永不滚
      style={{
        position: "fixed",
        inset: 0,
        display: "flex",
        flexDirection: "column",
        overflow: "hidden",
      }}
    >
      <Header className="console-header">
        <span className="brand-dot" />
        <Typography.Title level={3}>TracePilot 控制台</Typography.Title>
        <Space style={{ marginLeft: "auto" }}>
          {/* 项目切换器：appKey 从选中项目来，不再写死 */}
          <Select
            size="small"
            style={{ width: 200 }}
            value={getAppKey()}
            options={projects.map((p) => ({
              value: p.appKey,
              label: `${p.name}（${p.appKey}）`,
            }))}
            onChange={(key) => {
              setAppKey(key);
              window.location.reload(); // 换项目 = 全量重新取数，最简单可靠
            }}
          />
          <Button size="small" onClick={() => setCreateOpen(true)}>
            新建项目
          </Button>
          <Typography.Text style={{ color: "#fff" }}>
            {getUsername()}
          </Typography.Text>
          <Button
            size="small"
            onClick={() => {
              logout();
              setToken(null);
            }}
          >
            退出
          </Button>
        </Space>
      </Header>
      <Content
        className="console-content"
        // 内联兜底同上：内容面板断滚，滚动只剩表格内部一条
        style={{ flex: 1, minHeight: 0, overflow: "hidden" }}
      >
        <div className="content-card">
          {/* 没项目就不出大盘和列表——空态引导去建项目，杜绝拿兜底 appKey 瞎请求 */}
          {!projectsLoaded ? null : projects.length === 0 ? (
            <Empty
              description={
                <span>
                  还没有项目——点右上角「新建项目」，
                  <br />
                  拿到 appKey / appSecret 接入你的前端
                </span>
              }
            />
          ) : selectedId == null ? (
            <>
              <Overview />
              <IssueList onSelect={setSelectedId} />
            </>
          ) : (
            // 详情内容长（Monaco/时间线），在自己的容器里滚；列表页不滚
            <div className="detail-scroll">
              <IssueDetailView
                id={selectedId}
                onBack={() => setSelectedId(null)}
              />
            </div>
          )}
        </div>
      </Content>

      {/* 自助创建项目：后端签发凭证，操作者全程不碰数据库 */}
      <Modal
        title="新建项目"
        open={createOpen}
        onOk={create}
        onCancel={() => setCreateOpen(false)}
        okText="创建"
      >
        <Input
          placeholder="项目名称，例如 demo-shop"
          value={newName}
          onChange={(e) => setNewName(e.target.value)}
          onPressEnter={create}
        />
      </Modal>

      {created && (
        <Modal
          title="项目已创建"
          open
          onOk={() => setCreated(null)}
          onCancel={() => setCreated(null)}
          footer={
            <Button type="primary" onClick={() => setCreated(null)}>
              知道了
            </Button>
          }
        >
          <Typography.Paragraph>
            把下面的凭证填进 <code>vite.config.ts</code>（插件
            appKey/appSecret） 和 <code>main.tsx</code>（SDK init 的 appKey）：
          </Typography.Paragraph>
          <Typography.Paragraph>
            <b>appKey：</b>
            <code>{created.appKey}</code>
          </Typography.Paragraph>
          <Typography.Paragraph>
            <b>appSecret：</b>
            <code>{created.appSecret}</code>
          </Typography.Paragraph>
          <Typography.Paragraph type="warning">
            appSecret 只显示这一次，关闭后无法再查看（库里存的是哈希）。
          </Typography.Paragraph>
          <Button
            onClick={() => {
              navigator.clipboard.writeText(
                `appKey: "${created.appKey}", appSecret: "${created.appSecret}"`,
              );
              message.success("凭证已复制");
            }}
          >
            复制凭证
          </Button>
        </Modal>
      )}
    </Layout>
  );
}
