// Use an isolated, disposable database. Creates real orders and test menu entries.
import assert from "node:assert/strict";
const origin = process.env.TEA_URL || "http://127.0.0.1:8080/api/";
let cookie = "";
async function req(path, method = "GET", body, expected = 200, other = false) {
  const r = await fetch(origin + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      Cookie: other ? "" : cookie,
      "X-Staff-Key": other ? "" : process.env.TEA_ADMIN_KEY,
    },
    body: JSON.stringify(body),
  });
  if (!other && r.headers.get("set-cookie"))
    cookie = r.headers.get("set-cookie").split(";")[0];
  const data = await r.json();
  assert.equal(r.status, expected, JSON.stringify(data));
  return data.data ?? data;
}
const op = (path, b) => req("order/cart/" + path, "POST", b);
await req("staff/menu", "GET", undefined, 401, true);
const empty = await req("dashboard/stats");
assert.deepEqual(empty.pendingOrderItems, []);
assert.deepEqual(empty.drinkSales.map((d) => d.sales), [0, 0]);
assert.equal((await req("order/cart/undo", "POST", undefined, 400)).message, "没有可撤销的操作");
assert.equal((await req("order/confirm", "POST", undefined, 400)).message, "请先加入饮品");
await op("items", { drinkId: 1, toppingIds: [1] });
assert.equal(
  (await req("order/cart", "GET", undefined, 200, true)).items.length,
  0,
);
await op("items", { drinkId: 2, toppingIds: [2] });
assert.equal(
  (await req("order/cart/discount?promotionId=2", "PUT")).actualPaid,
  20,
);
const one = await op("undo");
assert.equal(one.items.length, 1);
assert.equal(one.promotionId, 2);
assert.equal(one.actualPaid, 14);
assert.equal((await req("order/cart/discount?promotionId=1", "PUT")).canRedo, true);
assert.equal((await op("redo")).actualPaid, 22.5);
await req("order/cart/items/1", "DELETE");
await req("order/cart/discount?promotionId=2", "PUT");
const restored = await op("undo");
assert.equal(restored.actualPaid, 20);
assert.deepEqual(restored.items.map((item) => item.cupId), [1, 2]);
const stale = await fetch(origin + "order/confirm", {
  method: "POST",
  headers: { Cookie: cookie, "X-Cart-Revision": "old-version" },
});
assert.equal(stale.status, 409);
const receipt = await req("order/confirm", "POST");
assert.equal(receipt.actualPaid, 20);
assert.equal((await req("order/cart")).canUndo, false);
await req("order/confirm", "POST", undefined, 400);
let id = receipt.orderNo;
const board = await req("dashboard/stats");
assert.deepEqual(board.pendingOrderItems.map((i) => [i.orderNo, i.lineNo]), [[id, 1], [id, 2]]);
assert.deepEqual(board.drinkSales.map((d) => d.sales), [1, 1]);
for (const from of ["PENDING", "MAKING", "READY"]) {
  assert.equal((await req("order/query?orderNo=" + id)).stage, from);
  await req("staff/orders/" + id + "/advance", "POST", { from });
  await req("staff/orders/" + id + "/advance", "POST", { from }, 409);
}
assert.equal((await req("order/query?orderNo=" + id)).stage, "DONE");
assert.equal((await req("staff/orders?open=true")).length, 0);
const date = receipt.createdAt.slice(0, 10);
let stats = await req("staff/sales?start=" + date + "&end=" + date);
assert.equal(stats.total.paid, 20);
assert.equal(stats.total.cups, 2);
assert.equal(stats.total.orders, 1);
const drink = await req("staff/drinks", "POST", {
  name: "测试茶",
  category: "纯茶",
  basePrice: 8,
  status: 1,
});
await op("items", { drinkId: drink.id, toppingIds: [] });
await req("staff/drinks", "POST", { ...drink, status: 0 });
await req("order/confirm", "POST", undefined, 400);
assert.equal((await req("menu/drinks")).length, 2);
assert.equal((await req("staff/orders?date=" + date)).length, 1);
const newSession = await fetch(origin + "order/cart");
const newCookie = newSession.headers.get("set-cookie").split(";")[0];
await fetch(origin + "order/cart/items", {
  method: "POST",
  headers: { Cookie: newCookie, "Content-Type": "application/json" },
  body: JSON.stringify({ drinkId: 1, toppingIds: [] }),
});
const attempts = await Promise.all(
  [1, 2].map(() =>
    fetch(origin + "order/confirm", {
      method: "POST",
      headers: { Cookie: newCookie },
    }),
  ),
);
assert.equal(attempts.filter((r) => r.ok).length, 1);
assert.equal((await req("staff/orders?open=true")).length, 1);
console.log(
  "PASS: staff access, session cart, multi undo/redo, promotion, payment, duplicate submit, status guards, report, delisting",
);
