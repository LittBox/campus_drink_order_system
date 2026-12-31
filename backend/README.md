# 课间茶社 · 后端与启动指南

## 一次启动三个服务

1. 在同一台电脑安装 Java 21 和 Node.js 22 或 24。请用 `java -version`、`node -v` 验证命令可用。解压三个 ZIP，确认 backend、customer、merchant 三个目录同级，目录中各有 start.sh 和 start.cmd。
2. Windows 双击 backend 下的 start-all.cmd。macOS 或 Linux 在三个目录的上一级执行 `sh backend/start-all.sh`。也可以在 backend 中运行 `node start-all.mjs`。
3. 等待后端检查通过，启动窗口显示两个网址。顾客打开 http://127.0.0.1:8081 ，店员打开 http://127.0.0.1:8082 。店员登录码在后端启动窗口的 Staff code 一行。也可在启动前设置环境变量 TEA_ADMIN_KEY，此时不打印固定登录码。Ctrl+C 停止。
4. 如果分别启动，先在 backend 目录执行 `java -jar tea.jar`，再到两个前端目录分别执行 `node start.mjs`，或分别双击各自的 start.cmd。无需安装 Maven、MySQL、npm 依赖即可运行预编译版。三个端口必须空闲。默认绑定本机回环地址。


## 数据库 MySQL 8.4

预先创建空的 utf8mb4 数据库 school_drink_order_db，或使用保留原 Flyway V1–V4 历史的同结构库。切勿直接在无迁移记录的非空库上启动。配置下列环境变量后再启动。

| 环境变量 | 含义 |
|---|---|
| SPRING_PROFILES_ACTIVE | mysql |
| TEA_DB_USER | 数据库用户名，默认 root |
| TEA_DB_PASSWORD | 必填，使用本地环境变量提供 |
| TEA_DB_URL | 可选，默认连接 localhost:3306/school_drink_order_db，时区 Asia/Shanghai |

示例为 macOS / Linux 的 Bash。在 backend 目录执行。
```bash
export SPRING_PROFILES_ACTIVE=mysql
export TEA_DB_USER=tea
read -rs -p "MySQL password " TEA_DB_PASSWORD
export TEA_DB_PASSWORD
sh start-all.sh
```

Flyway 沿用原 MySQL 脚本 V1–V4，增加 V5。新字段包含饮品图、制作状态和订单商品快照。旧订单原来没有制作状态，迁移后沿用原待制作语义，统一标为 PENDING，需在切换前核对旧单。旧商品关联按原名称匹配，历史缺失关联时保留名称和价格。H2 和 MySQL 分别存储，不自动同步。

## 开发

JDK 21、Maven 3.9.9 或更新 3.9 版本。执行 `mvn clean package`，用 `java -jar target/tea.jar` 运行新包。执行 build.cmd 或 `sh build.sh` 会同时将构建结果复制到工作目录的 tea.jar，供启动器使用。API 根地址 http://127.0.0.1:8080/api ，OpenAPI 路径 /api/doc，Swagger UI 路径 /api/test/hello 。

original-source.zip 保留原 Maven 文件、Java 源码和数据库脚本。原配置中的数据库密码已替换为环境变量。原始上传文件未改动。前端原包在 customer/original-frontend.zip。

### 扩展点

- 原有下单控制器、Mapper、优惠算法及事务保存流程继续使用。strategy/PromotionBinding 由 Spring 收集。增加新优惠算法时实现 DiscountStrategy，注册对应类型的 PromotionBinding 并增加匹配的数据库迁移。
- store/CartHistory 只保存加杯和移除前的杯项快照。撤销和重做按当前优惠计价，切换优惠不改变历史，新加杯或移除后清空重做分支，成功结算后清空历史。会话上限为 100 杯、100 步历史。结算时检查 X-Cart-Revision，避免前端多标签页用过期金额下单，旧客户端未传该头时仍支持原调用。
- store/CheckoutPolicy 校验饮品与配料的有效性、名称和价格。变更时拒绝提交、回滚并保留原购物车。
- store 包单独提供制作队列、菜单维护、图片、销售报表和店员校验。原 /api/dashboard 接口增加与店员端相同的登录码校验。新店员请求在 X-Staff-Key 头中提供登录码。

### 主要接口

| 请求 | 功能 |
|---|---|
| GET /api/menu/drinks、toppings、promotions | 顾客菜单与可选项 |
| GET /api/order/cart | 购物车、版本及可撤销/可重做状态 |
| POST /api/order/cart/items、DELETE /api/order/cart/items/{id} | 增减杯项 |
| POST /api/order/cart/undo、POST /api/order/cart/redo | 撤销与重做 |
| PUT /api/order/cart/discount?promotionId=2 | 更换优惠 |
| POST /api/order/confirm、GET /api/order/query?orderNo=1 | 模拟支付、查订单 |
| GET /api/staff/orders | 支持 date、number 或 open=true |
| POST /api/staff/orders/{id}/advance | JSON 请求体示例 {"from":"PENDING"} |
| GET /api/staff/menu | 全量菜单 |
| POST /api/staff/drinks、toppings、images | 保存基础资料、上传图片 |
| GET /api/staff/sales?start=yyyy-MM-dd&end=yyyy-MM-dd | 包含起止日期，最多 366 天 |
| GET /api/staff/cumulative | 累计杯数 |

### 验证

接口脚本会写入测试订单和饮品，仅在独立空库运行。例如把 tea.jar 复制到临时目录，在那里设置 TEA_ADMIN_KEY 并运行该 jar，另一个终端设置相同的环境变量后在本包目录执行 `node tests/smoke.mjs`。浏览器实测脚本位于 merchant/tests/flow.mjs，须另用干净测试库。

本版面向本地课程演示。商家端为单店共享码，顾客可按订单号查单，不具备按用户划分的订单访问权限。接入公网前需落实账号权限、订单归属、HTTPS 和数据备份。不含真实收款、微信 SDK、退款或配送。
