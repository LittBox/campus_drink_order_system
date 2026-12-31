<script setup lang="ts">
import { useDashboard } from "../composables/useDashboard";
const { data, busy, error, load } = useDashboard();
</script>
<template>
  <div class="actions">
    <h1>店内看板</h1>
    <el-button :loading="busy" @click="load">刷新数据</el-button>
  </div>
  <el-alert
    v-if="error"
    :title="error"
    type="error"
    :closable="false"
    class="notice"
  />
  <div v-if="data" class="stack" v-loading="busy">
    <el-card header="累计销量"
      ><el-table :data="data.sales" data-testid="sales"
        ><el-table-column prop="drinkName" label="基础饮品" /><el-table-column
          prop="count"
          label="累计销量（杯）" /></el-table
    ></el-card>
    <el-card header="待制作清单"
      ><el-table
        :data="data.pending"
        empty-text="暂无待制作饮品"
        data-testid="pending"
        ><el-table-column prop="orderId" label="订单号" /><el-table-column
          prop="lineNo"
          label="杯序"
        /><el-table-column prop="drinkName" label="基础饮品" /><el-table-column
          label="配料"
          ><template #default="{ row }">{{
            row.toppingNames.join("、") || "无"
          }}</template></el-table-column
        ></el-table
      ></el-card
    >
  </div>
  <p v-else>看板暂未加载</p>
</template>
