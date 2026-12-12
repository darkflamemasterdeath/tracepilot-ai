import { state } from "./state";

export function reportError(error: { errorType: string; message: string; stack?: string }) {
  state.queue.push({
    category: "error",
    errorType: error.errorType,
    message: error.message,
    stack: error.stack,
    pageUrl: location.href,
    occurredAt: Date.now(),
    // 拷贝一份。队列发出去之前面包屑还会变，不能共用同一个数组。
    breadcrumbs: [...state.breadcrumbs],
  });
  if (state.queue.length >= 10) flush();
}

export function flush() {
  if (!state.endpoint) return;
  // 先放性能记录，再判断队列空不空。只有指标、没有错误时也要能发出去。
  if (state.perfDirty) {
    state.queue.push({
      category: "perf",
      pageUrl: location.href,
      lcpMs: state.lcpMs,
      clsScore: state.clsScore,
      inpMs: state.inpMs,
      fpsAvg: state.fpsAvg,
      occurredAt: Date.now(),
    });
    state.perfDirty = false;
  }
  if (state.queue.length === 0) return;

  const events = state.queue.splice(0);
  // sendBeacon 不能加请求头，appKey 只能放在查询参数里。
  const url =
    state.endpoint +
    (state.endpoint.includes("?") ? "&" : "?") +
    "appKey=" +
    encodeURIComponent(state.appKey);
  const blob = new Blob([JSON.stringify({ release: state.release, sessionId: state.sessionId, events })], {
    type: "application/json",
  });
  const accepted = navigator.sendBeacon(url, blob);
  // false 表示浏览器没接住。改用 fetch 时，地址包含 endpoint，不会被 wrapFetch 再记成面包屑。
  if (!accepted) {
    fetch(url, { method: "POST", body: blob, keepalive: true });
  }
}
