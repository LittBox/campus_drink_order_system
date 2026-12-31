<template>
  <h1>校园饮品订单系统</h1>
  <p class="muted">校园茶饮服务 · 第一阶段</p>
  <div class="columns">
    <el-card header="顾客点单"
      ><p>
        选择饮品、配料，逐杯加入购物车；选择优惠、撤销、确认下单及按号查询。
      </p>
      <el-button type="primary" @click="$router.push('/ordering')"
        >进入顾客点单</el-button
      ></el-card
    >
    <el-card header="店内看板"
      ><p>查看已确认订单的逐杯待制作清单与累计销量。</p>
      <el-button @click="$router.push('/dashboard')"
        >进入店内看板</el-button
      ></el-card
    >
  </div>
</template>
