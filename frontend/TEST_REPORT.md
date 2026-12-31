# 第一阶段前端 OpenAPI 适配版 · 测试记录

## 已执行

命令：`bash tests/run-contracts.sh`。使用环境已有 TypeScript 编译 Model 层，然后通过 Node test + 独立 HTTP 模拟服务验证 API client。测试传输使用 Node fetch（生产适配器使用 Axios）。模拟服务的菜单 ID 与优惠 type 故意不同，避免掩盖 ID 映射问题。

| 测试 | 实测 |
|---|---|
| 菜单真实 ID、basePrice 与原始数组 | PASS |
| 加杯、重复杯、满减、移除、撤销与响应字段 | PASS |
| 确认、orderNo 查询、JSON 快照、原始看板响应 | PASS |
| 无效 ID、空购物车、无撤销、未知订单、失败保留状态 | PASS |
| 模拟内存重启与历史订单保留 | PASS |
| 精确 HTTP 方法、路径、查询参数、JSON body | PASS |
| 缺失字段、非法 JSON、HTTP 200 业务错误 | PASS |

总计 7，PASS 7，FAIL 0。日志：`evidence/contracts.log`。

## 未执行 / 阻塞

- `npm ci`：失败，环境 DNS 无法解析 registry.npmjs.org（`evidence/npm-ci.log`）。
- 完整 `vue-tsc` / Vite build：未执行，依赖未安装。
- 新版 Playwright 浏览器 E2E（7 项）：测试代码已更新，未执行。
- 真实 Spring Boot / MySQL E2E（1 项）：已提供可选脚本，未执行；当前环境无用户后端源码或可连接服务。

以上模拟 HTTP 测试不能替代真实后端联调，也不能替代浏览器测试。上一版的构建产物和测试报告已移除，避免混淆。没有修改后端或访问业务数据库。
