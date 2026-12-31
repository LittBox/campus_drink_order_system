# 第一阶段后端业务第三轮回归测试报告

**执行日期**：2026-12-05（UTC+08:00）  
**测试范围**：第一阶段全部 140 个用例；重点复验 R4、R5，并验证 R1～R6。  
**最终结论**：**第一阶段后端业务测试验收通过**。

原始测试交接文档 [stage_1.md](./stage_1.md) 和第二轮报告
[stage_1_fix.md](./stage_1_fix.md) 均保留，未覆盖或修改。

## 1. 执行环境与数据库隔离

| 项目 | 实际结果 |
|---|---|
| 操作系统 | macOS 27.0，Apple Silicon |
| Java / Maven | OpenJDK 26.0.1；Maven 3.9.16；项目编译目标 Java 21 |
| 数据库 | MySQL 8.4.13 |
| Docker | 不可用；按项目现有 MySQL 迁移脚本使用本机 MySQL |
| 测试类 | `src/test/java/ynu/edu/backend/Stage1Test.java`，140 个测试方法 |
| 独立测试库 | `stage1_regression_r3_20261205_2003`；创建前确认 schema 不存在 |
| 数据库连接 | 测试日志确认只连接 `127.0.0.1:3306/stage1_regression_r3_20261205_2003` |
| 真实业务库 | 未连接、未修改；此前诊断库未使用 |
| 迁移 | 全新 schema 上由 Flyway 执行项目原有 V1、V2、V3、V4，均成功 |
| 测试后清理 | `orders`、`order_items` 均为 0 行；重复并发测试后仍为 0 行 |

测试通过 `stage1.test.db.url` 系统属性覆盖测试类中的默认 URL。Flyway 日志及
`flyway_schema_history` 均确认使用本轮专用 schema；测试未使用手工改表结构的数据库。
V3 后 `promotions` 的 CHECK 约束 `chk_promotions_params`、
`chk_promotions_status`、`chk_promotions_type` 均存在；V4 后 `orders.order_no`
列不存在。V2 初始化的“整单九折”及“满25减5”数据保留。

## 2. 执行命令与结果

先运行第二轮报告中未通过的 11 项：

```text
mvn '-Dstage1.test.db.url=jdbc:mysql://127.0.0.1:3306/stage1_regression_r3_20261205_2003?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai' '-Dtest=Stage1Test#O05_confirmFullReductionOrder+O09_orderItemLineOrder+O12_defaultPromotionRestoredAfterOrder+B05_pendingRowsPerCup+B07_doubleToppingCountsOne+B10_lineOrderWithinOrder+B11_pendingRecordContent+I01_fullBusinessFlow+I02_fullBusinessFlow25+I03_failureThenRecover+X08_nonNumericPromotionId' test
```

结果：11 个用例，**11 通过、0 失败、0 错误、0 跳过**；Maven 退出码 **0**。

随后执行完整套件：

```text
mvn '-Dstage1.test.db.url=jdbc:mysql://127.0.0.1:3306/stage1_regression_r3_20261205_2003?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai' -Dtest=Stage1Test test
```

结果以 Maven 日志及 [Stage1Test Surefire 报告](../target/surefire-reports/TEST-ynu.edu.backend.Stage1Test.xml)
为准：**140 个测试，140 通过、0 失败、0 错误、0 跳过，耗时 25.549 秒**。
完整套件 Maven 退出码 **0**，通过率 **100%**。测试方法声明数和 Surefire
报告中的 testcase 数均为 140。

## 3. 上下文启动与迁移

完整套件通过 `@SpringBootTest(classes = BackendApplication.class)` 启动实际应用上下文，
无测试补偿 Bean；日志记录 `Started Stage1Test`，启动成功。Flyway 日志明确记录
从版本 1 依次迁移至版本 2、3、4，并成功到达 v4。M01～M04 全部通过，其中 M03
验证真实菜单服务的 DTO 数据。

## 4. R1～R6 验证结果

| 缺陷 | 本轮结果 | 验证证据 |
|---|---|---|
| R1：MenuService Bean、聚合菜单及 DTO 转换 | **通过** | Spring 上下文由真实 `BackendApplication` 启动；M01～M04 通过，M03 验证菜单聚合数据。未使用 `MenuServiceAdapter` 等补偿 Bean。 |
| R2：promotions 字段名及原 CHECK 约束 | **通过** | Flyway V1～V4 成功；V3 后列名与实体字段一致，原有三个 CHECK 约束均存在，初始化优惠数据正确。相关业务测试通过。 |
| R3：订单主键作为业务订单号 | **通过** | V4 后确认 `orders.order_no` 不存在；O01 等下单、查询用例通过，现有断言验证订单号与订单主键 ID 一致。 |
| R4：配料单价列表及订单快照 | **通过** | 本轮代码中 `CartServiceimpl.addCup()` 按配料顺序填充价格，`copyItems()` 深拷贝价格列表。第二轮失败的 O05、O09、O12、B05、B07、B10、B11、I01、I02、I03 全部通过，无 `IndexOutOfBoundsException`。A14 新增了配料 ID、名称、单价顺序一致的断言；B11 解析快照并逐项核对珍珠/椰果的 ID、名称、单价，均通过。 |
| R5：非数字 promotionId 的 HTTP 参数类型错误 | **通过** | X08 对真实 `CartController` 与 `GlobalExceptionHandler` 的 MockMvc HTTP 请求断言实际 HTTP 400、Result `code=400`、`message=选项无效`、`data=null`。同一用例中的普通业务异常 `DELETE /cart/rmCup/999` 仍返回 HTTP 400，响应结构断言通过。 |
| R6：并发加杯 | **通过** | 完整套件中的 X01 通过；随后单独重复执行 X01 五次，五次均为 1 通过、0 失败/错误/跳过，Maven 退出码均为 0。总计观察到 6 次 X01 执行均通过。 |

X08 使用 MockMvc 检查实际 HTTP 响应状态码和 Result 响应体，不以 Service 层抛出异常
作为替代验证，也未仅检查响应体 `code`。

## 5. 三轮结果对比

| 轮次 | 总数 | 通过 | 断言失败 | 运行时错误 | 跳过 | 通过率 | Maven 退出码 |
|---|---:|---:|---:|---:|---:|---:|---:|
| 第一轮 | 140 | 15 | 125 | — | 0 | 10.71% | 原交接报告记录 |
| 第二轮 | 140 | 129 | 1 | 10 | 0 | 92.14% | 1 |
| 第三轮 | 140 | 140 | 0 | 0 | 0 | 100% | 0 |

第一轮结果来自 [stage_1.md](./stage_1.md)，第二轮结果来自
[stage_1_fix.md](./stage_1_fix.md)，第三轮结果来自本轮实际 Maven 日志及 Surefire XML。

## 6. 140 个用例最终状态

下列各组中的每一个测试 ID 均为 **PASS**；合计 140 项，与 Surefire testcase 数一致。

| 模块 | 全部通过的测试 ID |
|---|---|
| 菜单 M（4） | M01、M02、M03、M04 |
| 加杯 A（14） | A01、A02、A03、A04、A05、A06、A07、A08、A09、A10、A11、A12、A13、A14 |
| 移除 R（7） | R01、R02、R03、R04、R05、R06、R07 |
| 撤销 U（13） | U01、U02、U03、U04、U05、U06、U07、U08、U09、U10、U11、U12、U13 |
| 优惠计价 P（19） | P01、P02、P03、P04、P05、P06、P07、P08、P09、P10、P11、P12、P13、P14、P15、P16、P17、P18、P19 |
| 确认订单 O（15） | O01、O02、O03、O04、O05、O06、O07、O08、O09、O10、O11、O12、O13、O14、O15 |
| 事务回滚 T（11） | T01、T02、T03、T04、T05、T06、T07、T08、T09、T10、T11 |
| 历史订单 Q（8） | Q01、Q02、Q03、Q04、Q05、Q06、Q07、Q08 |
| 店内看板 B（13） | B01、B02、B03、B04、B05、B06、B07、B08、B09、B10、B11、B12、B13 |
| 无效输入 E（14） | E01、E02、E03、E04、E05、E06、E07、E08、E09、E10、E11、E12、E13、E14 |
| 刷新与重启 S（9） | S01、S02、S03、S04、S05、S06、S07、S08、S09 |
| 并发及健壮性 X（10） | X01、X02、X03、X04、X05、X06、X07、X08、X09、X10 |
| 完整流程 I（3） | I01、I02、I03 |

## 7. 测试代码适配及剩余缺陷

保留原有 `Stage1Test.java` 的全部 140 个测试方法及业务目标；未新增测试类，也未删减
或降低断言。本轮仅在现有测试中加强验证：

1. A14 增加 `toppingPrices` 与配料 ID、名称顺序及对应单价的一致性断言。
2. B11 解析待制作记录中的配料 JSON，逐项核验配料 ID、名称和单价。
3. X08 将宽泛的 4xx 范围检查收紧为 HTTP 400，并验证 Result 的 `code`、`message` 和 `data`。
4. 数据库 URL 通过系统属性指向全新独立 schema；未更改业务配置、迁移脚本或优惠规则。

本轮未观察到新的业务缺陷；R1～R6 的规定验证均通过。除上述测试断言外，未修改业务代码、
数据库迁移脚本或现有业务规则；未实现 Redo，未开展第二阶段开发，未执行 Git 提交、
推送、分支切换或回滚。

## 8. 最终验收结论

**第一阶段后端业务测试验收通过。** 全部 140 个用例通过，应用上下文启动正常，
全新隔离数据库由 Flyway V1～V4 初始化成功，R1～R6 验证通过；X01 并发测试额外重复
五次均通过。完整 Maven 测试退出码为 **0**。
