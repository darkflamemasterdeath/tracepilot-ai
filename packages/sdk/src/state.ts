import { Breadcrumb } from "./types";

// 各文件共用的一份数据。放在对象上，是因为别的文件 import 来的 let 不能再赋值。
export const state = {
  queue: [] as Array<Record<string, unknown>>,
  breadcrumbs: [] as Breadcrumb[],
  // SDK 自己记住的上一页。pushState 执行完 location 已经是新地址，旧地址只能从这里拿。
  currentUrl: location.pathname + location.search + location.hash,
  appKey: "",
  release: "",
  endpoint: "",
  sessionId: "",
  // 只留最新成绩。观察器会多次回调，真正入队发生在 flush。
  lcpMs: undefined as number | undefined,
  clsScore: 0,
  inpMs: 0,
  // true 表示上面的成绩改过、还没发出去。避免每 2 秒把同一组数再发一遍。
  perfDirty: false,
  fpsAvg: undefined as number | undefined,
  frameCount: 0,
  lastSample: 0,
};
