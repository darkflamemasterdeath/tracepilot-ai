import { Breadcrumb } from "./types";
import { state } from "./state";

// 报错时只带最近 15 条。多出来的从最旧的一条丢掉。
export function pushBreadcrumb(item: Breadcrumb) {
  state.breadcrumbs.push(item);
  if (state.breadcrumbs.length > 15) state.breadcrumbs.shift();
}

export function onClick(event: MouseEvent) {
  const el = event.target;
  if (!(el instanceof Element)) return;

  const tag = el.tagName.toLowerCase();
  const className = el.getAttribute("class")?.trim().split(/\s+/)[0];
  const target = el.id ? `${tag}#${el.id}` : className ? `${tag}.${className}` : tag;
  // 用可见文字，不用 input.value。密码框强制留空。
  const text =
    el instanceof HTMLInputElement && el.type === "password"
      ? ""
      : (el.textContent ?? "").trim().replace(/\s+/g, " ").slice(0, 50);

  pushBreadcrumb({ type: "click", data: { target, text }, ts: Date.now() });
}

export function pushRoute(to: string) {
  if (to === state.currentUrl) return;
  pushBreadcrumb({
    type: "route",
    data: { from: state.currentUrl, to },
    ts: Date.now(),
  });
  state.currentUrl = to;
}

export function wrapHistory(method: "pushState" | "replaceState") {
  const original = history[method];
  history[method] = function (
    this: History,
    ...args: Parameters<History["pushState"]>
  ) {
    // apply 把原来的 this（history）和参数交回去，地址才会真的改变。
    const result = original.apply(this, args);
    pushRoute(location.pathname + location.search + location.hash);
    return result;
  };
}

export function wrapFetch(ingestEndpoint: string) {
  // bind(window)：后面用普通函数调用，this 会丢，fetch 会报 Illegal invocation。
  const original = window.fetch.bind(window);
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
    const url = input instanceof Request ? input.url : String(input);
    const method = (
      init?.method ?? (input instanceof Request ? input.method : "GET")
    ).toUpperCase();
    const started = Date.now();
    const isSelfIngest = Boolean(ingestEndpoint) && url.includes(ingestEndpoint);
    try {
      const response = await original(input, init);
      // 跳过 SDK 自己的上报。否则上报失败会再被记下来，形成死循环。
      if (!isSelfIngest) {
        pushBreadcrumb({
          type: "http",
          data: { method, url, status: response.status, duration: Date.now() - started },
          ts: Date.now(),
        });
      }
      return response;
    } catch (error) {
      if (!isSelfIngest) {
        pushBreadcrumb({
          type: "http",
          data: { method, url, status: 0, duration: Date.now() - started },
          ts: Date.now(),
        });
      }
      throw error;
    }
  };
}
