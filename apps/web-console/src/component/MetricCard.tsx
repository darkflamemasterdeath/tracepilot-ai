import { Card, Statistic } from "antd";

interface Props {
  label: string;
  value: number | null;
  unit: string;
  good: number; // ≤ 该值为绿
  poor: number; // ≥ 该值为红
  decimals?: number;
}

export default function MetricCard({ label, value, unit, good, poor, decimals = 0 }: Props) {
  // 绿/黄/红三档对应 Web Vitals 官方评价标准
  const color =
    value == null ? "#999" : value <= good ? "#3fb950" : value >= poor ? "#f85149" : "#d29922";
  return (
    <Card size="small" style={{ minWidth: 180 }}>
      <Statistic
        title={label}
        value={value ?? "—"}
        precision={value == null ? undefined : decimals}
        valueStyle={{ color, fontSize: 28 }}
        suffix={value == null ? undefined : unit}
      />
    </Card>
  );
}
