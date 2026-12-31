<script setup lang="ts">
import type { Receipt } from "../models/types";
import PriceSummary from "./PriceSummary.vue";
defineProps<{ receipt: Receipt }>();
</script>
<template>
  <section data-testid="receipt">
    <p>
      订单号：<strong data-testid="order-id">{{ receipt.id }}</strong
      >　下单时间：{{ receipt.createdAt }}
    </p>
    <p>所选优惠：{{ receipt.promotionName }}</p>
    <el-table :data="receipt.items" row-key="lineNo"
      ><el-table-column prop="lineNo" label="杯序" width="70" /><el-table-column
        prop="drinkName"
        label="饮品"
      /><el-table-column label="配料"
        ><template #default="{ row }">{{
          row.toppings.map((t: { name: string; price: number }) => `${t.name} ¥${t.price.toFixed(2)}`).join("、") || "无"
        }}</template></el-table-column
      ><el-table-column label="单价"
        ><template #default="{ row }"
          >¥{{ row.unitPrice.toFixed(2) }}</template
        ></el-table-column
      ></el-table
    >
    <PriceSummary :amounts="receipt" />
  </section>
</template>
