import { useEffect, useState } from "react";
import { Card, Col, Row } from "antd";
import type { EChartsOption } from "echarts";
import Chart from "./Chart";
import MetricCard from "./MetricCard";
import { fetchErrorTrend, fetchVitals, type HourlyCount, type Vitals } from "../apis/api";

export default function Overview() {
  const [trend, setTrend] = useState<HourlyCount[]>([]);
  const [vitals, setVitals] = useState<Vitals | null>(null);

  useEffect(() => {
    fetchErrorTrend().then(setTrend).catch(() => setTrend([]));
    fetchVitals().then(setVitals).catch(() => setVitals(null));
  }, []);

  // option 是纯配置对象；标题交给外层 Card。深色底的图表配色在此集中定义
  const option: EChartsOption = {
    grid: { left: 40, right: 16, top: 16, bottom: 28 },
    tooltip: { trigger: "axis" },
    xAxis: {
      type: "category",
      axisLine: { lineStyle: { color: "#2a2f3a" } },
      axisLabel: { color: "#9aa3b2" },
      axisTick: { show: false },
      data: trend.map((t) =>
        new Date(t.hour).toLocaleString("zh-CN", { hour: "2-digit", minute: "2-digit" })
      ),
    },
    yAxis: {
      type: "value",
      minInterval: 1,
      splitLine: { lineStyle: { color: "#232833" } },
      axisLabel: { color: "#9aa3b2" },
    },
    series: [
      {
        type: "bar",
        name: "错误数",
        barMaxWidth: 42,
        itemStyle: {
          // 品牌色柱 + 顶部圆角，深底上比纯色块精神
          color: "#4f8cff",
          borderRadius: [6, 6, 0, 0],
        },
        data: trend.map((t) => t.count),
      },
    ],
  };

  return (
    <>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col>
          <MetricCard label="LCP P75" value={vitals?.p75Lcp ?? null} unit="ms" good={2500} poor={4000} />
        </Col>
        <Col>
          <MetricCard label="INP P75" value={vitals?.p75Inp ?? null} unit="ms" good={200} poor={500} />
        </Col>
        <Col>
          <MetricCard label="CLS P75" value={vitals?.p75Cls ?? null} unit="" good={0.1} poor={0.25} decimals={2} />
        </Col>
      </Row>
      <Card title="错误趋势（按小时）">
        <Chart option={option} />
      </Card>
    </>
  );
}
