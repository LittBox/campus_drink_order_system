<script setup lang="ts">
import { ref, computed } from "vue";
import { Search, X, CircleCheck } from "lucide-vue-next";
import {
  api,
  nextText,
  useLoad,
  today,
  advance,
  saving,
  type Row,
} from "./api";
import { money, price, stages, picture } from "./common";
const p = defineProps<{ number?: number }>();
const day = ref(today()),
  number = ref(""),
  filter = ref(""),
  rows = ref<Row[]>([]),
  selected = ref(p.number);
const visible = computed(() =>
  rows.value.filter((r) => !filter.value || r.order.stage === filter.value),
);
const detail = computed(() =>
  visible.value.find((r) => r.order.id === selected.value),
);
const { load, loading } = useLoad(
  async () => {
    const numberFilter = number.value.trim();
    const result = await api.rows({
      date: day.value || today(),
      number: numberFilter || undefined,
    });
    if (
      !numberFilter &&
      selected.value &&
      selected.value === p.number &&
      !result.some((x) => x.order.id === p.number)
    ) {
      const hit = await api.rows({ number: p.number });
      if (hit[0] && selected.value === p.number && !number.value) {
        day.value = hit[0].order.createdAt.slice(0, 10);
        return api.rows({ date: day.value });
      }
    }
    return result;
  },
  (r) => {
    rows.value = r;
  },
  12000,
);
function reset() {
  number.value = "";
  day.value = today();
  filter.value = "";
  selected.value = undefined;
  load();
}
function search() {
  filter.value = "";
  selected.value = Number(number.value) || undefined;
  load();
}
function toppings(raw: string) {
  return (
    (JSON.parse(raw) as { name: string }[])
      .map((t) => t.name + " × 1")
      .join("、") || "不加配料"
  );
}
</script>
<template>
  <div class="split" :class="{ closed: !detail }">
    <div>
      <form @submit.prevent="search" class="tools">
        <label class="search"
          ><button aria-label="搜索"><Search :size="19" /></button
          ><input
            v-model.trim="number"
            type="search"
            inputmode="numeric"
            pattern="[0-9]*"
            placeholder="搜索订单号"
            @search="search"
            @change="search"
        /></label>
        <input
          aria-label="订单日期"
          type="date"
          v-model="day"
          :max="today()"
          @change="
            number = '';
            search();
          "
        /><button type="button" @click="reset">重置</button>
      </form>
      <div class="tabs">
        <button
          v-for="(s, k) in { '': '全部', ...stages }"
          :key="k"
          :class="{ on: filter === k }"
          @click="filter = String(k)"
        >
          {{ s }}　{{
            k ? rows.filter((r) => r.order.stage === k).length : rows.length
          }}
        </button>
      </div>
      <table class="list">
        <thead>
          <tr>
            <th>订单号</th>
            <th>时间</th>
            <th>饮品摘要</th>
            <th>杯数</th>
            <th>状态</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="r in visible"
            :key="r.order.id"
            :class="{ chosen: selected === r.order.id }"
            tabindex="0"
            @keydown.enter="selected = r.order.id"
            @click="selected = r.order.id"
          >
            <td>
              <b>#{{ r.order.id }}</b>
            </td>
            <td>{{ r.order.createdAt.slice(11, 16) }}</td>
            <td class="summary">
              {{ r.items.map((i) => i.drinkName).join("、") }}
            </td>
            <td>{{ r.items.length }} 杯</td>
            <td>
              <i :class="['dot', r.order.stage]" />{{ stages[r.order.stage] }}
            </td>
          </tr>
        </tbody>
      </table>
      <p class="muted">
        {{
          loading
            ? "更新中…"
            : visible.length
              ? "共 " + visible.length + " 笔订单"
              : "暂无符合条件的订单"
        }}
      </p>
    </div>
    <div v-if="detail" class="panel pane">
      <div class="row">
        <h3>订单详情</h3>
        <button aria-label="关闭" @click="selected = undefined"><X /></button>
      </div>
      <div class="row big">
        <strong>#{{ detail.order.id }}</strong
        ><span
          ><i :class="['dot', detail.order.stage]" />{{
            stages[detail.order.stage]
          }}</span
        >
      </div>
      <small
        >{{
          detail.order.createdAt.slice(5, 16).replace("T", " ")
        }}
        下单　·　校园店自提</small
      >
      <hr />
      <div class="row">
        <b>饮品明细</b><small>共 {{ detail.items.length }} 杯</small>
      </div>
      <div class="row unit" v-for="(item, i) in detail.items" :key="i">
        <img :src="picture(item.drinkId, item.image)" alt="" />
        <div>
          <b>{{ item.drinkName }}</b><small>{{
            toppings(item.toppingList)
          }}</small>
        </div>
        <b>{{ price(item.unitPrice) }}</b>
      </div>
      <hr />
      <div class="row cost">
        <span>商品合计</span>{{ money(detail.order.originalPaid) }}
      </div>
      <div class="row cost">
        <span>{{ detail.order.promotionName }}</span>−
        {{ money(detail.order.discount) }}
      </div>
      <div class="row cost">
        <b>实收金额</b>
        <h2>{{ money(detail.order.actualPaid) }}</h2>
      </div>
      <small class="paid"
        ><CircleCheck :size="19" color="#07b663" /> 已支付</small
      >
      <button
        v-if="nextText[detail.order.stage]"
        class="green full"
        :disabled="saving"
        @click="advance(detail)"
      >
        {{ nextText[detail.order.stage] }}
      </button>
    </div>
  </div>
</template>
