<script setup lang="ts">
import { ref, computed } from "vue";
import { ArrowRight } from "lucide-vue-next";
import { money, stages } from "./common";
import {
  api,
  advance,
  saving,
  nextText,
  useLoad,
  type Row,
  type Report,
  type DashboardStats,
} from "./api";
import Chart from "./Chart.vue";
import Metrics from "./Metrics.vue";
const q = ref<Row[]>([]),
  stats = ref<Report>(),
  dashboard = ref<DashboardStats>({ pendingOrderItems: [], drinkSales: [] });
const total = computed(() => dashboard.value.drinkSales.reduce((n, d) => n + d.sales, 0));
function toppings(raw: string) {
  return (JSON.parse(raw) as { name: string }[]).map((t) => t.name).join("、") || "无";
}
const count = (s: string) => q.value.filter((x) => x.order.stage === s).length;
useLoad(
  () => Promise.all([api.sales(), api.rows({ open: true }), api.dashboard()]),
  ([a, b, c]) => {
    stats.value = a;
    q.value = b;
    dashboard.value = c;
  },
  12000,
);
</script>
<template>
  <Metrics
    v-if="stats"
    :values="[
      ['今日实收', money(stats.total.paid)],
      ['今日订单', stats.total.orders],
      ['待制作', count('PENDING')],
      ['制作中', count('MAKING')],
    ]"
  />
  <div class="panel graphs">
    <div>
      <div class="row">
        <h3>今日下单趋势</h3>
        <small>单位 / 单</small>
      </div>
      <Chart v-if="stats" :points="stats.points" metric="orders" line />
    </div>
    <div>
      <div class="row">
        <h3>累计饮品销量</h3>
        <small>共 {{ total }} 杯</small>
      </div>
      <div class="bars">
        <div v-for="d in dashboard.drinkSales" :key="d.drinkName">
          <div class="row">
            <span>{{ d.drinkName }}</span><b>{{ d.sales }} 杯</b
            ><small>{{ total ? Math.round((d.sales / total) * 100) : 0 }}%</small>
          </div>
          <progress :value="d.sales" :max="total || 1" />
        </div>
      </div>
    </div>
  </div>
  <div class="row heading">
    <h2>待制作清单</h2>
    <small>最新订单在前</small>
  </div>
  <table v-if="dashboard.pendingOrderItems.length">
    <thead>
      <tr>
        <th>订单号</th>
        <th>购物车序号</th>
        <th>饮品名称</th>
        <th>配料</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="cup in dashboard.pendingOrderItems" :key="cup.orderNo + '-' + cup.lineNo">
        <td>#{{ cup.orderNo }}</td>
        <td>{{ cup.lineNo }}</td>
        <td>{{ cup.drinkName }}</td>
        <td>{{ toppings(cup.toppingList) }}</td>
      </tr>
    </tbody>
  </table>
  <p v-else class="empty">暂无待制作饮品</p>
  <div class="row heading">
    <h2>制作队列</h2>
    <small>按下单时间排序</small
    ><a href="#orders">全部订单 <ArrowRight :size="18" /></a>
  </div>
  <table>
    <thead>
      <tr>
        <th>订单号</th>
        <th>下单时间</th>
        <th>饮品摘要</th>
        <th>杯数</th>
        <th>制作状态</th>
        <th>操作</th>
      </tr>
    </thead>
    <tbody>
      <tr v-for="r in q" :key="r.order.id">
        <td>
          <b>#{{ r.order.id }}</b>
        </td>
        <td :title="r.order.createdAt">
          {{ r.order.createdAt.slice(11, 16) }}
        </td>
        <td class="summary">
          {{ r.items.map((i) => i.drinkName).join("、") }}
        </td>
        <td>{{ r.items.length }} 杯</td>
        <td>
          <i :class="['dot', r.order.stage]" />{{ stages[r.order.stage] }}
        </td>
        <td>
          <button class="outline" :disabled="saving" @click="advance(r)">
            {{ nextText[r.order.stage] }}</button><a
            class="detail"
            :href="'#orders/' + r.order.id"
            >详情</a
          >
        </td>
      </tr>
    </tbody>
  </table>
  <p class="empty" v-if="!q.length">暂无待处理订单</p>
</template>
