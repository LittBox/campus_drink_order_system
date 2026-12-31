<script setup lang="ts">
import { ref, onMounted, onUnmounted, watch } from "vue";
import { init, use, type ECharts } from "echarts/core";
import { LineChart, BarChart } from "echarts/charts";
import { GridComponent, TooltipComponent } from "echarts/components";
import { SVGRenderer } from "echarts/renderers";
import type { Point } from "./api";
use([LineChart, BarChart, GridComponent, TooltipComponent, SVGRenderer]);
const p = defineProps<{
  points: Point[];
  metric: "orders" | "cups" | "paid";
  line?: boolean;
}>();
const el = ref<HTMLElement>();
let chart: ECharts, observer: ResizeObserver;
function render() {
  const first = p.points.findIndex((v) => v.orders);
  const data = p.points.slice(
    p.points[0]?.label.includes(":") && first > 0
      ? Math.min(first, Math.max(0, p.points.length - 7))
      : 0,
  );
  chart.setOption(
    {
      animation: false,
      color: ["#07b663"],
      grid: { left: 8, right: 20, top: 34, bottom: 5, containLabel: true },
      tooltip: {
        trigger: "axis",
        valueFormatter: (n: number) =>
          p.metric === "paid" ? "¥" + n.toFixed(2) : String(n),
      },
      xAxis: {
        type: "category",
        data: data.map((v) =>
          v.label.length > 5 ? v.label.slice(5) : v.label,
        ),
        boundaryGap: !p.line,
        axisTick: { show: false },
        axisLine: { show: false },
        axisLabel: { margin: 16, color: "#707074", hideOverlap: true },
      },
      yAxis: {
        type: "value",
        minInterval: 1,
        splitNumber: 4,
        axisLabel: { color: "#707074", margin: 16 },
        splitLine: { lineStyle: { color: "#ededee" } },
      },
      series: [
        {
          type: p.line ? "line" : "bar",
          smooth: 0.32,
          barMaxWidth: 54,
          lineStyle: { width: 3 },
          symbol: "circle",
          symbolSize: 6,
          itemStyle: { borderRadius: [6, 6, 0, 0] },
          label: {
            show: data.length <= 14,
            position: "top",
            color: "#171719",
            fontWeight: "bold",
          },
          data: data.map((v) => v[p.metric]),
        },
      ],
    },
    true,
  );
}
onMounted(() => {
  chart = init(el.value!, undefined, { renderer: "svg" });
  observer = new ResizeObserver(() => chart.resize());
  observer.observe(el.value!);
  render();
});
watch(() => [p.points, p.metric], render);
onUnmounted(() => {
  observer?.disconnect();
  chart?.dispose();
});
</script>
<template><div ref="el" class="chart"></div></template>
