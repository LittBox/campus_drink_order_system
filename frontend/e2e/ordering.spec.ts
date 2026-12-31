import { test, expect, type Page } from "@playwright/test";
test.beforeEach(async ({ request }) => {
  await request.post("http://127.0.0.1:18080/__test/reset");
});
const cartAmount = (p: Page) => p.getByTestId("actual-paid").first();
async function open(p: Page) {
  await p.goto("/ordering");
  await expect(p.getByRole("button", { name: "加入一杯" })).toBeEnabled();
}
async function add(p: Page, n = 1) {
  for (let i = 0; i < n; i++) {
    const count = Number(await p.getByTestId("cup-count").innerText());
    await p.getByRole("button", { name: "加入一杯" }).click();
    await expect(p.getByTestId("cup-count")).toHaveText(String(count + 1));
  }
}
async function dual(p: Page) {
  await p.getByText("珍珠 +¥2.00", { exact: true }).click();
  await p.getByText("椰果 +¥1.00", { exact: true }).click();
}
async function full(p: Page) {
  await p.getByText("满25减5", { exact: true }).click();
}
test("首页按钮、导航、返回以及默认选项", async ({ page }) => {
  await page.goto("/");
  await page.getByRole("button", { name: "进入顾客点单" }).click();
  await expect(page).toHaveURL(/ordering$/);
  await expect(page.getByRole("radio", { name: /原味奶茶/ })).toBeChecked();
  await expect(page.getByRole("radio", { name: "整单九折" })).toBeChecked();
  await expect(page.getByRole("checkbox", { name: /珍珠/ })).not.toBeChecked();
  await page.getByRole("link", { name: "首页" }).click();
  await page.getByRole("button", { name: "进入店内看板" }).click();
  await expect(page).toHaveURL(/dashboard$/);
  await expect(page.getByTestId("pending")).toContainText("暂无待制作饮品");
  await page.getByRole("link", { name: "顾客点单" }).click();
  await expect(page).toHaveURL(/ordering$/);
});
test("完整25元订单、撤销、查询、看板", async ({ page }) => {
  await open(page);
  await dual(page);
  await add(page, 2);
  await expect(cartAmount(page)).toHaveText("¥27.00");
  await expect(page.getByTestId("cart-table").locator("tbody tr")).toHaveCount(
    2,
  );
  await full(page);
  await expect(cartAmount(page)).toHaveText("¥25.00");
  await page.getByRole("button", { name: "移除" }).last().click();
  await expect(cartAmount(page)).toHaveText("¥15.00");
  await page.getByRole("button", { name: "撤销上一步" }).click();
  await expect(cartAmount(page)).toHaveText("¥25.00");
  await page.getByRole("button", { name: "确认下单" }).click();
  await expect(page.getByTestId("receipt")).toContainText("¥25.00");
  await expect(page.getByTestId("cup-count")).toHaveText("0");
  await expect(page.getByRole("radio", { name: "整单九折" })).toBeChecked();
  const id = await page.getByTestId("order-id").innerText();
  await page.reload();
  await page.getByPlaceholder("请输入订单号").fill(id);
  await page.getByRole("button", { name: "查询订单" }).click();
  await expect(page.getByTestId("receipt")).toContainText("¥25.00");
  await page.getByRole("link", { name: "店内看板" }).click();
  await expect(page.getByTestId("pending").locator("tbody tr")).toHaveCount(2);
  await expect(
    page
      .getByTestId("sales")
      .locator("tbody tr")
      .filter({ hasText: "原味奶茶" }),
  ).toContainText("2");
  await expect(page.getByTestId("pending")).toContainText("珍珠、椰果");
});
test("四种配料组合与满减边界", async ({ page }) => {
  await open(page);
  await add(page);
  await page.getByText("椰果 +¥1.00", { exact: true }).click();
  await add(page);
  await full(page);
  await expect(cartAmount(page)).toHaveText("¥20.00");
  await page.getByText("椰果 +¥1.00", { exact: true }).click();
  await page.getByText("珍珠 +¥2.00", { exact: true }).click();
  await add(page);
  await page.getByText("椰果 +¥1.00", { exact: true }).click();
  await add(page);
  const rows = page.getByTestId("cart-table").locator("tbody tr");
  for (const [i, price] of ["12.00", "13.00", "14.00", "15.00"].entries())
    await expect(rows.nth(i)).toContainText(price);
});
test("刷新和路由切换保留服务端购物车及撤销历史", async ({ page, request }) => {
  await open(page);
  await add(page, 2);
  await full(page);
  await expect(cartAmount(page)).toHaveText("¥24.00");
  await page.reload();
  await expect(page.getByTestId("cup-count")).toHaveText("2");
  await expect(page.getByRole("radio", { name: "满25减5" })).toBeChecked();
  await page.getByRole("link", { name: "店内看板" }).click();
  await page.getByRole("link", { name: "顾客点单" }).click();
  await expect(page.getByTestId("cup-count")).toHaveText("2");
  await page.getByRole("button", { name: "撤销上一步" }).click();
  await expect(page.getByTestId("cup-count")).toHaveText("1");
  await request.post("http://127.0.0.1:18080/__test/restart");
  await page.reload();
  await expect(page.getByTestId("cup-count")).toHaveText("0");
  await expect(page.getByRole("radio", { name: "整单九折" })).toBeChecked();
});
test("空购物车、空查询、无撤销历史、未知订单", async ({ page }) => {
  await open(page);
  await page.getByRole("button", { name: "确认下单" }).click();
  await expect(page.getByRole("alert")).toContainText("请先加入饮品");
  await page.getByRole("button", { name: "撤销上一步" }).click();
  await expect(page.getByRole("alert")).toContainText("没有可撤销的操作");
  await page.getByRole("button", { name: "查询订单" }).click();
  await expect(page.getByRole("alert")).toContainText("请输入订单号");
  await page.getByPlaceholder("请输入订单号").fill("999");
  await page.getByRole("button", { name: "查询订单" }).click();
  await expect(page.getByRole("alert")).toContainText("未找到该订单");
});
test("写入失败保持购物车、优惠、撤销；重试后查询", async ({
  page,
  request,
}) => {
  await open(page);
  await dual(page);
  await add(page, 2);
  await full(page);
  await expect(cartAmount(page)).toHaveText("¥25.00");
  await request.post("http://127.0.0.1:18080/__test/fail");
  await page.getByRole("button", { name: "确认下单" }).click();
  await expect(page.getByRole("alert")).toContainText("下单失败，请重试");
  await expect(page.getByTestId("cup-count")).toHaveText("2");
  await expect(cartAmount(page)).toHaveText("¥25.00");
  await page.getByRole("button", { name: "撤销上一步" }).click();
  await expect(page.getByTestId("cup-count")).toHaveText("1");
  await add(page);
  await page.getByRole("button", { name: "确认下单" }).click();
  await expect(page.getByTestId("receipt")).toContainText("¥25.00");
  await request.post("http://127.0.0.1:18080/__test/restart");
  await page.reload();
  await page.getByPlaceholder("请输入订单号").fill("1");
  await page.getByRole("button", { name: "查询订单" }).click();
  await expect(page.getByTestId("receipt")).toContainText("¥25.00");
});

test('真实 ID 与 OpenAPI 路径：禁止使用 type 或旧接口', async ({page, request}) => {
  await open(page);
  await dual(page);
  await add(page);
  await full(page);
  await expect(cartAmount(page)).toHaveText('¥15.00');
  await page.getByRole('button', {name:'移除'}).click();
  await expect(page.getByTestId('cup-count')).toHaveText('0');
  await page.getByRole('button', {name:'撤销上一步'}).click();
  await expect(page.getByTestId('cup-count')).toHaveText('1');
  await page.getByRole('button', {name:'确认下单'}).click();
  await expect(page.getByTestId('receipt')).toContainText('¥15.00');
  await page.getByRole('button', {name:'查询订单'}).click();
  await expect(page.getByRole('alert')).toContainText('查询成功');
  await page.getByRole('link', {name:'店内看板'}).click();
  await expect(page.getByTestId('pending')).toContainText('珍珠、椰果');
  const calls = await (await request.get('http://127.0.0.1:18080/__test/requests')).json();
  expect(calls).toEqual(expect.arrayContaining([
    expect.objectContaining({method:'GET',path:'/api/menu/drinks'}),
    expect.objectContaining({method:'POST',path:'/api/order/cart/items',body:{drinkId:11,toppingIds:[31,42]}}),
    expect.objectContaining({method:'PUT',path:'/api/order/cart/discount',query:{promotionId:'202'},body:null}),
    expect.objectContaining({method:'DELETE',path:'/api/order/cart/items/1'}),
    expect.objectContaining({method:'GET',path:'/api/order/query',query:{orderNo:'1'}}),
    expect.objectContaining({method:'GET',path:'/api/dashboard/stats'}),
  ]));
});
