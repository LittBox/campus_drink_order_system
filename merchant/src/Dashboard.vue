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
  type Product,
} from "./api";
import Chart from "./Chart.vue";
import Metrics from "./Metrics.vue";
const q = ref<Row[]>([]),
  stats = ref<Report>(),
  products = ref<Product[]>([]);
const total = computed(() => products.value.reduce((n, p) => n + p.cups, 0));
const count = (s: string) => q.value.filter((x) => x.order.stage === s).length;
useLoad(
  () => Promise.all([api.sales(), api.rows({ open: true }), api.cumulative()]),
  ([a, b, c]) => {
    stats.value = a;
    q.value = b;
    products.value = c;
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
        <div v-for="d in products" :key="d.name + d.category">
          <div class="row">
            <span>{{ d.name }}</span><b>{{ d.cups }} 杯</b
            ><small>{{ Math.round((d.cups / total) * 100) }}%</small>
          </div>
          <progress :value="d.cups" :max="total" />
        </div>
        <p v-if="!total">暂无已支付订单</p>
      </div>
    </div>
  </div>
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
