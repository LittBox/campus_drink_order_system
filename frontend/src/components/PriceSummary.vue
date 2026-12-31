<script setup lang="ts">
import type { Amounts } from "../models/types";
defineProps<{ amounts: Amounts }>();
</script>
<template>
  <div class="totals">
    <div>
      <span>原价合计</span
      ><strong data-testid="original-paid"
        >¥{{ amounts.originalPaid.toFixed(2) }}</strong
      >
    </div>
    <div>
      <span>优惠金额</span
      ><strong data-testid="discount-paid"
        >¥{{ amounts.discount.toFixed(2) }}</strong
      >
    </div>
    <div>
      <span>应付金额</span
      ><strong class="amount" data-testid="actual-paid"
        >¥{{ amounts.actualPaid.toFixed(2) }}</strong
      >
    </div>
  </div>
</template>
