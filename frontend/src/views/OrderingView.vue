<script setup lang="ts">
import { useOrdering } from "../composables/useOrdering";
import PriceSummary from "../components/PriceSummary.vue";
import OrderReceipt from "../components/OrderReceipt.vue";
const {
  menu,
  cart,
  receipt,
  drinkId,
  toppingIds,
  orderNo,
  busy,
  error,
  info,
  ready,
  load,
  add,
  remove,
  undo,
  promotion,
  confirm,
  query,
} = useOrdering();
</script>
<template>
  <div class="actions">
    <h1>顾客点单</h1>
    <el-button @click="load" :disabled="busy">刷新菜单与购物车</el-button>
  </div>
  <el-alert
    v-if="error"
    :title="error"
    type="error"
    :closable="false"
    show-icon
    class="notice"
    role="alert"
  />
  <el-alert
    v-if="info"
    :title="info"
    type="success"
    :closable="false"
    show-icon
    class="notice"
  />
  <div class="columns" v-loading="busy && !ready">
    <el-card header="选择饮品与配料">
      <template v-if="menu">
        <h3>基础饮品（单选）</h3>
        <el-radio-group v-model="drinkId" class="options" :disabled="busy"
          ><el-radio v-for="d in menu.drinks" :key="d.id" :value="d.id"
            >{{ d.name }} ¥{{ d.price.toFixed(2) }}</el-radio
          ></el-radio-group
        >
        <h3>配料（可多选）</h3>
        <el-checkbox-group v-model="toppingIds" class="options" :disabled="busy"
          ><el-checkbox v-for="t in menu.toppings" :key="t.id" :value="t.id"
            >{{ t.name }} +¥{{ t.price.toFixed(2) }}</el-checkbox
          ></el-checkbox-group
        >
        <el-button type="primary" :disabled="!ready || busy || drinkId === null" @click="add"
          >加入一杯</el-button
        >
      </template>
      <p v-else>菜单暂未加载</p>
    </el-card>
    <el-card header="当前购物车">
      <template v-if="cart">
        <p>
          共 <strong data-testid="cup-count">{{ cart.items.length }}</strong> 杯
        </p>
        <el-table
          :data="cart.items"
          row-key="cupId"
          empty-text="购物车为空"
          data-testid="cart-table"
        >
          <el-table-column
            type="index"
            label="杯号"
            width="70"
          /><el-table-column prop="drinkName" label="饮品" />
          <el-table-column label="配料"
            ><template #default="{ row }">{{
              row.toppingNames.join("、") || "无"
            }}</template></el-table-column
          >
          <el-table-column label="单价" width="95"
            ><template #default="{ row }"
              >¥{{ row.unitPrice.toFixed(2) }}</template
            ></el-table-column
          >
          <el-table-column label="操作" width="85"
            ><template #default="{ row }"
              ><el-button
                link
                type="danger"
                :disabled="busy"
                @click="remove(row.cupId)"
                >移除</el-button
              ></template
            ></el-table-column
          >
        </el-table>
        <el-button class="section" :disabled="busy" @click="undo"
          >撤销上一步</el-button
        >
        <p class="muted">{{ cart.canUndo ? "可撤销" : "没有可撤销的操作" }} · 当前优惠：{{ cart.promotionName }}</p>
        <h3>整单优惠</h3>
        <el-radio-group
          :model-value="cart.promotionId"
          :disabled="busy || !ready"
          @change="promotion(Number($event))"
          ><el-radio v-for="p in menu?.promotions" :key="p.id" :value="p.id">{{
            p.name
          }}</el-radio></el-radio-group
        >
        <PriceSummary :amounts="cart" />
        <el-button type="primary" :disabled="busy || !ready" @click="confirm"
          >确认下单</el-button
        >
      </template>
      <p v-else>购物车暂未加载，请刷新。</p>
    </el-card>
  </div>
  <el-card class="section" header="订单回执与查询"
    ><div class="search">
      <el-input
        v-model="orderNo"
        aria-label="订单号"
        placeholder="请输入订单号"
        :disabled="busy"
        @keyup.enter="query"
      /><el-button :disabled="busy" @click="query">查询订单</el-button>
    </div>
    <OrderReceipt v-if="receipt" :receipt="receipt" />
    <p v-else class="muted">暂无订单回执</p></el-card
  >
</template>
