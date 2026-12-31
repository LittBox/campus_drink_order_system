import axios from "axios";
import { ref, onMounted, onUnmounted, watch } from "vue";
export type Stage = "PENDING" | "MAKING" | "READY" | "DONE" | "EXPIRED";
export interface Item {
  drinkName: string;
  unitPrice: number;
  drinkId: number;
  image?: string;
  toppingList: string;
}
export interface Row {
  order: {
    stage: Stage;
    id: number;
    actualPaid: number;
    discount: number;
    originalPaid: number;
    promotionName: string;
    createdAt: string;
  };
  items: Item[];
}
export interface DashboardStats {
  pendingOrderItems: {
    orderNo: number;
    lineNo: number;
    drinkName: string;
    toppingList: string;
  }[];
  drinkSales: { drinkName: string; sales: number }[];
}
export interface Product {
  name: string;
  drinkId: number;
  category: string;
  image?: string;
  cups: number;
}
export interface Point {
  label: string;
  orders: number;
  paid: number;
  cups: number;
}
export interface Report {
  total: Point;
  points: Point[];
  average: number;
  products: Product[];
}
export interface Stock {
  id?: number;
  name: string;
  category?: string;
  image?: string;
  basePrice?: number;
  price?: number;
  status: number;
}
export type Kind = "drinks" | "toppings";
export const key = ref(sessionStorage.getItem("staffKey") || "");
export const updated = ref(""),
  error = ref(""),
  refresh = ref(0),
  toast = ref("");
let timer = 0;
export function notify(text: string) {
  toast.value = text;
  clearTimeout(timer);
  timer = window.setTimeout(() => (toast.value = ""), 2000);
}
const http = axios.create({ baseURL: "/api/staff/", timeout: 15000 });
http.interceptors.request.use((c) => {
  c.headers["X-Staff-Key"] = key.value;
  return c;
});
http.interceptors.response.use(
  (r) => r,
  (e) => {
    if (e.response?.status === 401) {
      key.value = "";
      sessionStorage.removeItem("staffKey");
    }
    return Promise.reject(
      new Error(
        e.response?.data?.message || "读取失败，请检查 8080 服务后重试",
      ),
    );
  },
);
export function today(offset = 0) {
  return new Date(Date.now() + 8 * 3600000 + offset * 86400000)
    .toISOString()
    .slice(0, 10);
}
export const api = {
  menu: async () => (await http.get<Record<Kind, Stock[]>>("menu")).data,
  save: async (k: Kind, d: Stock) => (await http.post<Stock>(k, d)).data,
  image: async (file: File) => {
    const data = new FormData();
    data.append("file", file);
    return (await http.post<{ image: string }>("images", data)).data.image;
  },
  rows: async (params: Record<string, unknown>) =>
    (await http.get<Row[]>("orders", { params })).data,
  advance: async (row: Row) =>
    http.post("orders/" + row.order.id + "/advance", { from: row.order.stage }),
  sales: async (start = today(), end = today()) =>
    (await http.get<Report>("sales", { params: { start, end } })).data,
  dashboard: async () =>
    (await http.get<DashboardStats>("stats", { baseURL: "/api/dashboard/" })).data,
};
export function useLoad<T>(
  fetcher: () => Promise<T>,
  apply: (v: T) => void,
  interval = 0,
) {
  let seq = 0,
    clock = 0;
  const loading = ref(false);
  async function load() {
    const id = ++seq;
    loading.value = true;
    try {
      const result = await fetcher();
      if (id !== seq) return;
      apply(result);
      error.value = "";
      updated.value =
        today().slice(5).replace("-", " 月 ") +
        " 日 · " +
        new Date().toLocaleTimeString("zh-CN", {
          timeZone: "Asia/Shanghai",
          hour: "2-digit",
          minute: "2-digit",
          hour12: false,
        }) +
        " 更新";
    } catch (e) {
      if (id === seq) error.value = (e as Error).message;
    } finally {
      if (id === seq) loading.value = false;
    }
  }
  watch(refresh, load);
  onMounted(() => {
    load();
    if (interval)
      clock = window.setInterval(() => {
        if (!document.hidden && !loading.value) load();
      }, interval);
  });
  onUnmounted(() => {
    seq++;
    clearInterval(clock);
  });
  return { load, loading };
}
export const nextText: Record<Stage, string> = {
  PENDING: "开始制作",
  MAKING: "制作完成",
  READY: "确认取餐",
  DONE: "",
  EXPIRED: "",
};
export const saving = ref(false);
export async function advance(row: Row) {
  if (saving.value || !nextText[row.order.stage]) return;
  saving.value = true;
  try {
    await api.advance(row);
    notify(
      "#" +
        row.order.id +
        " " +
        {
          PENDING: "已开始制作",
          MAKING: "已制作完成，等待取餐",
          READY: "已确认取餐",
          DONE: "已完成",
          EXPIRED: "已过期",
        }[row.order.stage],
    );
  } catch (e) {
    notify((e as Error).message);
  } finally {
    saving.value = false;
    refresh.value++;
  }
}
