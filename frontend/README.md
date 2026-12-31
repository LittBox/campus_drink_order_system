# 校园饮品订单系统 · 第一阶段前端（OpenAPI 适配版）

基于上一版 Vue 工程修改，保留 Vue 3、Composition API、TypeScript、Element Plus、Vue Router、Axios、Vite 和 MVVM。仅实现第一阶段业务，不修改后端，不引入第二阶段优惠或 Redo。

## 启动

1. 将现有 frontend 备份。解压本包的 frontend 到项目中（建议整体替换，避免旧文件残留）。不要覆盖 backend。
2. 删除旧版 `.env.local` 或按 `.env.example` 重建。新版只使用 `VITE_BACKEND_TARGET`，旧版 `VITE_*_PATH` 和 `VITE_API_BASE` 已移除。
3. 启动 Spring Boot（默认 `http://127.0.0.1:8080`，context path `/api`）。
4. 在 frontend 中执行：

```bash
npm ci
cp .env.example .env.local
npm run dev
```

Vite 将 `/api/...` 原样代理到 `http://127.0.0.1:8080/api/...`，不拼接第二个 `/api`，不使用旧 `/backend` 前缀。后端端口不同只修改 `.env.local` 的目标 origin（不要包含 `/api`）。生产部署也需配置同源 `/api` 反向代理及 SPA history fallback。

## 路由与职责

- `/` 首页：进入顾客点单、店内看板；顶部导航可返回首页或切换两个页面。
- `/ordering` 顾客点单：读取菜单和内存购物车、选配、加杯、移除、撤销、优惠切换、确认下单、回执与按号查询。
- `/dashboard` 店内看板：只读待制作清单、累计销量；进入和刷新时重新获取。
- `src/views` / `src/components`：View，展示与事件；`src/composables`：ViewModel，响应式状态、请求协调和错误处理；`src/api` / `src/models`：Model，HTTP 契约与 DTO 映射。

购物车、优惠、撤销历史均由后端内存维护；前端只持有当前响应，不使用 localStorage，不执行优惠算法。加杯后保留选项；查询历史订单不修改购物车；确认成功后读取真实购物车，不假定清空；失败保留原状态。网络超时后请先刷新购物车并核对订单是否已提交，不要直接重复下单。

## 接口契约

| 功能 | HTTP | 路径 | 响应 |
|---|---|---|---|
| 饮品 | GET | /api/menu/drinks | Drink[] |
| 配料 | GET | /api/menu/toppings | Topping[] |
| 优惠 | GET | /api/menu/promotions | Promotion[] |
| 购物车 | GET | /api/order/cart | Result<CartResponse> |
| 加杯 | POST | /api/order/cart/items | Result<CartResponse> |
| 移除 | DELETE | /api/order/cart/items/{cupId} | Result<CartResponse> |
| 撤销 | POST | /api/order/cart/undo | Result<CartResponse> |
| 优惠切换 | PUT | /api/order/cart/discount?promotionId=... | Result<CartResponse> |
| 确认 | POST | /api/order/confirm | Result<OrderResponse> |
| 查询 | GET | /api/order/query?orderNo=... | Result<OrderResponse> |
| 看板 | GET | /api/dashboard/stats | DashboardResponse |

菜单选择使用实体 `id`，不是 `type`；饮品基础价读取 `basePrice`。购物车读取 `originalTotal`、`canUndo`，回执读取 `orderNo`、`originalPaid`；看板读取 `pendingOrderItems`、`drinkSales`、`sales`。历史配料 `toppingList` 解析为 JSON 数组，不查询当前价格。接口数据异常明确报错，不默认金额为零。

OpenAPI 的 AddCupRequest schema 是空对象，依据此前用户提供的 Java 方法 `request.drinkId()` 和 `request.toppingIds()`，请求体采用 `{ "drinkId": 11, "toppingIds": [31,42] }`（示例 ID）。Result 成功码接受数字 200 或 0，实际成功码需真实联调确认。配料快照按设计文档使用 `{id,name,price}` JSON 数组。Long ID 仅接受 JS 安全整数范围，超出范围明确报错。当前没有真实 Java 源码或运行中的后端可供验证。

## 测试

实际测试结果见 `TEST_REPORT.md`。

```bash
npm ci
npm run test:contracts
npm run build
npx playwright install chromium
npm run test:e2e
```

`test:contracts` 用 Node HTTP 模拟服务验证真实路径、参数、DTO、业务错误和状态恢复；`test:e2e` 使用独立模拟服务和 Chromium，含 7 项浏览器测试，不会连接真实后端。

### 真实后端联调（可选，真实写入一笔订单）

仅在独立测试数据库、空购物车、无撤销历史、第一阶段优惠规则的 Spring Boot 实例上运行。测试不清库，不重启真实服务，会留下真实订单。确认目标实例与业务库隔离后：

```bash
LIVE_E2E=1 VITE_BACKEND_TARGET=http://127.0.0.1:8080 npm run test:e2e:live
```

如果测试中途失败，先核对购物车和订单，再准备新的隔离环境；不要在真实业务库重试。真实测试验证路由、25元订单、撤销、刷新、查询、看板和销量增量。

## 本次交付限制

容器 DNS 无法解析 npm registry，npm ci 失败。因此新版完整 Vue 类型检查、Vite 构建及浏览器测试未执行，未附旧版 dist 或旧版测试报告冒充新版结果。已实际执行独立 TypeScript 契约编译及 7 项模拟 HTTP 测试（全部通过）。
