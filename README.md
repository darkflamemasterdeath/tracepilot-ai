# TracePilot AI

> 前端可观测与 AI 根因诊断平台：错误采集 → SourceMap 还原 → AI 流式诊断 → 修复 Diff

TracePilot AI 面向线上前端应用，提供从**错误采集**到**AI 根因诊断**的完整闭环：端侧 SDK 捕获异常与用户操作轨迹，服务端按指纹聚合并将压缩堆栈还原为原始源码，AI 诊断服务基于还原上下文与历史故障经验，流式输出根因分析、修复建议与可应用的代码补丁。

## 核心能力

| 能力 | 说明 |
| :--- | :--- |
| **端侧采集** | 异常 / 资源加载失败 / 未处理 Promise 捕获，面包屑（点击 / 路由 / HTTP）、Web Vitals（LCP / INP / CLS / FPS）采集，批量上报不阻塞业务 |
| **削峰与聚合** | Redis Stream 削峰入库，SHA-256 指纹聚合为 Issue，影响用户数以 HyperLogLog 近似去重 |
| **SourceMap 还原** | 构建期自动上传 `.map` 并从产物中删除，压缩堆栈还原为原始文件、行号与 ±15 行源码；框架内部与监控 SDK 自身的噪音帧自动过滤 |
| **AI 根因诊断** | LangGraph 四节点编排（取上下文 → 检索相似故障 → 生成诊断 → 落库），SSE 流式输出推理过程；结构化输出根因分析、修复建议与 unified diff |
| **相似故障检索** | 报错特征向量化（pgvector 余弦检索），召回历史已解决故障及其修复经验作为诊断参考 |
| **经验沉淀** | Issue 标记解决时自动向量化写回，形成可持续检索的故障记忆 |
| **排错工作台** | 监控大盘（错误趋势 / Vitals 指标卡）、Issue 列表（分页 / 时间范围筛选）、源码高亮与操作时间线、诊断历史回看、Monaco Diff 对比 |
| **多项目与权限** | 用户注册 / 登录（JWT）、项目自助创建与凭证签发、按人隔离项目数据、机器通道（SDK）与人通道（控制台）双凭证体系 |

## 系统架构

```mermaid
flowchart LR
  A["业务前端<br/>@tracepilot/sdk + vite-plugin"] -->|"sendBeacon 批量上报<br/>Multipart 上传 .map"| B["Java 21 / Spring Boot 3<br/>Redis Stream 削峰 · 指纹聚合<br/>SourceMap 还原 · SSE 透传"]
  B -->|内部接口 / SSE| C["Python FastAPI<br/>LangGraph 四节点 · pgvector<br/>结构化诊断输出"]
  C --> D["React 控制台<br/>大盘 · Issue 详情 · AI 诊断面板"]
  B --> D
```

两条主链路：

1. **采集还原链**：SDK 捕获错误与上下文 → 批量上报 → Redis Stream 削峰 → 指纹聚合为 Issue → SourceMap 还原出原始源码片段；
2. **诊断闭环链**：控制台触发诊断 → Java 鉴权 / 防重锁 / SSE 透传 → LangGraph 流式生成根因与补丁 → 前端渲染进度、Markdown 报告与 Diff 对比 → 结果落库，解决后经验回流向量库。

## 技术栈

| 模块 | 技术栈 | 职责 |
| :--- | :--- | :--- |
| `packages/sdk` | TypeScript | 端侧监控 SDK |
| `packages/vite-plugin` | TypeScript | 构建期 SourceMap 上传与本地删除 |
| `apps/demo-shop` | React + Vite | 内置典型故障的验收靶场 |
| `apps/java-service` | JDK 21、Spring Boot 3、Redis、PostgreSQL、MyBatis-Plus | 上报网关、聚合、还原、鉴权、SSE 透传 |
| `apps/ai-service` | Python 3.11+、FastAPI、LangGraph、pgvector | 诊断编排、向量检索、结构化输出 |
| `apps/web-console` | React 19、TypeScript、antd 6、ECharts、Monaco、Less | 监控与排错控制台 |

## 快速开始

### 一键部署（Docker）

```bash
git clone <repo> && cd tracepilot-ai
# 在 apps/ai-service/.local.env 中配置 LLM 与 Embedding 密钥
docker-compose up -d --build
```

启动后访问 `http://localhost:5173`，注册账号 → 新建项目 → 拿到 `appKey` / `appSecret` 接入前端。

| 服务 | 端口 | 说明 |
| :--- | :--- | :--- |
| postgres | 5432 | pgvector 扩展，主库 |
| redis | 6379 | 上报削峰队列 |
| java-service | 8080 | 主后端 |
| ai-service | 8000 | AI 推理服务 |
| web-console | 5173 | 控制台 |

### 接入你的前端

```bash
# SDK：错误采集与上报
pnpm add @tracepilot/sdk
# 构建插件：SourceMap 自动上传
pnpm add -D @tracepilot/vite-plugin
```

```ts
// 入口初始化
import { init } from "@tracepilot/sdk";
init({
  appKey: "<控制台签发的 appKey>",
  release: "v1.0.0",
  endpoint: "https://<你的域名>/api/v1/ingest/batch",
});
```

```ts
// vite.config.ts
import { tracepilot } from "@tracepilot/vite-plugin";

export default defineConfig({
  plugins: [
    tracepilot({
      appKey: "<appKey>",
      appSecret: "<appSecret>",
      endpoint: "https://<你的域名>/api/v1/sourcemaps/upload",
      release: "v1.0.0",
    }),
  ],
});
```

生产构建后 `.map` 文件会自动上传至平台并从产物中删除，源码零泄露。

### 本地开发

```bash
docker compose up -d                 # PostgreSQL + Redis
cd apps/java-service && mvn spring-boot:run
cd apps/ai-service && .venv/Scripts/python -m uvicorn app.main:app --port 8000 --reload
cd apps/web-console && pnpm dev
```

### 验收靶场

`apps/demo-shop` 内置崩溃、竞态、面包屑、性能、压测等十余个可触发故障，用于验证完整链路：

```bash
cd apps/demo-shop
pnpm build && pnpm preview   # 生产构建产物，http://localhost:4173
```

## 项目结构

```
packages/sdk             端侧监控 SDK
packages/vite-plugin     SourceMap 上传插件
apps/demo-shop           故障演练靶场
apps/java-service        主后端（采集/聚合/还原/鉴权/透传）
apps/ai-service          AI 诊断服务（LangGraph + pgvector）
apps/web-console         监控与排错控制台
db/                      数据库脚本
docs/                    设计文档（架构、表结构、实现要点、路线图）
```

## 设计要点

- **双后端职责划分**：上报削峰与指纹聚合是高并发强事务场景，归 Java；LangGraph 编排与向量检索依赖 Python 生态，独立部署，故障不影响采集主链路。
- **双通道鉴权**：机器通道（SDK 上报、SourceMap 上传）使用 appKey/appSecret；人通道（控制台）使用 JWT，项目数据按 owner 隔离。
- **SourceMap 安全**：构建期上传内网、删除本地产物，源码仅在受控后台按需还原，且自动过滤框架内部与监控 SDK 自身的噪音帧。
- **诊断结果可信**：结构化输出强制字段约束；无还原上下文时明确声明证据缺失、不虚构文件行号，置信度分级输出；补丁为空时给出人工修复方向。
