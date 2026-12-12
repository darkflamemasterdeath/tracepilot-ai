# TracePilot AI 项目进度

> 接手时先读本文件，以这里的「当前状态」和「下一步」为准。设计细节在 `docs/`，做到哪一步以本文件为准。
> 每完成一步，在同一次改动里更新本文件：把该步标成已完成，写上结果和关键路径，并把「下一步」改成下一项。

## 当前状态

- 阶段：**14 步全部完成**，MVP 收官 + 大后补三件：Prompt 调优、save_result 落库、诊断历史回看。随后补上**用户/项目体系**（登录 JWT + AuthFilter 人机双通道豁免 + 项目切换器，admin/admin123 种子）与**状态可改**（详情页「标记已解决」按钮）。
- 正在做：无。
- 其余可做：SDK Vitest / StackFrameParser 补测、混合检索与 rerank、ai-service 内部接口鉴权、前端 bundle 拆分、项目创建/多用户管理。
- 教训：web-console 曾发生 `src/` 源码整批丢失（git 未提交，无法恢复，后按对话记录重写）。重要改动及时 commit。另：源码曾分叉成 `src/` 与 `src/component/`+`src/apis/` 两套平行副本，改的那份没被引用——目录结构改动后要核对 import 指向。
- 建表约定：不一次建完 `docs/02` 的全部表。用到哪张再执行哪段 SQL。

## 项目是什么

前端可观测与 AI 根因诊断平台：业务页面里的 SDK 上报错误 → Java 削峰、按指纹聚合成 Issue、用 SourceMap 还原源码 → Python LangGraph 给出根因和修复 Diff → React 控制台展示。

被监控的线上前端**不放进本仓库**。它是独立项目，安装 `@tracepilot/sdk` 和 `@tracepilot/vite-plugin`，用控制台签发的 `appKey` 关联。`apps/demo-shop` 只是本地靶场，用来故意触发 Bug、验收整条链路。

## 步骤

状态取值：`未开始` / `进行中` / `已完成`。

| 步 | 内容 | 状态 |
| :--- | :--- | :--- |
| 1 | 仓库骨架、docker-compose、建表 SQL | 已完成 |
| 2 | `@tracepilot/sdk`：错误、面包屑、Web Vitals、批量上报 | 已完成 |
| 3 | Vite SourceMap 插件 + `demo-shop` 靶场 | 已完成 |
| 4 | Java 脚手架、登录、SourceMap 上传 | 已完成 |
| 5 | 上报网关、Redis Stream、指纹聚合落库 | 已完成 |
| 6 | SourceMap 还原引擎（压缩堆栈 → 原始行列与 ±15 行源码） | 已完成 |
| 7 | Issue 查询、性能聚合、标记解决 | 已完成 |
| 8 | FastAPI、内部上下文接口、Embedding | 已完成 |
| 9 | LangGraph 四节点 + SSE | 已完成 |
| 10 | Java SSE 透传、解决后向量写回 | 已完成 |
| 11 | 控制台监控大盘 | 已完成 |
| 12 | Issue 详情：源码高亮 + 操作时间线 | 已完成 |
| 13 | AI 诊断面板 + Monaco Diff | 已完成 |
| 14 | 全套 Compose、单测、README | 已完成 |

路线图来源：`docs/04-14day-mvp-roadmap.md`。一步对应路线图里的一天，可以按实际拆细，但拆出来的子步也要写进上表或写在该步的记录里。

## 第 1 步要做什么

只搭能跑起来的空仓库和数据库，不写 SDK、Java、Python 业务代码。

1. 建目录（可以先是占位，没有实现）：
   - `packages/sdk`
   - `packages/vite-plugin`
   - `apps/demo-shop`
   - `apps/web-console`
   - `apps/java-server`
   - `apps/ai-service`
2. 写根目录 `docker-compose.yml`：`pgvector/pgvector:pg16` 与 `redis:7`。
3. 已执行的建表 SQL 放在 `db/`，按文件名顺序补。`CREATE EXTENSION vector` 和其余表还没做。
4. 验收：`docker compose up` 后能连上 Postgres 和 Redis。表按使用步骤补，不要求六张表一次到齐。

## 第 1 步记录

已完成：

- `docker-compose.yml` 通过 `docker compose config`。服务是 `pgvector/pgvector:pg16` 和 `redis:7`。
- 两个容器在跑：`tracepilot-ai-postgres-1`（`localhost:5432`）、`tracepilot-ai-redis-1`（`localhost:6379`，无密码）。
- 库 `tracepilotDb` 由镜像第一次初始化时自动创建，用户 `root`，密码 `123456`。编码用镜像默认的 UTF8，没有手填。
- 已执行并存在的表：`obs_project`、`obs_release_sourcemap`。字段与 `docs/02` 一致，含 `app_key` 唯一约束和外键。
- 对应脚本在 `db/001_project_and_sourcemap.sql`。当前数据卷里的表是早先手动执行的，Compose 没有在启动时自动跑这个文件。删卷后需要自己在空库上执行它。
- 六个空目录已建好，各有一个 `.gitkeep`：`packages/sdk`、`packages/vite-plugin`、`apps/demo-shop`、`apps/web-console`、`apps/java-server`、`apps/ai-service`。

留到用到再做：

- `vector` 扩展。现在 `\dx` 里只有 `plpgsql`。建带 `embedding` 的 `obs_issue` 之前要先 `CREATE EXTENSION vector`。
- 其余四张表：`obs_issue`、`obs_error_event`、`obs_perf_metric`、`obs_ai_diagnosis`。用到时再加 `db/002_...sql` 并在库里执行。

## 第 2 步记录

已完成。入口仍是 `packages/sdk/src/index.ts` 的 `init`，实现按职责拆开：

- `state.ts`：队列、面包屑、上报配置、性能最新值
- `errors.ts`：`error` 和 `unhandledrejection`
- `breadcrumb.ts`：点击、路由、`fetch`
- `metrics.ts`：LCP、CLS、INP、FPS
- `transport.ts`：入队和 `sendBeacon`

各文件里的注释说明为什么这样写，不重复代码本身在做什么。

行为与拆分前相同：

- `init({ appKey, release, endpoint })` 是入口。`appKey`、`release`、`endpoint`、本次页面的 `sessionId` 存在模块变量里。
- 捕获未处理的 JS 异常、资源加载失败、未处理的 Promise。`try/catch` 接住的异常不会进来。
- 面包屑最多 15 条：点击、`pushState` / `replaceState` / `popstate`、`fetch`。发往 `endpoint` 的请求不记。
- LCP、CLS、INP、FPS 写入最新值。`perfDirty` 为 `true` 时，`flush` 才把它们放进队列。
- 满 10 条、每 2 秒、页面隐藏或 `pagehide` 时，用 `sendBeacon` 把队列发到 `endpoint?appKey=`。`sendBeacon` 失败才退回 `fetch`。

还没有：`package.json`、打包。被监控的前端还不能 `import` 这个包。掉帧告警没做。

## 第 6 步记录

已完成。`SourceMapResolver` 用 `closure-compiler` 的 `SourceMapConsumerV3` 把生成文件的行、列换成源文件和行，并切出前后各 15 行。`restoreStored` 按每个生成文件读取自己的 `.map`。`IngestConsumerService.saveErrors` 把结果 JSON 写入 `obs_error_event.resolved_frames`。列的脚本在 `db/002_error_event_resolved_frames.sql`。

验收：项目 `demo`、版本 `dev`、堆栈 `index-DRokD6U7.js:1:752`。事件 12 的 `resolved_frames` 是 `packages/sdk/src/state.ts` 第 4 行，片段从文件开头收到第 19 行。同一文件的 `1:1` 落在未映射区域，事件 11 写成 `[]`。

还没有：解析结果的 Caffeine 缓存。同一份 `.map` 每次上报都会重新 `parse`。

## 第 7 步记录

已完成。`IssueController` 提供列表、详情和 `POST /{id}/resolve`。`MetricsController` 提供 LCP 的 P75/P95，以及按小时汇总的错误次数。

验收：`appKey=demo` 下列出 3 条 Issue。第 5 条标成 `RESOLVED` 后，详情里能看到 `index-DRokD6U7.js:1:752` 和 `state.ts` 第 4 行。LCP 的 P75 是 776、P95 是 1262.2。错误按小时分成 3 组，次数 2、4、1，合计 7。

## 第 8 步记录

已完成。`apps/ai-service` 里现在有：

- `app/main.py`：FastAPI 入口，debug 接口一套（context / embedding / feature-text / similar）。
- `app/clients/java_client.py`：`fetch_event_context` 请求 Java 内部 context 接口，`_parse_json_field` 还原 JSON 字符串字段。
- `app/clients/embedding_client.py`：`embed_texts` 调 OpenAI 兼容 `/embeddings`（SiliconFlow `BAAI/bge-m3`，1024 维）。
- `app/feature_text.py`：`build_feature_text` 把上下文压成特征文本（错误类型+消息、前 3 帧文件名:行号、最近 3 条面包屑）。
- `app/db/issue_repo.py`：连接池（asyncpg 懒加载）+ `save_embedding` / `find_similar`（pgvector 余弦距离）。

验收：事件 12 的特征文本是 `TypeError: test restore` + `at state.ts:4`；向量写入 Issue 5 后，`find_similar` 搜到 Issue 5 自己，score 0.99996。

踩过的坑：

- `httpx.AsyncClient(10.0)` 会 `TypeError`，超时必须写成 `timeout=10.0`；`client.get(url, headers)` 同理要 `headers=headers`。
- 开着系统代理时 httpx 默认 `trust_env=True` 会把发往 `localhost` 的请求也塞给代理，得到 502。`AsyncClient` 要加 `trust_env=False`。
- asyncpg 占位符是 `$1`，不是 psycopg 的 `%s`。
- `uv add` 报 `Expected a Python module at: src\ai_service\__init__.py`：pyproject 要加 `[tool.uv.build-backend] module-root = ""` + `module-name = "app"`。
- 改完代码要重启 uvicorn（或用 `uvicorn --reload`），否则新路由 404。
- `config.py` 的 `internal_token` 默认值拼成了 `dev-internal-toke`（少个 n），实际值以 `.env` 的 `INTERNAL_TOKEN` 为准。

留到用到再做：混合检索（关键词+向量）、重排（rerank）、`obs_issue.embedding` 的维度跟随 embedding 模型重建。

## 第 9 步记录

已完成：

- `app/graph.py`：四节点线性图 `fetch_context → retrieve_similar → analyze_and_patch → save_result`（后一个仍是占位）。状态表 `DiagnosisState`，返回类型标 `CompiledStateGraph`（标 `Any` 会让 IDE 无补全）。
- `app/diagnosis.py`：`DiagnosisResult`（root_cause / suggestion / patch_diff）+ `build_messages` 拼 Prompt（报错 + 还原源码片段 + 相似故障修复经验）+ `analyze`。
- `app/clients/llm_client.py`：`chat`（普通对话）和 `chat_structured`（流式结构化输出，`create(stream=True)` 手拼 json_schema，碎片回调 `on_text`，收完 `model_validate_json`）。
- `app/main.py`：`POST /internal/v1/debug/events/{id}/diagnose`（非流式）和 `.../diagnose/stream`（SSE：`step` / `similar_issues` / `patch` / `done`，`chunk` 待验收）。
- 验收样例：事件 12 产出的诊断引用了 `state.ts:4`，patch 是标准 unified diff；`similar_issues` 里 Issue 5 score 0.99996。

踩过的坑：

- `KeyError` 是 `LookupError` 的子类，`except LookupError` 会把字段拼错谎报成 404「Event not found」。「事件不存在」应抛专属异常（如 `EventNotFoundError`），别用内置异常。
- LangGraph 的状态 schema 不是随便塞的字典：节点 `return` 里**未在 `DiagnosisState` 声明的键会被静默丢弃**（suggestion 丢过一次，不报错）。
- 本项目 langgraph 是 v1：自定义流式事件 API 是 `get_stream_writer()`（`adispatch_custom_event` 已移除）。`writer(x)` 发的货从 `astream(stream_mode=["updates","custom"])` 的 `"custom"` 通道出来，形态是 `(频道名, 货)` 二元组。
- `get_stream_writer()` 只能在节点运行期间调用，放模块顶层会 `Called get_config outside of a runnable context`。
- 本机系统代理会劫持 httpx/OpenAI SDK 的请求，客户端一律 `http_client=httpx.AsyncClient(trust_env=False)` 或 `AsyncClient(trust_env=False)`。
- 一个 `_client` 不能混用两个网关：embedding 网关和 LLM 网关要各建各的（曾把 embedding 的 base_url 套上 LLM 模型名，报「Model does not exist」）。
- 该网关对 json_schema 的约束偏松，`parse()` 偶发 ValidationError（模型自造字段名）；流式版改成手拼 schema + 收尾自验。
- `chunk` 事件的内容是 JSON 原始碎片（`{"root`、`_cause":"`…），拼全才能解析；前端拿它做「正在生成」活性指示，正文以 `patch`/`step` 事件的完整字段为准。
- 此网关支持 `response_format` 流式输出，增量以 `event.choices[0].delta.content` 到达。

## 第 10 步记录

已完成，两段都验收过：

- **解决后向量写回**：`AiServiceClient.embedEvent`（WebClient fire-and-forget，失败只记日志）挂在 `IssueQueryService.resolve` 末尾，向量经 ai-service `/internal/v1/events/{id}/embed` 写入 `obs_issue.embedding`。验收是 A/B：清掉向量 → resolve → 5 秒自动回写。
- **Java SSE 透传**：`POST /api/v1/issues/{id}/diagnose`（appKey 校验链 `diagnoseEventId`）→ Redis `SETNX diagnose:{id}` 防重锁（TTL 10 分钟）→ `AiServiceClient.diagnoseStream` 用 `bodyToFlux(ServerSentEvent)` 透传 ai-service 的诊断流，`doFinally` 释放锁。验收：事件名（step/chunk/patch/done）无损透传；并发第二条 409；锁跑时在 Redis、跑完自动消失。

踩坑与备忘：

- SSE 走 Spring MVC 异步请求，默认约 30 秒超时会掐断 LLM 流——`spring.mvc.async.request-timeout: 300000` 必配。
- 这个场景不能用 `synchronized` 顶分布式锁：跨进程失灵、锁的生命周期（方法调用期）罩不住流（return 后还在跑）、阻塞排队会吃满线程池。
- LLM 生成的 patch 偶发 `<TBD-line>` 之类占位符（模型没把握时的自造占位），提示词可再收紧；非阻塞，留待调优。
- 「Port already in use」先查占用者再动手（`Get-NetTCPConnection -State Listen`），本项目多次被幽灵进程占坑。
- 上游 SSE 帧 `event: chunk` 经 Spring 重发后变 `event:chunk`（少个空格），SSE 规范允许（值前单个空格会被剥掉），客户端解析无影响。

## 第 11 步记录

已完成。`apps/web-console`（Vite + React19 + TS + axios + echarts）：

- `src/apis/api.ts`：axios 实例 + `fetchIssues` / `fetchErrorTrend` / `fetchVitals`。
- `src/component/`：`Overview`（LCP/INP/CLS P75 指标卡 + 24h 错误柱状图）、`IssueList`（状态筛选 + 次数/人数/时间排序）、`Chart`（ECharts 的 React 封装）、`MetricCard`。
- Java 侧补了 `ObsPerfMetricMapper.vitals` 的 INP/CLS P75（`percentile_cont`）。

验收：指标卡三档上色（LCP 776ms 绿、INP 1032ms 红、CLS 0.005 绿）；趋势图 3 根柱（2/4/1）；筛选与排序交互正常。

踩坑与备忘：

- Vite 的 `tsconfig`（`noUnusedLocals`）和 `eslint.config.js`（`@typescript-eslint/no-unused-vars`）是两套独立检查，静音要各关各的。
- **源码分叉事故**：代码曾同时存在 `src/` 顶层与 `src/component/`+`src/apis/` 两套，`App.tsx` 指向一套、人改另一套，页面毫无反应。排查「改了没变化」先核对**被 import 的那份**是谁。顶层的重复副本仍待清理（或删除后 commit 固化结构）。
- 重要改动及时 commit（web-console 曾整批丢过未提交的源码）。

## 第 12 步记录

已完成。Issue 详情页：`IssueDetailView`（antd Descriptions + Timeline）+ `SourceViewer`（`@monaco-editor/react`，read-only 展示 `resolvedFrames.snippet`）。要点：

- 片段是「报错行 ±15 行」截取，片段第 1 行 = 原文件 `max(1, line-15)` 行；Monaco 的 `lineNumbers` 回调加偏移显示真实行号，`deltaDecorations` 给报错行打红条。
- 面包屑时间线按 `ts` 升序，按 type（click/route/http）上色；空数据给空态提示。
- 期间整体 UI 升级 antd 6 + Less（Layout/Statistic/Table/Timeline/Descriptions/Table 自带排序筛选替代手写逻辑；Less 变量与嵌套见 `index.less`/`App.less`/`IssueDetail.less`）。
- 踩坑：源码曾按 `src/` 与 `src/component/`+`src/apis/` 分叉成两套（改的没被引用）；顶层残留副本还弄挂过 tsc（引用已删的 `./api`），已清。Monaco 显示路径头（`file:line:column`）是验收后补的——单帧时原设计没地方显示路径。

## 第 13 步记录

已完成。AI 诊断面板：`AiDiagnosis`（antd Steps 进度 + Markdown 报告 + 补丁区）+ `diagnoseStream`（fetch + ReadableStream 手解 SSE，含半帧缓冲）+ `DiffView`（unified diff 解析成「修改前/修改后」喂 Monaco DiffEditor，多文件补丁出多个对照框）。踩坑：react-markdown 不接受 `className`（需外包 div）；流式接口补发 `result` 事件（analysis/suggestion 直接给，不让前端从 chunk 碎片拼 JSON）。

## 第 14 步记录

已完成，MVP 收官：

- **全套 Compose**：三个 Dockerfile（java 多阶段 Maven / ai-service uv / web-console pnpm→nginx）+ compose 五服务，`docker-compose up -d --build` 一键起；卷名沿用 `pgdata`/`redisdata` 保住测试数据。
- **demo-shop 靶场**：8 个触发式案例（崩溃 3 / 竞态 1 / 时间线 2 / 性能 2）；`pnpm build` 生产构建验证通过——`.map` 上传进 `obs_release_sourcemap` 并从 dist 删除，`pnpm preview`（4173）出压缩堆栈走完整还原链路。
- **README**：根目录含 mermaid 架构图、一键/分步启动、验收清单与设计取舍。
- Java 单测按用户决定不补（现有 6 个绿灯为准）。

踩坑与备忘：

- 容器内 Maven 直连 Central 龟速且 DNS 偶发抖动 → `maven-settings.xml` 配阿里云镜像源打进镜像。
- `pyproject.toml` 的 `readme = "README.md"` 构建时要读取——Dockerfile COPY 清单漏了它会 build fail。
- CORS 原只放行 5173，打包预览 4173 会被拦 → 放宽为 `allowedOriginPatterns("http://localhost:*", ...)`；demo-shop 的 `package.json` 曾缺 `preview` 脚本。
- 长构建（镜像/依赖下载）应在用户终端或后台跑，不该占着对话干等。

## 设计文档

| 文件 | 内容 |
| :--- | :--- |
| `docs/01-architecture-and-tech-stack.md` | 架构、模块边界、两条主链路 |
| `docs/02-database-and-api-spec.md` | 表结构、Redis、接口契约 |
| `docs/03-module-implementation-guide.md` | SDK、插件、Java、LangGraph 实现要点 |
| `docs/04-14day-mvp-roadmap.md` | 14 天顺序与验收清单 |

## 完成一步时怎么改本文件

1. 把该步状态改成 `已完成`，在下面追加一小节「第 N 步记录」：做了什么、关键路径、怎么验收的。
2. 改「当前状态」：正在做改成无或下一步，下一步改成下一项。
3. 和代码放在同一次提交里。不要只改代码不改本文件。
