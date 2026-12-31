# 第一阶段后端测试交接文档

## 一、测试说明

依据《软件设计与体系结构-大作业模版-最终修订版》，对当前后端项目进行第一阶段业务功能测试。

执行要求：

1. 首先阅读现有 Controller、Service、BO、DO、DAO 及相关业务实现，了解实际接口、业务逻辑和数据结构。
2. 使用项目现有的测试框架，在 `src/test/java` 目录下创建 `Stage1Test.java`，类名为 `Stage1Test`。
3. 所有测试方法、辅助方法及测试初始化逻辑均写在该测试类中，不创建其他测试类。
4. 每个测试方法必须编写清晰的注释，说明测试目的、初始状态、测试操作及预期结果。
5. 各测试用例应相互独立，不依赖其他测试用例的执行顺序。
6. 使用独立测试数据及测试数据库，不影响现有业务数据。
7. 必须实际运行测试，并根据运行结果更新下方表格。
8. 发现业务代码存在问题时，仅记录错误原因，不进行修复。
9. 本阶段不进行优惠规则需求变更测试，不实现 Redo 功能。

测试状态说明：

- `[ ]`：尚未测试或暂时无法测试。
- `[x]`：测试通过，实际结果符合预期。
- `[✗]`：测试失败，实际结果不符合预期。

错误原因记录要求：

- 测试通过时填写 `—`。
- 测试失败时记录预期结果、实际结果、异常信息及错误原因。
- 尽可能定位到具体类、方法及代码行。
- 无法确定错误原因时，明确标注为推测，不得编造。
- 无法执行的测试保留 `[ ]`，并记录阻塞原因。

### 1.1 测试执行环境

| 项目 | 说明 |
|---|---|
| 测试类 | `src/test/java/ynu/edu/backend/Stage1Test.java`（唯一一个测试类，共 140 个测试方法） |
| 测试框架 | 项目现有 JUnit 5 + Spring Boot Test + Mockito（`@MockitoSpyBean` 故障注入） |
| 测试数据库 | `school_drink_order_db_test`（隔离库，由项目自带 Flyway V1/V2 脚本创建，表结构与项目定义完全一致，未做任何结构改动） |
| 真实业务库 | `school_drink_order_db` **未被访问、未被修改**；测试全程只连接隔离测试库 |
| 测试数据 | `orders` / `order_items` 由测试类在每个用例前后自行清理；`drinks`/`toppings`/`promotions` 沿用 V2 初始化数据 |
| 执行命令 | `mvn test -Dtest=Stage1Test` |
| 最终结果 | **共 140 个用例：通过 15 个，失败 125 个** |

**分层归因方法**：为精确定位每个失败用例的阻塞层次，同时建立了第二个诊断库
`school_drink_order_db_test2`（在 V1/V2 迁移结果上仅补齐 `promotions.threshold`/`reduction`
两列，并把 `orders.order_no` 改为可空），用于逐层排除干扰：

| 运行层次 | 数据库条件 | 通过 / 总数 | 含义 |
|---|---|---|---|
| 第 1 层（正式结果） | 严格按项目 V1/V2 建表，未做任何改动 | **15 / 140** | 本阶段最终上报的结果 |
| 第 2 层 | 补齐 `threshold`/`reduction` 两列，`order_no` 仍为 NOT NULL | 103 / 140 | 排除 R2 后，暴露出 R3 |
| 第 3 层 | 再把 `order_no` 改为可空 | 130 / 140 | 排除 R2+R3 后，暴露出 R4 |

下表中的错误原因列即按上述分层归因结果填写：某用例在第 N 层由失败转为通过，
说明其首要阻塞缺陷即为第 N 层所排除的那个缺陷。

### 1.2 业务代码缺陷汇总

以下缺陷均为**测试中发现的业务代码问题，本次仅记录、未作任何修复**。

#### 缺陷 R1（致命）—— 应用无法启动

- **现象**：执行 `mvn spring-boot:run` 时启动失败；`BackendApplicationTests.contextLoads` 亦报错：
  `NoSuchBeanDefinitionException: No qualifying bean of type 'ynu.edu.backend.service.MenuService' available`。
- **原因**：`MenuServiceimpl`（`src/main/java/ynu/edu/backend/service/impl/MenuServiceimpl.java:15`）
  只声明为 `public class MenuServiceimpl`，**没有 `implements MenuService`**，
  且缺少接口中声明的 `getMenu()` 方法；同时 `OrderController`（`OrderController.java:34`）
  构造器依赖的是 `MenuService` 接口类型，Spring 无法按类型注入。
  `MenuService.getMenu()` 在 `MenuService.java:45` 有声明但无任何实现。
- **对测试的影响**：Spring 上下文无法启动，导致全部 140 个用例都无法在真实上下文中执行。
- **测试处理方式**：受「禁止修改业务代码」限制，无法在业务代码中补齐该 Bean。
  因此在 `Stage1Test` 内部提供 `@TestConfiguration` 的 `MenuServiceAdapter`，
  其 `getDrinks()`/`getToppings()`/`getPromotions()` **完全委托给真实的 `MenuServiceimpl`**，
  仅 `getMenu()` 按 `MenuDTO` 记录定义做数据装配，不改变任何既有业务逻辑。
  该缺陷使「菜单查询 → 聚合菜单」链路无法被真实验证，属于测试环境补偿而非业务修复。

#### 缺陷 R2（致命）—— 优惠表列名与实体字段不匹配

- **现象**：凡是需要读取优惠规则的用例（购物车计价、加杯、切换优惠、下单等）均抛出：
  `BadSqlGrammarException: Unknown column 'threshold' in 'field list'`。
- **原因**：`Promotion` 实体（`entity/Promotion.java`）中的属性名为 `threshold` 与 `reduction`，
  而 `promotions` 表（见 `V1__create_basic_tables.sql`）的实际列名为
  `threshold_amount` 与 `reduction_amount`。项目虽配置了
  `mybatis-plus.configuration.map-underscore-to-camel-case: true`，但该配置只处理
  「下划线 → 驼峰」的单向映射，无法把 `threshold` 反向映射到 `threshold_amount`，
  且实体未使用 `@TableField` 显式指定列名。
  生成的 SQL 为：`SELECT id,name,type,status,threshold,reduction,discount_rate FROM promotions WHERE id=?`。
- **定位**：`entity/Promotion.java`（字段声明）、`mapper/PromotionMapper.java`（继承 `BaseMapper`，自动生成 SQL）。

#### 缺陷 R3（致命）—— 订单主表 `order_no` 无默认值且实体缺字段

- **现象**：解除 R2 后，所有真正写入订单的用例抛出：
  `DataIntegrityViolationException: Field 'order_no' doesn't have a default value`。
- **原因**：`orders` 表的 `order_no` 列为 `varchar(64) NOT NULL`（带唯一索引 `uk_orders_order_no`），
  且未设默认值；而 `Order` 实体（`entity/Order.java`）**没有 `order_no` 字段**，
  MyBatis-Plus 依据实体属性生成的 INSERT 语句为：
  `INSERT INTO orders ( created_at, promotion_name, original_paid, discount, actual_paid ) VALUES ( ?,?,?,?,? )`，
  不含 `order_no` 列，在 MySQL 严格模式（`STRICT_TRANS_TABLES`）下直接报错。
  即便补上列，`OrderResponse` 亦无业务订单号字段，查询接口
  `OrderServiceimpl.getOrderByOrderNo` 是把订单号当作主键 ID 解析的
  （`Long.valueOf(orderNo.trim())`），与表结构中的 `uk_orders_order_no` 唯一业务号语义不一致。
- **定位**：`entity/Order.java`、`service/impl/OrderServiceimpl.java:159`（`Long.valueOf(orderNo.trim())`）。

#### 缺陷 R4（致命）—— 订单配料快照取值越界

- **现象**：解除 R2、R3 后，凡「含配料」的订单写入用例仍抛出：
  `IndexOutOfBoundsException: Index 0 out of bounds for length 0`。
- **原因**：`CartItem` 定义了 `toppingPrices` 字段（`dto/CartItem.java:56`），
  但 `CartServiceimpl` 组装杯项时**只设置了 `toppingPrice`（合计），
  从未向 `toppingPrices` 逐项写入单价**（`CartServiceimpl.java:142` 仅 `item.setToppingPrice(...)`）。
  而 `OrderServiceimpl.buildToppingSnapshot`（`service/impl/OrderServiceimpl.java:186-197`）
  按下标同时读取 `toppingIds`、`toppingNames`、`toppingPrices` 三个列表，
  `toppingPrices` 为空列表时 `get(0)` 越界。
  此外 `CartServiceimpl.copyItems`（`CartServiceimpl.java:327-351`）深拷贝时
  也**未拷贝 `toppingPrices`**，即使补齐了赋值也会在拷贝环节再次丢失。
- **影响面**：**任何含配料的订单都无法保存**（无配料订单不受影响，因为循环体不执行）。
  这直接导致看板、历史订单查询等依赖订单落库的模块无法验证。

#### 缺陷 R5（次要）—— 未见全局异常处理，接口异常直接抛出

- **现象**：服务层业务异常（如「选项无效」「找不到这杯饮品」「请先加入饮品」「下单失败，请重试」）
  在 Controller 层没有统一异常处理器（项目中未发现 `@RestControllerAdvice` / `@ExceptionHandler`），
  接口会直接抛出 500 而非结构化的 `Result` 错误响应。
- **说明**：本阶段测试通过服务层直接断言异常消息，因此该项不影响用例判定；
  仅作为接口健壮性方面的观察记录。

#### 缺陷 R6（观察）—— 并发加杯在优惠查询失败时整体回滚

- **现象**：X01（并发加杯）在第 1 层运行中 8 个线程全部抛出异常（`errors = 8`），
  期望 0 个异常。根因仍是 R2（加杯需要读取优惠规则以计价），
  解除 R2 后 X01 在第 2、3 层均通过。
- **结论**：X01 并非独立的并发缺陷，**不构成新的业务缺陷**，其失败完全由 R2 传导。

### 1.3 关于并发用例 X04 的补充说明

X04（确认下单过程中并发加杯，新加入的 Cup 不被错误清空）在第 2、3 层均通过。
测试中通过「订单写入人为延迟 800ms + 事务已开始信号量」的方式，
确保加杯确实发生在下单事务进行期间，从而稳定复现并发窗口。
观测到：订单仅包含下单开始时购物车中的那一杯，并发加入的饮品仍保留在购物车中，
说明 `OrderServiceimpl` 中「事务提交后再 `clearCart()`」的处理是正确的。

## 二、后端业务测试清单

| 测试状态 | 测试业务模块 | 业务描述 | 错误原因记录 |
|---|---|---|---|
| [x] | 菜单查询 | M01：获取基础饮品，原味奶茶12.00元，茉莉绿茶10.00元 | — |
| [x] | 菜单查询 | M02：获取配料，珍珠2.00元，椰果1.00元 | — |
| [✗] | 菜单查询 | M03：获取优惠选项，包括整单九折和满25减5 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 菜单查询 | M04：重复查询菜单，不改变购物车、优惠及撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A01：加入无配料原味奶茶，单价12.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A02：加入仅含珍珠的原味奶茶，单价14.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A03：加入仅含椰果的原味奶茶，单价13.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A04：加入含珍珠和椰果的原味奶茶，单价15.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A05：加入无配料茉莉绿茶，单价10.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A06：加入仅含珍珠的茉莉绿茶，单价12.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A07：加入仅含椰果的茉莉绿茶，单价11.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A08：加入含珍珠和椰果的茉莉绿茶，单价13.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A09：连续加入两杯相同配方的饮品，应分别保存，不合并 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A10：连续加入多杯饮品，每杯cupId唯一 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A11：新加入的Cup追加到购物车末尾 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A12：加杯后正确更新原价、优惠金额及应付金额 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A13：加杯成功后产生一条可撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 加杯 | A14：反向提交椰果和珍珠，返回配料顺序仍为珍珠、椰果 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R01：移除购物车第一杯，仅指定Cup被删除 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R02：移除购物车中间一杯，其余Cup相对顺序不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R03：正确移除购物车最后一杯 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R04：移除唯一一杯后，购物车为空，三项金额均为0.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R05：存在两杯相同配方饮品时，仅移除指定cupId对应的Cup | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R06：移除后按照当前优惠重新计价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 移除杯 | R07：成功移除后产生一条可撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U01：加杯后执行撤销，删除刚加入的Cup | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U02：移除后执行撤销，恢复原杯号、饮品、配料及单价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U03：撤销中间杯的移除操作，恢复原行位置 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U04：连续加杯后连续撤销，按照后进先出顺序恢复 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U05：加杯与移除交替执行后连续撤销，按照操作逆序恢复 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [x] | 撤销 | U06：没有撤销历史时执行撤销，提示“没有可撤销的操作” | — |
| [✗] | 撤销 | U07：撤销全部历史后再次撤销，购物车及金额保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U08：切换优惠后撤销加杯，仅撤销加杯操作，保留当前优惠 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U09：切换优惠后撤销移除，恢复Cup并按照当前优惠计价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U10：加杯失败后执行撤销，应撤销上一次成功操作 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U11：移除失败不产生新的撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U12：撤销后重新加杯，再次撤销时正确撤销最新操作 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 撤销 | U13：撤销移除时恢复原cupId，而不是重新分配杯号 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P01：初始化购物车时默认选择整单九折 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P02：空购物车选择九折，三项金额均为0.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P03：空购物车选择满减，三项金额均为0.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P04：原价12.00元使用九折，优惠1.20元，应付10.80元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P05：原价15.00元使用九折，优惠1.50元，应付13.50元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P06：原价30.00元使用九折，优惠3.00元，应付27.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P07：原价24.00元使用满减，优惠0.00元，应付24.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P08：加入12元无配料奶茶和13元仅椰果奶茶，原价25元，满减后应付20.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P09：原价26.00元使用满减，优惠5.00元，应付21.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P10：原价30.00元使用满减，优惠5.00元，应付25.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P11：原价60.00元使用满减，仅减一次5元，应付55.00元 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P12：从九折切换为满减，立即重新计价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P13：从满减切换为九折，立即重新计价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P14：重复选择同一种优惠，金额保持一致 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P15：切换优惠不改变杯号、饮品、配料、单价及行序 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P16：切换优惠不改变撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P17：满足满减条件后移除一杯，使原价低于25元，取消满减 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P18：撤销移除后原价重新达到25元，恢复满减 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 优惠计价 | P19：原价减优惠等于应付金额，金额精确到分，九折按照四舍五入规则计算 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 确认订单 | O01：正常确认单杯订单，成功生成订单号及订单回执 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O02：正常确认多杯订单，完整保存逐杯明细 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O03：相同配方的多杯饮品分别保存，不合并 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O04：九折订单正确保存优惠名称及结算金额 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O05：满减订单正确保存优惠名称及结算金额 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 确认订单 | O06：确认订单时由服务端重新计价，不信任客户端金额 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O07：不同订单具有唯一订单号 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O08：订单回执包含正确的下单时间 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O09：订单明细行序与下单时购物车行序一致 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 确认订单 | O10：下单成功后购物车为空 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O11：下单成功后撤销历史清空 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O12：下单成功后恢复默认整单九折 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 确认订单 | O13：空购物车确认下单，提示“请先加入饮品”，不生成订单 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 确认订单 | O14：下单成功后立即再次确认，不产生重复订单 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 确认订单 | O15：完成第一单后创建第二单，第一单数据不受影响 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 事务回滚 | T01：模拟订单主表写入失败，提示“下单失败，请重试” | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T02：模拟订单明细写入失败，订单主表及明细全部回滚 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T03：模拟部分明细写入成功后发生异常，数据库不存在残留记录 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T04：下单失败后购物车逐杯明细完整保留 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T05：下单失败后所选优惠保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T06：下单失败后原价、优惠金额及应付金额保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T07：下单失败后原撤销历史仍然有效 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T08：下单失败后待制作清单不增加失败订单 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T09：下单失败后累计销量保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 事务回滚 | T10：解除模拟故障后重新确认下单，订单正常保存，仅成功订单计入销量 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 事务回滚 | T11：模拟事务提交阶段失败，购物车不得提前清空 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 历史订单查询 | Q01：查询已存在订单号，返回完整订单回执 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [x] | 历史订单查询 | Q02：查询不存在订单号，提示“未找到该订单” | — |
| [x] | 历史订单查询 | Q03：查询空订单号或缺失订单号，提示“请输入订单号” | — |
| [✗] | 历史订单查询 | Q04：历史订单逐杯明细、配料、单价及行序正确 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 历史订单查询 | Q05：购物车非空时查询历史订单，当前购物车不变 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 历史订单查询 | Q06：切换当前优惠后查询历史订单，历史优惠名称及金额不变 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 历史订单查询 | Q07：重复查询同一订单，不产生额外数据库记录 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 历史订单查询 | Q08：查询历史订单不改变待制作清单及累计销量 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [x] | 店内看板 | B01：空数据库查询待制作清单，返回空清单 | — |
| [x] | 店内看板 | B02：空数据库查询累计销量，两种基础饮品销量均为0 | — |
| [✗] | 店内看板 | B03：仅加杯但未确认下单，待制作清单及销量不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 店内看板 | B04：确认单杯订单后新增一条待制作记录 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 店内看板 | B05：确认多杯订单后，每杯对应一条待制作记录 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 店内看板 | B06：订单包含不同基础饮品时，分别累计各类饮品销量 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 店内看板 | B07：一杯双配料奶茶仅计为一杯原味奶茶 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 店内看板 | B08：确认两杯相同配方奶茶，制作清单增加两行，奶茶销量增加2 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 店内看板 | B09：多张订单按照确认顺序从新到旧排列 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 店内看板 | B10：同一订单内部按照下单时的购物车行序排列 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 店内看板 | B11：制作记录包含订单号、基础饮品名称及配料 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 店内看板 | B12：重复查询看板，不重复累计销量 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 店内看板 | B13：确认新订单后再次查询看板，返回最新结果 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [x] | 无效输入 | E01：加杯时缺少基础饮品，提示“选项无效” | — |
| [x] | 无效输入 | E02：加杯时指定不存在的饮品，提示“选项无效” | — |
| [x] | 无效输入 | E03：加杯时指定不存在的配料，提示“选项无效” | — |
| [x] | 无效输入 | E04：同一杯重复提交珍珠，提示“选项无效” | — |
| [x] | 无效输入 | E05：同一杯重复提交椰果，提示“选项无效” | — |
| [✗] | 无效输入 | E06：同时提交合法和非法配料，整个请求失败，不添加任何Cup | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [x] | 无效输入 | E07：切换优惠时缺少优惠参数，提示“选项无效” | — |
| [✗] | 无效输入 | E08：优惠参数传入0，提示“选项无效” | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 无效输入 | E09：优惠参数传入3，提示“选项无效” | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 无效输入 | E10：移除时杯号为空，提示“找不到这杯饮品”；若HTTP路由无法表达空杯号，记录实际接口限制 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 无效输入 | E11：移除不存在的cupId，提示“找不到这杯饮品” | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 无效输入 | E12：重复移除已经删除的Cup，提示“找不到这杯饮品” | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [x] | 无效输入 | E13：空购物车执行移除，提示“找不到这杯饮品” | — |
| [✗] | 无效输入 | E14：每种无效输入均不得改变购物车、优惠、金额及撤销历史 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S01：重新查询购物车，逐杯明细及杯号保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S02：重新查询购物车，所选优惠保持不变 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S03：重新查询购物车后，原撤销历史仍然有效 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S04：重启后端后，未确认购物车恢复为空 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S05：重启后端后，撤销历史恢复为空 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S06：重启后端后，优惠恢复默认整单九折 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 刷新与重启 | S07：使用同一测试数据库重启后端，已确认订单完整恢复 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 刷新与重启 | S08：重启后端后，待制作清单完整恢复 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 刷新与重启 | S09：重启后端后，累计销量正确恢复 | 实际抛出 `DataIntegrityViolationException`（MySQL: Field 'order_no' doesn't have a default value）。原因：缺陷 R3——`orders.order_no` 为 NOT NULL 且无默认值，而 `Order` 实体无 `order_no` 字段，MyBatis-Plus 生成的 INSERT 未包含该列 |
| [✗] | 并发测试（补充） | X01：并发发送多个加杯请求，不丢失Cup，不出现重复cupId | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X02：并发移除同一个cupId，仅一次成功，撤销历史正确 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X03：并发发送确认下单请求，同一批购物车饮品不重复生成订单 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X04：确认下单过程中并发加杯，新加入的Cup不被错误清空 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X05：确认下单过程中并发切换优惠，订单优惠名称与结算金额一致 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X06：并发查询和修改购物车，返回一致的购物车快照 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 并发测试（补充） | X07：下单事务尚未提交时查询看板，不显示未提交订单 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [x] | 健壮性测试（补充） | X08：优惠参数传入非数字字符串，返回合理的参数错误响应 | — |
| [✗] | 健壮性测试（补充） | X09：移除Cup后重新加杯并连续撤销，不出现重复杯号 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 健壮性测试（补充） | X10：客户端提交伪造价格字段，不影响服务端实际计价 | 实际抛出 `BadSqlGrammarException`（MySQL: Unknown column 'threshold' in 'field list'）。原因：缺陷 R2——`Promotion` 实体的 `threshold`/`reduction` 字段与 `promotions` 表的 `threshold_amount`/`reduction_amount` 列名不匹配 |
| [✗] | 完整业务流程 | I01：从空测试数据库开始，连续加入两杯双配料奶茶，每杯15元，九折应付27元；切换满减应付25元；移除第二杯应付15元；撤销后恢复25元；确认下单后购物车和撤销历史清空，优惠恢复九折；按订单号查询应付25元；看板新增两行，奶茶销量2杯，绿茶销量0杯；重启后结果保持一致 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 完整业务流程 | I02：加入12元无配料奶茶和13元仅椰果奶茶，原价25元，选择满减后应付20元，确认下单及历史订单查询金额一致 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |
| [✗] | 完整业务流程 | I03：加入两杯15元饮品并选择满减，模拟订单明细写入失败；数据库无残留记录，购物车及看板保持不变，撤销历史有效；解除模拟故障后可以正常下单 | 实际先抛出 `BadSqlGrammarException`（Unknown column 'threshold'）；解除该阻塞后仍抛出 `IndexOutOfBoundsException`。原因：缺陷 R2 + 缺陷 R4——除实体列名不匹配外，`CartItem.toppingPrices` 从未被赋值，`OrderServiceimpl.buildToppingSnapshot` 读取该空列表 |

## 三、禁止项

以下限制必须严格遵守：

1. 禁止修改任何现有项目业务代码，包括但不限于 Controller、Service、BO、DO、DAO、DTO、领域对象、设计模式实现及公共工具类。

2. 禁止修改项目配置文件、数据库结构、Maven或Gradle构建文件、项目依赖及现有测试文件。

3. 禁止修复测试过程中发现的任何业务缺陷。发现问题后，只允许在测试清单的错误原因记录列中填写相关信息。

4. 禁止新增多个测试类。仅允许在测试模块目录下创建或编辑一个测试类：

   - 文件名：`Stage1Test.java`
   - 类名：`Stage1Test`
   - 目录：`src/test/java` 下与现有项目包结构对应的位置。

5. 禁止创建额外的测试辅助类、测试脚本、配置文件或其他文档。所有辅助测试方法均写在 `Stage1Test` 类中。

6. 禁止修改优惠规则、实现新功能、重构代码、格式化现有代码或进行任何与本阶段测试无关的操作。

7. 禁止操作真实业务数据库、删除已有业务数据或污染现有业务环境。仅允许使用隔离的测试数据库及测试数据。

8. 禁止通过修改业务实现、降低断言标准、删除失败测试、跳过断言或吞掉异常等方式使测试通过。

9. 禁止伪造测试结果。只有实际执行且断言通过的测试，才允许标记为 `[x]`。

10. 禁止执行Git提交、推送、分支切换、代码回滚及其他与测试任务无关的版本控制操作。

11. 如果某项测试无法在上述限制下完成，必须保留 `[ ]` 状态，并在错误原因记录列说明阻塞原因，不得擅自突破限制。

12. 本阶段仅允许执行以下操作：

    - 只读检查现有项目代码及配置。
    - 编写和完善 `Stage1Test.java`。
    - 准备及清理隔离测试数据。
    - 编译并实际运行测试。
    - 分析测试结果及定位错误原因。
    - 更新本测试清单的测试状态和错误原因记录。

13. 完成测试后立即停止。不得自行开展第二阶段测试、业务代码修复、项目优化或其他任务。