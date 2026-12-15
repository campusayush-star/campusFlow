"use client";
import { useEffect, useRef } from "react";
import * as echarts from "echarts/core";
import { BarChart, LineChart, PieChart, FunnelChart } from "echarts/charts";
import { GridComponent, TooltipComponent, LegendComponent, DatasetComponent } from "echarts/components";
import { SVGRenderer } from "echarts/renderers";

echarts.use([BarChart, LineChart, PieChart, FunnelChart, GridComponent, TooltipComponent, LegendComponent, DatasetComponent, SVGRenderer]);

/** Palette from the reference design tokens, in the order categories are used. */
export const PALETTE = ["#2856A3", "#75C9ED", "#762D45", "#7953A6", "#F3CB55", "#E99AB8", "#27845B"];

const base = {
  color: PALETTE,
  textStyle: { fontFamily: "Inter, Segoe UI, Arial, sans-serif", color: "#778397", fontSize: 10 },
  grid: { left: 8, right: 10, top: 22, bottom: 4, containLabel: true },
  tooltip: { trigger: "axis", backgroundColor: "#fff", borderColor: "#E5E9F0", textStyle: { color: "#263449", fontSize: 11 }, confine: true },
};

export function Chart({ option, height = 220, label }: { option: Record<string, unknown>; height?: number; label: string }) {
  const el = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!el.current) return;
    const chart = echarts.init(el.current, undefined, { renderer: "svg" });
    chart.setOption({ ...base, ...option, tooltip: { ...base.tooltip, ...(option.tooltip as object) } });
    const ro = new ResizeObserver(() => chart.resize());
    ro.observe(el.current);
    return () => { ro.disconnect(); chart.dispose(); };
  }, [option]);
  return <div ref={el} style={{ height, width: "100%" }} role="img" aria-label={label} />;
}

const axis = { axisLine: { lineStyle: { color: "#E5E9F0" } }, axisTick: { show: false }, axisLabel: { color: "#8b95a5", fontSize: 9 }, splitLine: { lineStyle: { color: "#EDF0F5" } } };

export function barOption(categories: string[], series: { name: string; data: number[]; color?: string }[], opts?: { horizontal?: boolean; valueFormatter?: (v: number) => string; stack?: boolean }) {
  const cat = { type: "category", data: categories, ...axis, splitLine: { show: false } };
  const val = { type: "value", ...axis, axisLabel: { ...axis.axisLabel, formatter: opts?.valueFormatter } };
  return {
    legend: series.length > 1 ? { top: 0, right: 0, itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 9, color: "#778397" } } : undefined,
    xAxis: opts?.horizontal ? val : cat,
    yAxis: opts?.horizontal ? cat : val,
    tooltip: { valueFormatter: opts?.valueFormatter },
    series: series.map((s) => ({ type: "bar", name: s.name, data: s.data, stack: opts?.stack ? "t" : undefined, barMaxWidth: 22, itemStyle: { borderRadius: opts?.horizontal ? [0, 3, 3, 0] : [3, 3, 0, 0], color: s.color } })),
  };
}

export function lineOption(categories: string[], series: { name: string; data: (number | null)[]; color?: string; area?: boolean }[], opts?: { min?: number; max?: number; valueFormatter?: (v: number) => string }) {
  return {
    legend: series.length > 1 ? { top: 0, right: 0, itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 9 } } : undefined,
    xAxis: { type: "category", data: categories, boundaryGap: false, ...axis, splitLine: { show: false } },
    yAxis: { type: "value", min: opts?.min, max: opts?.max, ...axis, axisLabel: { ...axis.axisLabel, formatter: opts?.valueFormatter } },
    tooltip: { valueFormatter: opts?.valueFormatter },
    series: series.map((s) => ({ type: "line", name: s.name, data: s.data, smooth: true, symbolSize: 5, lineStyle: { width: 2, color: s.color }, itemStyle: { color: s.color },
      areaStyle: s.area ? { color: { type: "linear", x: 0, y: 0, x2: 0, y2: 1, colorStops: [{ offset: 0, color: (s.color ?? "#2856A3") + "33" }, { offset: 1, color: (s.color ?? "#2856A3") + "05" }] } } : undefined })),
  };
}

export function donutOption(items: { name: string; value: number }[], valueFormatter?: (v: number) => string) {
  return {
    tooltip: { trigger: "item", valueFormatter },
    legend: { orient: "vertical", right: 0, top: "middle", itemWidth: 8, itemHeight: 8, textStyle: { fontSize: 9, color: "#778397" } },
    series: [{ type: "pie", radius: ["55%", "78%"], center: ["32%", "50%"], avoidLabelOverlap: true, label: { show: false }, itemStyle: { borderColor: "#fff", borderWidth: 2 }, data: items }],
  };
}
