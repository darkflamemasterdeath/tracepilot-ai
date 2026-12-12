import { useEffect, useRef } from "react";
import * as echarts from "echarts";

export default function Chart({ option }: { option: echarts.EChartsOption }) {
  const ref = useRef<HTMLDivElement>(null);
  const chartRef = useRef<echarts.ECharts | null>(null);

  // 效果一：挂载时建图、卸载时销毁——只跑一次（依赖数组为空）
  useEffect(() => {
    const chart = echarts.init(ref.current!);
    chartRef.current = chart;
    const onResize = () => chart.resize();
    window.addEventListener("resize", onResize);
    return () => {
      window.removeEventListener("resize", onResize);
      chart.dispose(); // 不销毁的话路由切走会泄漏 canvas
      chartRef.current = null;
    };
  }, []);

  // 效果二：option 变了就同步进图（数据到达后重绘）
  useEffect(() => {
    chartRef.current?.setOption(option);
  }, [option]);

  return <div ref={ref} style={{ width: "100%", height: 240 }} />;
}
