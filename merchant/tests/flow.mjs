import { chromium } from "@playwright/test";
import assert from "node:assert/strict";
assert.ok(process.env.TEA_ADMIN_KEY, "请先设置测试登录码 TEA_ADMIN_KEY");
const browser = await chromium.launch({
  executablePath: process.env.CHROME_PATH || undefined,
});
const c = await browser.newPage({ viewport: { width: 410, height: 850 } }),
  a = await browser.newPage({ viewport: { width: 1440, height: 1000 } });
for (const p of [c, a]) {
  p.setDefaultTimeout(7500);
  p.on("pageerror", (e) => console.log("err", e.message));
  p.on("response", (r) => {
    if (r.status() > 399) console.log(r.url(), r.status());
  });
}
const click = async (p, text) =>
  p.getByText(text, { exact: true }).first().click();
const snap = async (p, id) => {
  await p.waitForTimeout(350);
  console.log(
    id,
    await p.evaluate(() => [
      document.body.scrollWidth,
      document.body.scrollHeight,
    ]),
  );
};
try {
  await c.goto("http://127.0.0.1:8081");
  await c.locator(".choices button").first().click();
  await click(c, "加入购物车");
  await c.locator("sup").getByText("1").waitFor();
  assert.equal(await c.locator(".choices button").first().getAttribute("aria-pressed"), "true");
  await click(c, "茉莉绿茶");
  await c.locator(".choices button").first().click();
  await c.locator(".choices button").nth(1).click();
  await snap(c, "cMenu");
  await click(c, "加入购物车");
  await c.locator("sup").getByText("2").waitFor();
  await c.locator(".bag").click();
  await click(c, "满25减5");
  await c.getByText("¥20.00").waitFor();
  await click(c, "撤销");
  await c.locator(".due").getByText("¥14.00", { exact: true }).waitFor();
  await click(c, "重做");
  await c.getByText("¥20.00").waitFor();
  await snap(c, "cCart");
  await click(c, "确认下单");
  await c.getByText("支付成功").waitFor();
  await c.getByText("优惠方式").waitFor();
  await c.getByText("满25减5", { exact: true }).waitFor();
  await snap(c, "cPaid");
  await a.goto("http://127.0.0.1:8082");
  await a.locator("input").fill(process.env.TEA_ADMIN_KEY);
  await click(a, "进入店内管理");
  await a.getByText("开始制作").first().waitFor();
  const pending = a.locator("table").filter({ hasText: "购物车序号" });
  await pending.getByText("珍珠", { exact: true }).waitFor();
  await pending.getByText("椰果", { exact: true }).waitFor();
  await snap(a, "aHome");
  await click(a, "详情");
  await a.locator(".pane").waitFor();
  await snap(a, "aOrders");
  for (const s of ["开始制作", "制作完成", "确认取餐"]) await click(a, s);
  await a.locator(".pane").getByText("已完成").waitFor();
  await c.getByLabel("刷新").click();
  await c.getByText(/已取餐/).waitFor();
  await click(a, "饮品管理");
  await a.getByText("编辑", { exact: true }).first().click();
  await snap(a, "aMenu");
  await a.setViewportSize({ width: 1280, height: 800 });
  await snap(a, "aMenuSmall");
  await a.setViewportSize({ width: 1440, height: 1000 });
  await a
    .locator("[type=file]")
    .setInputFiles("public/drinks/pearl-milk-tea.png");
  await a.locator('.upload img[src*="images"]').waitFor();
  await click(a, "保存修改");
  await a.getByText("保存成功").waitFor();
  await click(a, "新增配料");
  await a.locator(".editor>label input").first().fill("芋圆");
  await a.locator(".editor input[type=number]").fill("2.5");
  await click(a, "保存修改");
  await a.getByText("芋圆").waitFor();
  await click(a, "销售统计");
  await a.getByText("¥20.00").first().waitFor();
  await snap(a, "aSales");
  await click(a, "近 7 天");
  await a.locator(".chart").waitFor();
  const [dl] = await Promise.all([
    a.waitForEvent("download"),
    click(a, "导出报表"),
  ]);
  console.log(dl.suggestedFilename());
  await click(a, "自定义日期");
  await a.locator(".range button").click();
  await a.locator(".chart").waitFor();
  await click(a, "饮品管理");
  await click(a, "新增饮品");
  await a.locator(".editor>label input").first().fill("桂花茶");
  await a.locator(".editor>label input").nth(1).fill("花茶");
  await a.locator(".editor input[type=number]").fill("11.5");
  await click(a, "保存修改");
  await a.getByText("桂花茶", { exact: true }).first().waitFor();
  await click(c, "继续点单");
  await c.getByText("桂花茶", { exact: true }).waitFor();
  await c.getByLabel("按号查询").click();
  await c.locator("dialog input").fill("1");
  await click(c, "查询");
  await c.getByText(/已取餐/).waitFor();
  await click(c, "继续点单");
  await c.setViewportSize({ width: 360, height: 740 });
  await snap(c, "cSmall");
  console.log("PASS");
} catch (e) {
  console.log(
    e.message,
    await c.locator("body").innerText(),
    await a.locator("body").innerText(),
  );
  process.exitCode = 1;
} finally {
  await browser.close();
}
