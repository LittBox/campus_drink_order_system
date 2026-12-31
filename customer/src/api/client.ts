// The HTTP contract is independently testable. All paths include the /api server prefix.
import * as decode from "./contracts";
import type { AddCupRequest } from "../models/types";
export interface Request {
  headers?: Record<string, string>;
  method: "GET" | "POST" | "PUT" | "DELETE";
  url: string;
  data?: unknown;
  params?: Record<string, string | number>;
}
export type Transport = (request: Request) => Promise<unknown>;
export function createApi(send: Transport) {
  const get = (url: string, params?: Request["params"]) =>
    send({ method: "GET", url, params });
  const resultCart = async (request: Request) =>
    decode.cart(decode.unwrap(await send(request)));
  return {
    menu: async () =>
      decode.menu(
        ...(await Promise.all([
          get("/api/menu/drinks"),
          get("/api/menu/toppings"),
          get("/api/menu/promotions"),
        ])),
      ),
    cart: () => resultCart({ method: "GET", url: "/api/order/cart" }),
    add: (data: AddCupRequest) =>
      resultCart({ method: "POST", url: "/api/order/cart/items", data }),
    remove: (cupId: number) =>
      resultCart({
        method: "DELETE",
        url: `/api/order/cart/items/${encodeURIComponent(String(cupId))}`,
      }),
    undo: () => resultCart({ method: "POST", url: "/api/order/cart/undo" }),
    redo: () => resultCart({ method: "POST", url: "/api/order/cart/redo" }),
    promotion: (promotionId: number) =>
      resultCart({
        method: "PUT",
        url: "/api/order/cart/discount",
        params: { promotionId },
      }),
    confirm: async (revision?: string) =>
      decode.receipt(
        decode.unwrap(
          await send({
            method: "POST",
            url: "/api/order/confirm",
            headers: revision ? { "X-Cart-Revision": revision } : {},
          }),
        ),
      ),
    order: async (orderNo: string) =>
      decode.receipt(decode.unwrap(await get("/api/order/query", { orderNo }))),
    dashboard: async () => decode.dashboard(await get("/api/dashboard/stats")),
  };
}
