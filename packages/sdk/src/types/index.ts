// 报错前的操作轨迹。三条形状用 type 区分，data 里的字段各不相同。
export type Breadcrumb =
  | {
      type: "click";
      data: { target: string; text: string };
      ts: number;
    }
  | { type: "route"; data: { from: string; to: string }; ts: number }
  | {
      type: "http";
      data: { method: string; url: string; status: number; duration: number };
      ts: number;
    };
