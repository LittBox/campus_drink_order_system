<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from "vue";
import {
  ChevronLeft,
  ChevronRight,
  Undo2,
  Redo2,
  Check,
  ShoppingBag,
  MoreHorizontal,
  RefreshCw,
} from "lucide-vue-next";
import { useOrdering } from "./composables/useOrdering";
import { picture, money, stages } from "./common";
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
  load,
  add,
  remove,
  undo,
  redo,
  promotion,
  confirm,
  query,
} = useOrdering();
const page = ref<"menu" | "cart" | "receipt">("menu");
const dialog = ref<HTMLDialogElement>();
const active = computed(() =>
  menu.value?.drinks.find((x) => x.id === drinkId.value),
);
const subtotal = computed(
  () =>
    (active.value?.price || 0) +
    (menu.value?.toppings || []).reduce(
      (n, x) => n + (toppingIds.value.includes(x.id) ? x.price : 0),
      0,
    ),
);
function toggle(id: number) {
  toppingIds.value = toppingIds.value.includes(id)
    ? toppingIds.value.filter((i) => i !== id)
    : [...toppingIds.value, id];
}
let timer: number;
function toast(s: string) {
  window.clearTimeout(timer);
  info.value = s;
  timer = window.setTimeout(() => (info.value = ""), 1900);
}
async function addOne() {
  if (busy.value) return;
  await add();
  if (!error.value) {
    toast("已加入购物车");
  } else if (error.value === "选项无效") {
    await load();
    toast("菜单已更新，请重新选择");
  }
}
async function pay() {
  if (busy.value) return;
  clearTimeout(timer);
  await confirm();
  if (info.value === "下单成功" && receipt.value) {
    page.value = "receipt";
    info.value = "";
    toppingIds.value = [];
    sessionStorage.setItem("lastOrder", receipt.value.id);
  }
}
async function lookup() {
  if (busy.value) return;
  clearTimeout(timer);
  await query();
  if (info.value === "查询成功") {
    page.value = "receipt";
    info.value = "";
    dialog.value?.close();
  }
}
function refreshReceipt() {
  if (!receipt.value) return;
  orderNo.value = receipt.value.id;
  return lookup();
}
function showSearch() {
  error.value = "";
  orderNo.value =
    receipt.value?.id || sessionStorage.getItem("lastOrder") || "";
  dialog.value?.showModal();
}
function home() {
  page.value = "menu";
  error.value = "";
  load();
}
watch(page, () => {
  window.scrollTo(0, 0);
  info.value = "";
});
const poll = window.setInterval(() => {
  if (!busy.value && !document.hidden && !dialog.value?.open && !error.value) {
    if (page.value === "receipt" && receipt.value && !["DONE", "EXPIRED"].includes(receipt.value.stage)) {
      refreshReceipt();
    }
    if (page.value === "menu") load();
  }
}, 15000);
onUnmounted(() => {
  clearInterval(poll);
  clearTimeout(timer);
});
</script>
<template>
  <main :aria-busy="busy">
    <header>
      <button v-if="page !== 'menu'" aria-label="返回点单" @click="home">
        <ChevronLeft /></button
      ><b>课间茶社</b>
      <div class="capsule">
        <button aria-label="按号查询" @click="showSearch">
          <MoreHorizontal :size="21" /></button
        ><button
          aria-label="刷新"
          @click="page === 'receipt' ? refreshReceipt() : load()"
        >
          <RefreshCw :size="16" />
        </button>
      </div>
    </header>
    <div v-if="error && !dialog?.open" class="notice" role="alert">
      {{ error }} <button @click="load">刷新菜单与购物车</button>
    </div>
    <div v-if="info" class="toast" role="status">{{ info }}</div>
    <section v-if="page === 'menu' && menu && cart">
      <div class="row">
        <h1>校园店</h1>
        <button @click="showSearch">查订单 <ChevronRight :size="16" /></button>
      </div>
      <div class="row meta">
        <span><i /> 营业中　·　到店自提</span
        ><span>{{ menu.promotions.at(-1)?.name }}</span>
      </div>
      <div class="grid menu">
        <button
          v-for="d in menu.drinks"
          :key="d.id"
          :aria-pressed="d.id === drinkId"
          @click="drinkId = d.id"
        >
          <div class="photo">
            <img :src="picture(d.id, d.image)" :alt="d.name" /><em
              ><Check v-if="drinkId === d.id" :size="17"
            /></em>
          </div>
          <strong>{{ d.name }}</strong><strong>{{ money(d.price) }}</strong>
        </button>
      </div>
      <p v-if="!active">暂无上架饮品</p>
      <div v-if="menu.toppings.length" class="block">
        <div class="row">
          <h2>加点配料</h2>
          <small>{{ toppingIds.length ? '已选 ' + toppingIds.length + ' 种' : '每种限一份' }}</small>
        </div>
        <div class="grid choices">
          <button
            v-for="t in menu.toppings"
            :key="t.id"
            :aria-pressed="toppingIds.includes(t.id)"
            @click="toggle(t.id)"
          >
            <em v-if="toppingIds.includes(t.id)"><Check :size="14" /></em
            >{{ t.name }} ＋ {{ money(t.price) }}
          </button>
        </div>
      </div>
      <div class="row subtotal">
        <span>本杯小计</span><strong>{{ money(subtotal) }}</strong>
      </div>
      <footer>
        <button class="bag" @click="page = 'cart'">
          <ShoppingBag :size="28" /><sup>{{ cart.items.length }}</sup
          >购物车</button
        ><button class="primary" :disabled="!active || busy" @click="addOne">
          加入购物车
        </button>
      </footer>
    </section>
    <section v-else-if="page === 'cart' && cart && menu">
      <div class="row">
        <h1>购物车</h1>
        <div class="actions">
          <button :disabled="busy" @click="undo">
            <Undo2 />撤销</button
          ><button :disabled="!cart.canRedo || busy" @click="redo">
            <Redo2 />重做
          </button>
        </div>
      </div>
      <p class="meta">校园店　·　到店自提　·　{{ cart.items.length }} 杯</p>
      <div v-if="!cart.items.length" class="empty">
        购物车是空的 <button @click="home">去选饮品</button>
      </div>
      <div class="item cart-item" v-for="c in cart.items" :key="c.cupId">
        <span class="cup-line" :aria-label="'杯序 ' + c.lineNo">{{ c.lineNo }}</span>
        <img
          :src="
            picture(
              c.drinkId,
              menu.drinks.find((d) => d.id === c.drinkId)?.image,
            )
          "
          alt=""
        />
        <div>
          <div class="row">
            <strong>#{{ c.cupId }} {{ c.drinkName }}</strong><b>{{ money(c.unitPrice) }}</b>
          </div>
          <div class="row">
            <small>{{ c.toppingNames.join("、") || "无" }}</small><button
              :disabled="busy"
              @click="remove(c.cupId)"
            >
              移除
            </button>
          </div>
        </div>
      </div>
      <div class="block">
        <h2>选择优惠</h2>
        <div class="grid choices">
          <button
            v-for="p in [...menu.promotions].reverse()"
            :key="p.id"
            :disabled="busy"
            :aria-pressed="p.id === cart.promotionId"
            @click="promotion(p.id)"
          >
            <em v-if="p.id === cart.promotionId"><Check :size="14" /></em
            >{{ p.name }}
          </button>
        </div>
      </div>
      <div class="row amount">
        <span>商品合计</span>{{ money(cart.originalPaid) }}
      </div>
      <div class="row amount">
        <span>{{ cart.promotionName }}</span>− {{ money(cart.discount) }}
      </div>
      <p class="hint">确认下单即完成模拟支付</p>
      <footer>
        <div class="due">
          <small>应付金额</small><strong>{{ money(cart.actualPaid) }}</strong>
        </div>
        <button
          class="primary"
          :disabled="busy"
          @click="pay"
        >
          确认下单
        </button>
      </footer>
    </section>
    <section v-else-if="page === 'receipt' && receipt">
      <div class="success">
        <em><Check :size="33" /></em>
        <h2>{{ receipt.stage === "EXPIRED" ? "订单已过期" : "支付成功" }}</h2>
        <div class="number">#{{ receipt.id }}</div>
        <p v-if="receipt.stage === 'EXPIRED'">已过取餐时间，如需帮助请联系门店</p>
        <p v-else>
          {{ stages[receipt.stage] }} ·
          {{
            receipt.stage === "DONE"
              ? "已取餐，感谢惠顾"
              : receipt.stage === "READY"
                ? "请凭订单号取餐"
                : "请留意叫号，凭订单号取餐"
          }}
        </p>
      </div>
      <div class="row block">
        <strong>校园店 · 自提</strong
        ><small
          >{{ receipt.createdAt.slice(5, 16).replace("T", " ") }} 下单</small
        >
      </div>
      <div v-for="c in receipt.items" :key="c.id" class="item">
        <img :src="picture(c.drinkId, c.image)" alt="" />
        <div>
          <div class="row">
            <strong>{{ c.drinkName }}</strong><b>{{ money(c.unitPrice) }}</b>
          </div>
          <small>{{ c.toppingNames.join("、") || "无" }}</small>
        </div>
      </div>
      <div class="row amount">
        <span>商品合计</span>{{ money(receipt.originalPaid) }}
      </div>
      <div class="row amount">
        <span>优惠方式</span>{{ receipt.promotionName }}
      </div>
      <div class="row amount">
        <span>优惠金额</span>−{{ money(receipt.discount) }}
      </div>
      <div class="row block">
        应付金额<strong>{{ money(receipt.actualPaid) }}</strong>
      </div>
      <footer>
        <button class="secondary" @click="showSearch">查看订单</button
        ><button class="primary" @click="home">继续点单</button>
      </footer>
    </section>
    <p v-else-if="busy" class="empty">加载中…</p>
    <dialog ref="dialog" @close="error = ''">
      <form @submit.prevent="lookup">
        <h2>查询订单</h2>
        <input

          inputmode="numeric"
          pattern="[0-9]+"
          v-model.trim="orderNo"
          placeholder="请输入订单号"
        />
        <p v-if="error">{{ error }}</p>
        <div class="actions">
          <button type="button" @click="dialog?.close()">取消</button
          ><button class="primary" :disabled="busy">查询</button>
        </div>
      </form>
    </dialog>
  </main>
</template>
