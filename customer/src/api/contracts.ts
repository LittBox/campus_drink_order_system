// Decode the supplied OpenAPI contract. No guessing IDs or defaulting missing amounts to zero.
import type {
  Menu,
  Cart,
  Cup,
  Receipt,
  Dashboard,
  ToppingSnapshot,
} from "../models/types";
type Obj = Record<string, unknown>;
function obj(v: unknown): Obj {
  if (v === null || typeof v !== "object" || Array.isArray(v))
    throw Error("接口数据格式错误：预期对象");
  return v as Obj;
}
function list(v: unknown, field: string): unknown[] {
  if (!Array.isArray(v)) throw Error("接口数组格式错误：" + field);
  return v;
}
function num(v: unknown, field: string): number {
  if (typeof v !== "number" || !Number.isFinite(v))
    throw Error("接口数字格式错误：" + field);
  return v;
}
function id(v: unknown, field: string): number {
  const n = num(v, field);
  if (!Number.isSafeInteger(n) || n <= 0)
    throw Error("接口 ID 格式错误或超出安全整数范围：" + field);
  return n;
}
function str(v: unknown, field: string): string {
  if (typeof v !== "string") throw Error("接口文本格式错误：" + field);
  return v;
}
function bool(v: unknown, field: string): boolean {
  if (typeof v !== "boolean") throw Error("接口布尔格式错误：" + field);
  return v;
}
export function unwrap(v: unknown): unknown {
  const o = obj(v);
  if (o.code !== 0 && o.code !== 200)
    throw Error(typeof o.message === "string" ? o.message : "请求失败");
  if (o.data === null || o.data === undefined) throw Error("接口未返回 data");
  return o.data;
}
export function menu(
  drinks: unknown,
  toppings: unknown,
  promotions: unknown,
): Menu {
  const option = (v: unknown) => {
    const o = obj(v);
    return { id: id(o.id, "id"), name: str(o.name, "name") };
  };
  return {
    drinks: list(drinks, "drinks").map((v) => ({
      ...option(v),
      image: obj(v).image as string | undefined,
      price: num(obj(v).basePrice, "basePrice"),
    })),
    toppings: list(toppings, "toppings").map((v) => ({
      ...option(v),
      price: num(obj(v).price, "price"),
    })),
    promotions: list(promotions, "promotions").map(option),
  };
}
function cup(v: unknown): Cup {
  const o = obj(v);
  const toppingIds = list(o.toppingIds, "toppingIds").map((x) =>
    id(x, "toppingId"),
  );
  const toppingNames = list(o.toppingNames, "toppingNames").map((x) =>
    str(x, "toppingName"),
  );
  const toppingPrices = list(o.toppingPrices, "toppingPrices").map((x) =>
    num(x, "toppingPrice"),
  );
  if (
    toppingIds.length !== toppingNames.length ||
    toppingIds.length !== toppingPrices.length
  )
    throw Error("购物车配料快照长度不一致");
  return {
    cupId: id(o.cupId, "cupId"),
    lineNo: id(o.lineNo, "lineNo"),
    drinkId: id(o.drinkId, "drinkId"),
    drinkName: str(o.drinkName, "drinkName"),
    basePrice: num(o.basePrice, "basePrice"),
    toppingIds,
    toppingNames,
    toppingPrices,
    toppingPrice: num(o.toppingPrice, "toppingPrice"),
    unitPrice: num(o.unitPrice, "unitPrice"),
  };
}
export function cart(v: unknown): Cart {
  const o = obj(v);
  return {
    items: list(o.items, "items").map(cup),
    promotionId: id(o.promotionId, "promotionId"),
    promotionName: str(o.promotionName, "promotionName"),
    originalPaid: num(o.originalTotal, "originalTotal"),
    discount: num(o.discount, "discount"),
    actualPaid: num(o.actualPaid, "actualPaid"),
    revision: o.revision as string | undefined,
    canRedo: o.canRedo === true,
    canUndo: bool(o.canUndo, "canUndo"),
  };
}
export function snapshot(v: unknown): ToppingSnapshot[] {
  const raw = str(v, "toppingList");
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw Error("订单配料快照 JSON 格式错误");
  }
  return list(parsed, "toppingList").map((v) => {
    const o = obj(v);
    return {
      id: id(o.id, "topping.id"),
      name: str(o.name, "topping.name"),
      price: num(o.price, "topping.price"),
    };
  });
}
export function receipt(v: unknown): Receipt {
  const o = obj(v);
  return {
    stage: String(o.stage || "PENDING"),
    id: String(id(o.orderNo, "orderNo")),
    createdAt: str(o.createdAt, "createdAt"),
    promotionName: str(o.promotionName, "promotionName"),
    originalPaid: num(o.originalPaid, "originalPaid"),
    discount: num(o.discount, "discount"),
    actualPaid: num(o.actualPaid, "actualPaid"),
    items: list(o.items, "items").map((v) => {
      const x = obj(v);
      const toppings = snapshot(x.toppingList);
      return {
        drinkId: x.drinkId as number,
        image: x.image as string,
        id: id(x.id, "item.id"),
        orderId: id(x.orderId, "orderId"),
        lineNo: id(x.lineNo, "lineNo"),
        drinkName: str(x.drinkName, "drinkName"),
        unitPrice: num(x.unitPrice, "unitPrice"),
        toppings,
        toppingNames: toppings.map((t) => t.name),
      };
    }),
  };
}
export function dashboard(v: unknown): Dashboard {
  const o = obj(v);
  return {
    pending: list(o.pendingOrderItems, "pendingOrderItems").map((v) => {
      const x = obj(v);
      return {
        orderId: String(id(x.orderNo, "orderNo")),
        lineNo: id(x.lineNo, "lineNo"),
        drinkName: str(x.drinkName, "drinkName"),
        toppingNames: snapshot(x.toppingList).map((t) => t.name),
      };
    }),
    sales: list(o.drinkSales, "drinkSales").map((v) => {
      const x = obj(v);
      return {
        drinkName: str(x.drinkName, "drinkName"),
        count: num(x.sales, "sales"),
      };
    }),
  };
}
