import { state } from "./state";

function supportsEntryType(type: string): boolean {
  if (typeof PerformanceObserver === "undefined") return false;
  const supported = PerformanceObserver.supportedEntryTypes;
  return Array.isArray(supported) ? supported.includes(type) : true;
}

// LCP：这一次整页加载中，视口里最大内容块的绘制时刻。单页切换不会重新计算。
// startTime 从本次导航开始算，单位毫秒。最后一条才是当前最大的那一块。
export function observeLcp() {
  if (!supportsEntryType("largest-contentful-paint")) return;
  const observer = new PerformanceObserver((list) => {
    const entries = list.getEntries();
    const last = entries[entries.length - 1];
    if (!last) return;
    state.lcpMs = last.startTime;
    state.perfDirty = true;
  });
  observer.observe({ type: "largest-contentful-paint", buffered: true });
}

// CLS：整页意外位移分数的累加，没有单位。用户操作引起的位移（hadRecentInput）不算。
export function observeCls() {
  if (!supportsEntryType("layout-shift")) return;
  let cls = 0;
  const observer = new PerformanceObserver((list) => {
    let changed = false;
    for (const entry of list.getEntries()) {
      const shift = entry as PerformanceEntry & { value: number; hadRecentInput: boolean };
      if (shift.hadRecentInput) continue;
      cls += shift.value;
      changed = true;
    }
    if (!changed) return;
    state.clsScore = cls;
    state.perfDirty = true;
  });
  observer.observe({ type: "layout-shift", buffered: true });
}

// INP：点击或按键到下一次绘制的耗时，单位毫秒。只保留到目前为止最慢的一次。
// 请求发出后的等待不算进来。interactionId 为 0 的是鼠标移动这类非交互。
export function observeInp() {
  if (!supportsEntryType("event")) return;
  let inp = 0;
  const observer = new PerformanceObserver((list) => {
    let changed = false;
    for (const entry of list.getEntries()) {
      const timing = entry as PerformanceEntry & { duration: number; interactionId: number };
      if (!timing.interactionId) continue;
      if (timing.duration <= inp) continue;
      inp = timing.duration;
      changed = true;
    }
    if (!changed) return;
    state.inpMs = inp;
    state.perfDirty = true;
  });
  // 默认只交付大约 104ms 以上的事件，16 才能留下更快的点击。
  observer.observe({
    type: "event",
    buffered: true,
    durationThreshold: 16,
  } as PerformanceObserverInit);
}

function onFrame(now: number) {
  // 隐藏时不再预约下一帧，循环停住。重新可见时由 observeFps 再启动。
  if (document.visibilityState === "hidden") return;
  state.frameCount += 1;
  if (now - state.lastSample >= 1000) {
    // 这一窗口的帧数除以实际秒数。60 是常见刷新率，不是上限。
    state.fpsAvg = (state.frameCount * 1000) / (now - state.lastSample);
    state.frameCount = 0;
    state.lastSample = now;
    state.perfDirty = true;
  }
  requestAnimationFrame(onFrame);
}

export function observeFps() {
  state.lastSample = performance.now();
  state.frameCount = 0;
  requestAnimationFrame(onFrame);
}
