import { onClick, pushRoute, wrapFetch, wrapHistory } from "./breadcrumb";
import { onError, onRejection } from "./errors";
import { observeCls, observeFps, observeInp, observeLcp } from "./metrics";
import { state } from "./state";
import { flush } from "./transport";

// 被监控页面的唯一入口。业务项目调用一次，SDK 开始采集并上报。
export function init(options: { appKey: string; release: string; endpoint: string }) {
  state.appKey = options.appKey;
  state.release = options.release;
  state.endpoint = options.endpoint;
  // 这一页打开期间不变，用来把同一次访问的事件归在一起。
  state.sessionId = crypto.randomUUID();

  setInterval(flush, 2000);
  observeFps();
  wrapFetch(options.endpoint);
  // pushState / replaceState 改地址时浏览器不发事件，必须换掉原函数才能记到站内跳转。
  wrapHistory("pushState");
  wrapHistory("replaceState");
  observeLcp();
  observeCls();
  observeInp();

  document.addEventListener("visibilitychange", () => {
    // 切走或关闭前把队列送出。重新可见时 FPS 循环已经停了，要再启动。
    if (document.visibilityState === "hidden") flush();
    if (document.visibilityState === "visible") observeFps();
  });
  window.addEventListener("pagehide", flush);
  // 第三个参数 true：资源加载失败只有捕获阶段才收得到。
  window.addEventListener("error", onError, true);
  window.addEventListener("click", onClick);
  window.addEventListener("unhandledrejection", onRejection);
  // 后退、前进不走 pushState，地址已经变完才触发这个事件。
  window.addEventListener("popstate", () => {
    pushRoute(location.pathname + location.search + location.hash);
  });
}
