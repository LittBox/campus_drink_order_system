3. 五张实体表总览| 实体类    | 数据库表    | 主要职责               | 关系                                       |
   | --------- | ----------- | ---------------------- | ------------------------------------------ |
   | Drink     | drinks      | 基础饮品目录及基础单价 | 菜单数据；下单时复制到 OrderItem           |
   | Topping   | toppings    | 可选配料目录及配料单价 | 菜单数据；下单时复制到 OrderItem JSON 快照 |
   | Promotion | promotions  | 可选整单优惠规则参数   | 供计价策略选择；订单保存优惠快照           |
   | Order     | orders      | 订单主信息和结算结果   | 一张订单包含多条 OrderItem                 |
   | OrderItem | order_items | 一杯饮品的历史明细     | 多条明细属于一张 Order                     |
4. 实体字段设计
   4.1 Drink：基础饮品实体
   表名：drink。仅描述饮品自身，不保存促销价、会员价、库存、销量等本次作业未要求的经营属性。| 字段 / Java 属性 | 数据库类型    | 约束/映射          | 设计原因                                   |
   | ---------------- | ------------- | ------------------ | ------------------------------------------ |
   | id               | Long          | PK, AUTO_INCREMENT | 饮品唯一标识，供菜单查询及购物车请求引用。 |
   | name             | VARCHAR(50)   | NOT NULL           | 保存原味奶茶、茉莉绿茶等名称。             |
   | category         | VARCHAR(30)   | NOT NULL           | 简单分类展示；本作业无需额外分类表。       |
   | basePrice        | DECIMAL(10,2) | NOT NULL           | 饮品基础单价；明确与优惠计算分离。         |
   | status           | TINYINT       | NOT NULL DEFAULT 1 | 控制饮品是否可选，避免删除历史引用。       |

不保留 member_price、cost、stock、sales、image、nutrition、is_recommend 等字段：会员、成本、库存、推荐及图片不是课程必做业务；销量应由已确认订单明细统计，不能在菜单实体中作为唯一事实来源。
4.2 Topping：配料实体

| 字段 / Java 属性 | 数据库类型    | 约束/映射          | 设计原因             |
| ---------------- | ------------- | ------------------ | -------------------- |
| id               | Long          | PK, AUTO_INCREMENT | 配料唯一标识。       |
| name             | VARCHAR(50)   | NOT NULL           | 例如珍珠、椰果。     |
| price            | DECIMAL(10,2) | NOT NULL           | 每份配料的加价金额。 |
| status           | TINYINT       | NOT NULL DEFAULT 1 | 控制配料是否可选。   |

作业规定每种配料每杯最多选择一份，因此当前不需要 quantity、库存或复杂配料规格字段。加杯请求中重复提交同一 toppingId 时由后端校验拒绝。
4.3 Promotion：整单优惠规则实体

| 字段 / Java 属性 | 数据库类型  | 约束/映射          | 设计原因                           |
| ---------------- | ----------- | ------------------ | ---------------------------------- |
| id               | Long        | PK, AUTO_INCREMENT | 优惠规则标识。                     |
| name             | VARCHAR(60) | NOT NULL           | 如“整单九折”“满25减5”。        |
| type             | TINYINT     | NOT NULL           | 1=折扣；2=满减，用于选择对应策略。 |
| status           | TINYINT     | NOT NULL DEFAULT 1 | 控制规则是否可选。                 |

Promotion 只保存规则数据，不负责算法。策略模式由 PromotionStrategy 接口及具体策略类承担。新增优惠算法时增加策略实现，并由策略注册/选择机制提供对应策略；不应把促销价写入 Drink。
4.4 Order：订单主实体

| 字段 / Java 属性 | 数据库类型    | 约束/映射          | 设计原因                 |
| ---------------- | ------------- | ------------------ | ------------------------ |
| id               | Long          | PK, AUTO_INCREMENT | 数据库内部主键。         |
| createdAt        | DATETIME      | NOT NULL           | 记录确认下单时间。       |
| promotionName    | VARCHAR(60)   | NOT NULL           | 保存下单时优惠名称快照。 |
| originalPaid     | DECIMAL(10,2) | NOT NULL           | 下单时原价合计。         |
| discount         | DECIMAL(10,2) | NOT NULL           | 下单时优惠金额。         |
| actualPaid       | DECIMAL(10,2) | NOT NULL           | 下单时最终应付金额。     |

4.5 OrderItem：逐杯订单明细实体

| 字段 / Java 属性 | 数据库类型    | 约束/映射           | 设计原因                                 |
| ---------------- | ------------- | ------------------- | ---------------------------------------- |
| id               | Long          | PK, AUTO_INCREMENT  | 明细唯一标识。                           |
| orderId          | BIGINT        | FK → order_info.id | 标识明细所属订单。                       |
| lineNo           | INT           | NOT NULL            | 保存下单时购物车行序，保证同单逐杯顺序。 |
| drinkName        | VARCHAR(50)   | NOT NULL            | 饮品名称快照，避免菜单改名影响历史订单。 |
| unitPrice        | DECIMAL(10,2) | NOT NULL            | 该杯含配料后的下单单价。                 |
| toppingList      | JSON          | NOT NULL            | 该杯配料名称、价格的 JSON 快照。         |

toppingList示例：[{"id":1,"name":"珍珠","price":2.00},{"id":2,"name":"椰果","price":1.00}]。单杯价格等于基础饮品基础价加所选配料价格。由于当前只需展示历史配料明细，不要求按历史配料做复杂统计，JSON 快照可以减少一张关联表。

6.1 关系说明

| 关系                 | 基数                 | 说明                                                                           |
| -------------------- | -------------------- | ------------------------------------------------------------------------------ |
| Order — OrderItem   | 1 对 0..N            | 一张订单可包含多杯饮品；每条订单明细必须且只属于一张订单。                     |
| Drink — OrderItem   | 逻辑上的来源关系     | 下单时读取 Drink，将名称和价格复制为订单快照；OrderItem 不依赖 Drink 表价格。  |
| Topping — OrderItem | 逻辑上的来源关系     | 下单时读取 Topping，将选中配料复制到 toppingList；历史展示不依赖当前配料价格。 |
| Promotion — Order   | 逻辑上的结算来源关系 | 结算时选择 Promotion 规则；Order 保存 promotionType ，避免规则变化影响旧订单。 |

 与业务功能的对应关系

| 业务功能         | 主要实体/对象                                | 数据处理说明                                                             |
| ---------------- | -------------------------------------------- | ------------------------------------------------------------------------ |
| 读取菜单         | Drink、Topping                               | 从菜单表读取当前可选饮品和配料及价格。                                   |
| 加杯、移除、撤销 | 内存 Cart、CartItem、Command；Drink、Topping | 按 ID 读取当前价格并形成购物车杯项；购物车和撤销历史保存在内存。         |
| 优惠切换与计价   | Promotion、PromotionStrategy、具体策略       | Promotion 提供规则参数，策略对象执行计算；购物车明细不因切换优惠而改变。 |
| 确认下单         | Order、OrderItem                             | 事务中保存订单主表、逐杯明细和配料快照。                                 |
| 按号查询         | Order、OrderItem                             | 根据 order_no 查询订单和逐杯历史快照。                                   |
| 待制作清单       | Order、OrderItem                             | 按订单时间倒序、明细行序排序。                                           |
| 累计销量         | Order、OrderItem                             | 仅统计已确认订单的明细杯数，按 drink_name 或保留的来源饮品标识汇总。     |
