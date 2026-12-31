<script setup lang="ts">
import { ref, computed, defineAsyncComponent } from "vue";
import {
  LayoutGrid,
  ReceiptText,
  CupSoda,
  ChartNoAxesColumn,
  Store,
  RefreshCw,
  LogOut,
} from "lucide-vue-next";
import { api, key, updated, refresh, error, toast } from "./api";
const nav = [
  {
    id: "dashboard",
    title: "经营概览",
    icon: LayoutGrid,
    page: defineAsyncComponent(() => import("./Dashboard.vue")),
  },
  {
    id: "orders",
    title: "订单管理",
    icon: ReceiptText,
    page: defineAsyncComponent(() => import("./Orders.vue")),
  },
  {
    id: "menu",
    title: "饮品管理",
    icon: CupSoda,
    page: defineAsyncComponent(() => import("./Catalog.vue")),
  },
  {
    id: "sales",
    title: "销售统计",
    icon: ChartNoAxesColumn,
    page: defineAsyncComponent(() => import("./Sales.vue")),
  },
];
const hash = ref(location.hash.slice(1));
window.addEventListener("hashchange", () => {
  hash.value = location.hash.slice(1);
  error.value = "";
  window.scrollTo(0, 0);
});
const current = computed(
  () => nav.find((n) => n.id === hash.value.split("/")[0]) || nav[0],
);
const code = ref(""),
  busy = ref(false),
  logged = ref(!!key.value);
async function login() {
  if (busy.value) return;
  logged.value = false;
  busy.value = true;
  key.value = code.value.trim();
  try {
    await api.menu();
    sessionStorage.setItem("staffKey", key.value);
    logged.value = true;
    code.value = "";
    error.value = "";
  } catch (e) {
    key.value = "";
    error.value = (e as Error).message;
  } finally {
    busy.value = false;
  }
}
function logout() {
  sessionStorage.removeItem("staffKey");
  key.value = "";
  logged.value = false;
  error.value = "";
}
</script>
<template>
  <div v-if="!logged || !key" class="signin">
    <form class="panel" @submit.prevent="login">
      <Store color="#07b663" :size="32" />
      <h1>课间茶社</h1>
      <p>请使用后端启动窗口显示的店员登录码。</p>
      <input
        v-model="code"
        required
        type="password"
        placeholder="店员登录码"
        autocomplete="current-password"
      />
      <p v-if="error">{{ error }}</p>
      <button class="green" :disabled="busy">进入店内管理</button>
    </form>
  </div>
  <template v-else>
    <aside>
      <h2>
        <svg viewBox="0 0 40 40" width="40">
          <path
            d="M5 36 Q-2 4 38 3 Q38 37 8 37 Q18 22 30 13 Q13 25 5 36"
            fill="#07b663"
          /></svg
        >课间茶社
      </h2>
      <div class="store"><Store />校园店<i class="dot" /></div>
      <small>门店管理</small>
      <a
        v-for="n in nav"
        :key="n.id"
        :href="'#' + n.id"
        :class="{ active: current.id === n.id }"
        ><component :is="n.icon" />{{ n.title }}</a
      >
      <button class="logout" @click="logout" title="退出登录">
        <span>林</span> 值班店员<LogOut :size="17" />
      </button>
    </aside>
    <main>
      <header>
        <h1>{{ current.title }}</h1>
        <small>{{ updated }}</small><button class="outline" @click="refresh++">
          <RefreshCw :size="17" />刷新
        </button>
      </header>
      <p v-if="error" role="alert">{{ error }}</p>
      <component
        :is="current.page"
        :key="hash"
        :number="Number(hash.split('/')[1]) || undefined"
      /></main
  ></template>
  <div v-if="toast" class="toast" role="status">{{ toast }}</div>
</template>
