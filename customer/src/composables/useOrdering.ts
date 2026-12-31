import { ref, computed, onMounted } from "vue";
import { api, message } from "../api";
import type { Menu, Cart, Cup, Receipt } from "../models/types";
export function useOrdering() {
  const menu = ref<Menu | null>(null),
    cart = ref<Cart | null>(null),
    receipt = ref<Receipt | null>(null);
  const drinkId = ref<number | null>(null),
    toppingIds = ref<number[]>([]),
    orderNo = ref("");
  const busy = ref(false),
    error = ref(""),
    info = ref("");
  const ready = computed(() => !!menu.value && !!cart.value);
  async function run(fn: () => Promise<void>) {
    if (busy.value) return;
    busy.value = true;
    error.value = "";
    info.value = "";
    try {
      await fn();
    } catch (e) {
      error.value = message(e);
    } finally {
      busy.value = false;
    }
  }
  function selectCup(cup: Cup) {
    drinkId.value = cup.drinkId;
    toppingIds.value = [...cup.toppingIds];
  }
  async function load() {
    await run(async () => {
      const [m, c] = await Promise.all([api.menu(), api.cart()]);
      // 仅首次加载恢复末杯配方，定时刷新不覆盖正在编辑的选项。
      const last = c.items.at(-1);
      if (!menu.value && last) selectCup(last);
      menu.value = m;
      cart.value = c;
      if (!m.drinks.some((d) => d.id === drinkId.value))
        drinkId.value =
          m.drinks.find((d) => d.name === "原味奶茶")?.id ??
          m.drinks[0]?.id ??
          null;
      toppingIds.value = toppingIds.value.filter((id) =>
        m.toppings.some((t) => t.id === id),
      );
    });
  }
  async function add() {
    await run(async () => {
      if (drinkId.value === null) throw Error("选项无效");
      cart.value = await api.add({
        drinkId: drinkId.value,
        toppingIds: [...toppingIds.value],
      });
      const added = cart.value.items.at(-1);
      if (added) selectCup(added);
    });
  }
  async function remove(id: number) {
    await run(async () => {
      cart.value = await api.remove(id);
    });
  }
  async function undo() {
    await run(async () => {
      cart.value = await api.undo();
    });
  }
  async function promotion(id: number) {
    await run(async () => {
      cart.value = await api.promotion(id);
    });
  }
  async function confirm() {
    await run(async () => {
      if (!cart.value?.items.length) throw Error("请先加入饮品");
      const r = await api.confirm(cart.value.revision);
      receipt.value = r;
      orderNo.value = r.id;
      info.value = "下单成功";
      cart.value = null;
      try {
        cart.value = await api.cart();
      } catch (e) {
        error.value = "订单已保存，请勿重复下单。购物车刷新失败：" + message(e);
      }
    });
  }
  async function query() {
    await run(async () => {
      if (!orderNo.value.trim()) throw Error("请输入订单号");
      receipt.value = await api.order(orderNo.value.trim());
      info.value = "查询成功";
    });
  }
  onMounted(load);
  return {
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
    redo: () =>
      run(async () => {
        cart.value = await api.redo();
      }),
    promotion,
    confirm,
    query,
  };
}
