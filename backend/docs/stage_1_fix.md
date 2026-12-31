# 第一阶段后端业务回归测试报告

**执行日期**：2026-12-05（UTC+08:00）  
**测试范围**：R1～R6 修复回归；保留并执行 `Stage1Test` 原有 140 个测试方法。  
**验收结论**：**未通过**。R1、R2、R3 已通过验证；R4 仍未解决；R5 的业务异常 HTTP 响应已验证，但非数字参数仍返回 500；R6 并发加杯重复测试通过。

原始交接文档 [stage_1.md](./stage_1.md) 保留，未修改。

## 1. 测试环境与隔离

| 项目 | 实际环境/结果 |
|---|---|
| 操作系统 | macOS 27.0，Apple Silicon |
| Java / Maven | OpenJDK 26.0.1；Maven 3.9.16。项目编译目标为 Java 21 |
| 数据库 | MySQL 8.4.13，本机服务可连接 |
| Docker | 不可用；迁移脚本含 MySQL 专用语法，因此使用本机 MySQL，不使用 H2 替代 |
| Node.js | 24.14.0。后端为 REST API，本次通过 MockMvc 验证 HTTP，无浏览器 UI 测试需求 |
| 独立测试库 | `stage1_regression_959b696f177c46f18f0a09d10bb8d1b7`，执行前确认不存在并新建为空 schema |
| 真实业务库 | 未访问、未修改 |
| 诊断库 | 未使用此前手动变更过结构的诊断库 |
| 初始化 | Flyway 成功校验并执行 V1、V2、V3、V4；数据库结构仅由项目迁移脚本建立 |
| 运行后数据 | `orders` 与 `order_items` 均为 0 行；菜单和优惠保留 V2 初始化数据 |

实际完整测试命令：

```text
mvn -Dstage1.test.db.url='jdbc:mysql://127.0.0.1:3306/stage1_regression_959b696f177c46f18f0a09d10bb8d1b7?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai' -Dtest=Stage1Test test
```

完整套件最终 Maven 退出码为 **1**，因此整体测试结论为失败，不以部分通过数替代退出码结论。

## 2. 执行摘要

| 指标 | 修复前交接记录 | 本次最终回归 |
|---|---:|---:|
| 测试总数 | 140 | 140 |
| 通过 | 15 | 129 |
| 断言失败 | 未单独分类 | 1 |
| 运行时错误 | 未单独分类 | 10 |
| 失败/错误合计 | 125 | 11 |
| 跳过 | 0（交接记录未报告跳过） | 0 |
| 通过率 | 10.71% | 92.14% |
| Maven 退出码 | 原始交接报告记录 | 1 |

修复前结果取自 [stage_1.md](./stage_1.md) 第 1.1 节；本次结果来自最终 Surefire 报告 [TEST-ynu.edu.backend.Stage1Test.xml](../target/surefire-reports/TEST-ynu.edu.backend.Stage1Test.xml)。测试方法声明数及 Surefire 执行数均核实为 140，原测试目标和断言均保留。

## 3. Spring 上下文、数据库迁移及缺陷验证

| 缺陷 | 结果 | 实际证据 |
|---|---|---|
| R1：MenuService Bean、`getMenu()` 与实体到 DTO 转换 | **通过** | 移除测试内 `MenuServiceAdapter` 后，以真实 `BackendApplication` 启动 `@SpringBootTest` 上下文成功。原 M03 用例增加了真实 `getMenu()` 对饮品、配料、优惠 DTO 数据的断言，并通过。实现位于 [MenuServiceimpl.java](../src/main/java/ynu/edu/backend/service/impl/MenuServiceimpl.java#L68)。 |
| R2：promotions 列名及 CHECK 约束 | **通过** | 独立库由 Flyway V1～V4 初始化成功；V3 后列为 `threshold`、`reduction`，折扣率列为 `discount_rate`。`chk_promotions_params`、`chk_promotions_status`、`chk_promotions_type` 均存在。初始化优惠仍为“整单九折”0.9000、“满25减5”门槛 25.00、减免 5.00。迁移见 [V3__fix_promotion_column_names.sql](../src/main/resources/db/migration/V3__fix_promotion_column_names.sql#L82)。 |
| R3：订单主键作为业务订单号 | **通过** | V4 后 `orders.order_no` 列数为 0；订单确认、查询、重启恢复相关用例通过。测试辅助 SQL 已按 V4 表结构移除 `order_no`，O01 额外断言回执订单号等于数据库主键 `id`。实现返回主键见 [OrderServiceimpl.java](../src/main/java/ynu/edu/backend/service/impl/OrderServiceimpl.java#L210)，迁移见 [V4__remove_redundant_order_no.sql](../src/main/resources/db/migration/V4__remove_redundant_order_no.sql#L4)。 |
| R4：配料单价列表赋值及深拷贝 | **失败，缺陷仍存在** | 含配料订单在构建历史快照时抛出 `IndexOutOfBoundsException: Index 0 out of bounds for length 0`。`CartServiceimpl.addCup` 只写入配料名称及总价，没有向 `toppingPrices` 写入逐项单价；虽然 `copyItems` 已复制该列表，但被复制的列表仍为空。订单快照代码随后读取 `item.getToppingPrices().get(i)`。定位见 [CartServiceimpl.java](../src/main/java/ynu/edu/backend/service/impl/CartServiceimpl.java#L141) 与 [OrderServiceimpl.java](../src/main/java/ynu/edu/backend/service/impl/OrderServiceimpl.java#L185)。本任务未修改业务代码。 |
| R5：全局异常处理 | **部分通过；发现 HTTP 错误映射问题** | 使用真实 [CartController.java](../src/main/java/ynu/edu/backend/controller/CartController.java) 并注册 `GlobalExceptionHandler` 的 MockMvc 请求 `DELETE /cart/rmCup/999` 返回 HTTP 400，响应体 `code=400`、`message=找不到这杯饮品`，断言通过。原 X08 非数字优惠参数请求 `PUT /cart/promotion?promotionId=abc` 实际返回 **500**，原断言要求 4xx，故 X08 失败。`MethodArgumentTypeMismatchException` 被通用 `@ExceptionHandler(Exception.class)` 映射为 500，定位见 [GlobalExceptionHandler.java](../src/main/java/ynu/edu/backend/exception/GlobalExceptionHandler.java#L60) 与 [Stage1Test.java](../src/test/java/ynu/edu/backend/Stage1Test.java#L3078)。 |
| R6：并发加杯 | **通过** | X01 在完整 140 项套件中通过；随后独立重复运行 5 次，5/5 通过，未观察到丢杯或重复杯号。同步加杯实现见 [CartServiceimpl.java](../src/main/java/ynu/edu/backend/service/impl/CartServiceimpl.java#L80)，并发用例见 [Stage1Test.java](../src/test/java/ynu/edu/backend/Stage1Test.java#L2729)。 |

### 上下文启动验证

M01 冒烟运行退出码为 0，Spring `@SpringBootTest` 上下文成功启动（日志记录约 3.6 秒），Flyway 验证并从空 schema 成功执行四个迁移。最终完整套件也成功启动上下文（日志约 3.1 秒）。这里验证的是应用上下文启动；HTTP 行为通过 MockMvc 在真实 Controller 与异常处理器层验证。

## 4. 测试代码适配

仅修改既有 [Stage1Test.java](../src/test/java/ynu/edu/backend/Stage1Test.java)，未新增或删除测试方法，未降低断言标准：

1. 删除 R1 临时 `TestConfig` / `MenuServiceAdapter`，使测试使用真实 `MenuServiceimpl`；在原 M03 中补充 `getMenu()` DTO 数据断言。
2. 将测试库默认目标改为本次新建的专用 schema，并通过系统属性确认完整套件及应用重启场景始终连接同一个独立库。
3. 将订单写入故障注入辅助 SQL 改为 V4 结构，不再写入已删除的 `order_no` 列；增加订单回执编号等于主键 `id` 的断言。
4. MockMvc 注册真实 `GlobalExceptionHandler`；在原 X08 中增加业务异常 HTTP 状态码与结构化响应断言，同时保留原有非数字优惠参数必须返回 4xx 的断言。后一断言真实失败并记录为缺陷。

## 5. 全部 140 个用例最终状态

以下按原测试 ID 列出全部用例；未列入“通过”的 ID 均明确列于失败/错误栏。`ERROR` 表示测试执行时抛出异常，`FAIL` 表示断言失败。

| 模块 | 通过 | 最终失败 / 错误 |
|---|---|---|
| 菜单 M | M01、M02、M03、M04 | — |
| 加杯 A | A01–A14 | — |
| 移除 R | R01–R07 | — |
| 撤销 U | U01–U13 | — |
| 优惠计价 P | P01–P19 | — |
| 确认订单 O | O01–O04、O06–O08、O10–O11、O13–O15 | **ERROR**：O05、O09、O12 |
| 事务回滚 T | T01–T11 | — |
| 历史订单 Q | Q01–Q08 | — |
| 店内看板 B | B01–B04、B06、B08–B09、B12–B13 | **ERROR**：B05、B07、B10、B11 |
| 无效输入 E | E01–E14 | — |
| 刷新与重启 S | S01–S09 | — |
| 并发及健壮性 X | X01–X07、X09–X10 | **FAIL**：X08 |
| 完整流程 I | — | **ERROR**：I01、I02、I03 |

汇总：通过 129；断言失败 1；运行时错误 10；跳过 0；总计 140。

## 6. 剩余缺陷及定位

1. **R4 未修复（10 个错误）**：`CartServiceimpl.addCup` 未逐项设置 `CartItem.toppingPrices`；`OrderServiceimpl.buildToppingSnapshot` 按配料索引读取空列表。失败用例为 O05、O09、O12、B05、B07、B10、B11、I01、I02、I03。业务源码定位见上表。
2. **X08 HTTP 参数错误仍为 500（1 个断言失败）**：非数字 `promotionId` 转换异常进入 `GlobalExceptionHandler.handleException(Exception)`，被包装为 HTTP 500；测试期望 4xx。具体定位见 [GlobalExceptionHandler.java](../src/main/java/ynu/edu/backend/exception/GlobalExceptionHandler.java#L60) 和 [Stage1Test.java](../src/test/java/ynu/edu/backend/Stage1Test.java#L3078)。

## 7. 最终验收结论

**不予通过本阶段验收。** 140 个用例均已执行，R1、R2、R3 与 R6 验证通过；R4 的配料单价快照仍导致 10 个用例错误，R5 相关的非数字参数 HTTP 响应仍导致 X08 失败。测试期间未修改业务代码、数据库迁移脚本或优惠规则，未实现 Redo，未开展第二阶段工作，也未对真实业务数据库执行操作。
