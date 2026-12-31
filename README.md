# 课间茶社 · 校园饮品点单系统

![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=flat&logo=springboot&logoColor=white) ![MyBatis-Plus](https://img.shields.io/badge/MyBatis--Plus-2C6DB2?style=flat) ![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat&logo=mysql&logoColor=white) ![Vue](https://img.shields.io/badge/Vue-42B883?style=flat&logo=vuedotjs&logoColor=white)

系统包含两个 Vue 前端和一个 Spring Boot 后端。顾客在线点单，店员按杯制作、按单更新进度。

程序启动后：
| 模块 | 主要功能 | 本地地址 |
| --- | --- | --- |
| 顾客端 `customer/` | 选饮品和配料、撤销与重做、切换优惠、模拟支付、查询订单 | [打开顾客端](http://127.0.0.1:8081) |
| 商家端 `merchant/` | 查看经营概览、处理订单、维护饮品和配料、查看销售统计 | [打开商家端](http://127.0.0.1:8082) |
| 后端 `backend/` | 购物车计价、订单存储及统计接口 | [ Swagger UI](http://127.0.0.1:8080/api/test/hello) |

## 本地启动

准备 JDK 21、Maven 3.9、Node.js 22 和 MySQL 8。以下命令适用于 macOS / Linux。

**1. 先建库。** 启动 MySQL，在 MySQL 客户端执行：

```sql
CREATE DATABASE IF NOT EXISTS school_drink_order_db
  CHARACTER SET utf8mb4;
```

**2. 配置数据库连接。** 在项目根目录打开终端，用本机数据库账号替换占位值。该账号需要有在此库建表和读写数据的权限。

```bash
export TEA_DB_URL='jdbc:mysql://localhost:3306/school_drink_order_db?characterEncoding=UTF-8&serverTimezone=Asia/Shanghai'
export TEA_DB_USER='你的数据库用户名'
export TEA_DB_PASSWORD='你的数据库密码'
```

**3. 构建并启动。** 首次从源码运行时，在同一终端执行以下命令。后端启动时，Flyway 会在已建好的数据库中创建表并初始化数据。

```bash
(cd customer && npm ci && npm run build)
(cd merchant && npm ci && npm run build)
sh backend/build.sh
sh backend/start-all.sh
```

下次运行已有构建时，确认数据库环境变量已设置，执行 `sh backend/start-all.sh` 即可。**商家登录码可在后端启动终端的 `Staff code` 一行找到。** 若已设置 `TEA_ADMIN_KEY`，请使用该变量的值登录。

## 系统展示

**顾客端 · 饮品选购与下单**

![顾客端点单界面](assets/public/customer-UI/customer-4K.png)

| 商家端 · 经营概览 | 商家端 · 饮品管理 |
| --- | --- |
| ![经营概览](assets/public/merchant-UI/dashboard.png) | ![饮品管理](assets/public/merchant-UI/drinks-management.png) |
| **订单管理** | **销售统计** |
| ![订单管理](assets/public/merchant-UI/orders.png) | ![销售统计](assets/public/merchant-UI/sales-statistics.png) |
