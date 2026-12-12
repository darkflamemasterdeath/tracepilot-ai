import axios from "axios";
const BASE = "http://localhost:8080/api/v1";
const api = axios.create({
  baseURL: BASE,
  timeout: 10_000,
});

// —— 登录态与当前项目（localStorage 持久化，刷新不丢）——
export const getToken = () => localStorage.getItem("token");
export const getUsername = () => localStorage.getItem("username") ?? "";
// 没选中项目时返回空串——调用方应先走「新建项目」，不许拿兜底值瞎请求
export const getAppKey = () => localStorage.getItem("appKey") ?? "";
export const setAppKey = (key: string) => localStorage.setItem("appKey", key);

export function logout() {
  localStorage.removeItem("token");
  localStorage.removeItem("username");
  // appKey 属于账号会话的一部分：不清理的话换账号会揣着别人的项目继续查
  localStorage.removeItem("appKey");
}

// 所有请求自动带登录令牌
api.interceptors.request.use((config) => {
  const token = getToken();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// 令牌失效（401）→ 清登录态回登录页；登录接口自身的 401 是密码错误，不触发
api.interceptors.response.use(
  (resp) => resp,
  (error) => {
    if (
      error.response?.status === 401 &&
      !String(error.config?.url ?? "").includes("/auth/login")
    ) {
      logout();
      window.location.reload();
    }
    return Promise.reject(error);
  }
);

function storeSession(data: { token: string; username: string }) {
  localStorage.setItem("token", data.token);
  localStorage.setItem("username", data.username);
}

export async function login(username: string, password: string): Promise<void> {
  const resp = await api.post<{ token: string; username: string }>("/auth/login", {
    username,
    password,
  });
  storeSession(resp.data);
}

// 注册即登录：后端建号后直接签发令牌，返回结构与 login 一致
export async function register(username: string, password: string): Promise<void> {
  const resp = await api.post<{ token: string; username: string }>("/auth/register", {
    username,
    password,
  });
  storeSession(resp.data);
}

export interface ProjectItem {
  id: number;
  name: string;
  appKey: string;
}

export async function fetchProjects(): Promise<ProjectItem[]> {
  const resp = await api.get<ProjectItem[]>("/projects");
  return resp.data;
}

export interface CreatedProject {
  id: number;
  name: string;
  appKey: string;
  appSecret: string; // 只在创建响应里出现这一次
}

export async function createProject(name: string): Promise<CreatedProject> {
  const resp = await api.post<CreatedProject>("/projects", { name });
  return resp.data;
}

export async function resolveIssue(id: number, note: string): Promise<void> {
  await api.post(`/issues/${id}/resolve`, null, {
    params: { appKey: getAppKey(), note },
  });
}
export interface Vitals {
  p75Lcp: number | null;
  p95Lcp: number | null;
  p75Inp: number | null;
  p75Cls: number | null;
}

export interface IssueItem {
  id: number;
  errorType: string;
  errorMessage: string;
  culprit: string | null;
  occurrenceCount: number;
  affectedUsers: number;
  status: string;
  lastSeenAt: string;
}

export interface IssuePage {
  total: number;
  items: IssueItem[];
}

export interface IssueQuery {
  start?: number; // epoch 毫秒，按 lastSeenAt 过滤
  end?: number;
  page?: number;
  pageSize?: number;
}

export async function fetchIssues(query: IssueQuery = {}): Promise<IssuePage> {
  const resp = await api.get<IssuePage>("/issues", {
    params: { appKey: getAppKey(), ...query },
  });
  return resp.data;
}

export interface HourlyCount {
  hour: string; // ISO 时间串
  count: number;
}

export async function fetchErrorTrend(): Promise<HourlyCount[]> {
  const resp = await api.get<HourlyCount[]>("/metrics/errors", {
    params: { appKey: getAppKey() },
  });
  return resp.data;
}

export async function fetchVitals(): Promise<Vitals> {
  const resp = await api.get<Vitals>("/metrics/vitals", {
    params: { appKey: getAppKey() },
  });
  return resp.data;
}

export interface ResolvedFrame {
  fileName: string;
  line: number;
  column: number;
  snippet: string;
}

export interface Breadcrumb {
  type: "click" | "route" | "http";
  data: Record<string, string | number>;
  ts: number;
}

export interface IssueDetail {
  id: number;
  errorType: string;
  errorMessage: string;
  culprit: string | null;
  occurrenceCount: number;
  affectedUsers: number;
  status: string;
  rawStack: string | null;
  resolvedFrames: ResolvedFrame[];
  breadcrumbs: Breadcrumb[];
}

export async function fetchIssueDetail(id: number): Promise<IssueDetail> {
  // Java 把 resolvedFrames/breadcrumbs 存成 JSON 字符串，取回来要解析成对象
  const resp = await api.get<
    Omit<IssueDetail, "resolvedFrames" | "breadcrumbs"> & {
      resolvedFrames: string;
      breadcrumbs: string;
    }
  >(`/issues/${id}`, { params: { appKey: getAppKey() } });
  const raw = resp.data;
  return {
    ...raw,
    resolvedFrames: JSON.parse(raw.resolvedFrames || "[]"),
    breadcrumbs: JSON.parse(raw.breadcrumbs || "[]"),
  };
}

export interface SimilarIssue {
  id: number;
  error_type: string;
  error_message: string;
  resolution_note: string | null;
  status: string;
  score: number;
}

export type DiagnoseEvent =
  | { type: "step"; node: string }
  | { type: "similar_issues"; items: SimilarIssue[] }
  | { type: "chunk"; text: string }
  | { type: "result"; analysis: string; suggestion: string; confidence: string }
  | { type: "patch"; patch: string }
  | { type: "done" }
  | { type: "error"; message: string };

export interface DiagnosisRecord {
  id: number;
  status: string;
  root_cause: string;
  suggestion: string;
  confidence: string;
  suggested_patch: string;
  similar_issue_ids: number[] | null;
  latency_ms: number | null;
  created_at: string | null;
}

export async function fetchDiagnoses(issueId: number): Promise<DiagnosisRecord[]> {
  const resp = await api.get<DiagnosisRecord[]>(`/issues/${issueId}/diagnoses`, {
    params: { appKey: getAppKey() },
  });
  return resp.data;
}

export async function diagnoseStream(
  id: number,
  onEvent: (e: DiagnoseEvent) => void,
): Promise<void> {
  const token = getToken();
  const resp = await fetch(`${BASE}/issues/${id}/diagnose?appKey=${getAppKey()}`, {
    method: "POST",
    headers: {
      Accept: "text/event-stream",
      // 这条走原生 fetch（SSE 读流），axios 拦截器帮不上，令牌手动带上
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
  });
  if (resp.status === 409) throw new Error("已有诊断在进行中，请稍后再试");
  if (!resp.ok || !resp.body)
    throw new Error(`诊断请求失败: HTTP ${resp.status}`);

  const reader = resp.body.getReader();
  const decoder = new TextDecoder();
  let buffer = "";

  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    // SSE 帧以空行分隔；最后一段可能只到了半帧，留在 buffer 里等下一批字节
    const frames = buffer.split("\n\n");
    buffer = frames.pop() ?? "";
    for (const frame of frames) {
      let event = "message";
      let data = "";
      for (const line of frame.split("\n")) {
        // 注意：经 Java 透传后是 "event:chunk"（无空格），slice+trim 两种都兼容
        if (line.startsWith("event:")) event = line.slice(6).trim();
        else if (line.startsWith("data:")) data += line.slice(5).trim();
      }
      if (data) onEvent({ type: event, ...JSON.parse(data) } as DiagnoseEvent);
    }
  }
}
