<script setup lang="ts">
import { ref, computed } from "vue";
import { CalendarDays, Download } from "lucide-vue-next";
import { api, useLoad, today, notify, type Report } from "./api";
import { picture, money } from "./common";
import Metrics from "./Metrics.vue";
import Chart from "./Chart.vue";
const options = { paid: "实收金额", orders: "订单数", cups: "销量" } as const;
const metric = ref<keyof typeof options>("cups");
const days = ref(1),
  from = ref(today()),
  to = ref(today()),
  report = ref<Report>(),
  asc = ref(false);
const { load, loading } = useLoad(
  () => {
    if (days.value) {
      from.value = today(1 - days.value);
      to.value = today();
    }
    return api.sales(from.value, to.value);
  },
  (r) => (report.value = r),
);
function select(n: number) {
  days.value = n;
  if (n) {
    from.value = today(1 - n);
    to.value = today();
    reload();
  }
}
function reload() {
  if (!from.value || !to.value || from.value > to.value)
    return notify("请选择有效日期");
  report.value = undefined;
  load();
}
const products = computed(() =>
  [...(report.value?.products || [])].sort((a, b) =>
    asc.value ? a.cups - b.cups : b.cups - a.cups,
  ),
);
function download() {
  const data = report.value;
  if (!data) return;
  const rows = [
    [
      "统计开始",
      "统计结束",
      "实收金额",
      "支付订单数",
      "饮品销量",
      "平均每单实收",
    ],
    [
      from.value,
      to.value,
      data.total.paid,
      data.total.orders,
      data.total.cups,
      data.average,
    ],
    [],
    ["时间", "实收金额", "订单数", "杯数"],
    ...data.points.map((v) => [v.label, v.paid, v.orders, v.cups]),
    [],
    ["饮品", "分类", "杯数", "销量占比"],
    ...products.value.map((v) => [
      v.name,
      v.category,
      v.cups,
      ((100 * v.cups) / data.total.cups).toFixed(2) + "%",
    ]),
  ];
  const csv = rows
    .map((row) =>
      row
        .map(
          (v) =>
            '"' +
            String(v ?? "")
              .replace(/^([\s]*[=+@-])/, "'$1")
              .replaceAll('"', '""') +
            '"',
        )
        .join(","),
    )
    .join("\r\n");
  const a = document.createElement("a");
  a.href = URL.createObjectURL(
    new Blob(["\ufeff", csv], { type: "text/csv;charset=utf-8" }),
  );
  a.download = "销售统计_" + from.value + "_" + to.value + ".csv";
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}
</script>
<template>
  <div class="tools">
    <div class="seg">
      <button
        v-for="i in [1, 7, 30]"
        :key="i"
        :class="{ on: days === i }"
        @click="select(i)"
      >
        {{ i === 1 ? "今日" : "近 " + i + " 天" }}
      </button>
    </div>
    <button @click="select(0)"><CalendarDays :size="18" />自定义日期</button>
    <button
      class="outline push"
      :disabled="!report || loading"
      @click="download"
    >
      <Download :size="18" />导出报表
    </button>
  </div>
  <form v-if="!days" class="tools range" @submit.prevent="reload">
    <input
      required
      type="date"
      v-model="from"
      :max="to"
      @change="report = undefined"
    />至<input
      required
      type="date"
      v-model="to"
      :min="from"
      :max="today()"
      @change="report = undefined"
    /><button class="outline">查询</button>
  </form>
  <template v-if="report">
    <Metrics
      :values="[
        ['实收金额', money(report.total.paid)],
        ['支付订单数', report.total.orders],
        ['饮品销量（杯）', report.total.cups],
        ['平均每单实收', money(report.average)],
      ]"
    />
    <div class="panel">
      <div class="row">
        <h3>{{ from === to ? "分时" : "每日" }}{{ options[metric] }}</h3>
        <small
          >单位 /
          {{
            metric === "paid" ? "元" : metric === "orders" ? "单" : "杯"
          }}</small
        >
        <div class="seg switchMetric">
          <button
            v-for="(name, k) in options"
            :key="k"
            :class="{ on: metric === k }"
            @click="metric = k"
          >
            {{ name }}
          </button>
        </div>
      </div>
      <Chart :points="report.points" :metric="metric" />
    </div>
    <div class="heading row">
      <h2>饮品销量明细</h2>
      <small>按支付时间统计，含制作中及待取餐订单</small>
    </div>
    <table>
      <thead>
        <tr>
          <th>饮品名称</th>
          <th>分类</th>
          <th>
            <button @click="asc = !asc">销量（杯）{{ asc ? "↑" : "↓" }}</button>
          </th>
          <th>销量占比</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="d in products" :key="d.name + d.category">
          <td>
            <div class="inline">
              <img :src="picture(d.drinkId, d.image)" alt="" /><b>{{
                d.name
              }}</b>
            </div>
          </td>
          <td>{{ d.category || "其他" }}</td>
          <td>
            <b>{{ d.cups }}</b>
          </td>
          <td>
            <progress :value="d.cups" :max="report.total.cups" />{{
              ((100 * d.cups) / report.total.cups)
                .toFixed(1)
                .replace(/\.0$/, "")
            }}%
          </td>
        </tr>
      </tbody>
    </table>
    <p v-if="!products.length" class="empty">该时段暂无已支付订单</p></template
  >
</template>
