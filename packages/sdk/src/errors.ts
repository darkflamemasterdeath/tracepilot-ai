import { reportError } from "./transport";

// 只收到没被 try/catch 接住的失败。业务自己处理掉的异常不会进这里。
export function onError(event: ErrorEvent) {
  const target = event.target;
  // target 是元素：脚本或图片加载失败，没有 Error 对象。target 是 window：普通脚本异常。
  if (target instanceof HTMLElement) {
    const el = target as HTMLElement & { src?: string; href?: string };
    const message = `${el.tagName} 加载失败 ${el.src || el.href || ""}`;
    reportError({ errorType: "ResourceError", message });
    return;
  }
  reportError({
    errorType: event.error?.name ?? "Error",
    message: event.message,
    stack: event.error?.stack,
  });
}

// Promise 被拒绝且没有 catch。reason 不一定是 Error，例如 Promise.reject("超时")。
export function onRejection(event: PromiseRejectionEvent) {
  const reason = event.reason;
  if (reason instanceof Error) {
    reportError({ errorType: reason.name, message: reason.message, stack: reason.stack });
    return;
  }
  reportError({ errorType: "UnhandledRejection", message: String(reason) });
}
