
drink-order-sys-backend
│
├── pom.xml
│
└── src
    ├── main
    │   ├── java/ynu/edu/backend
    │   │   ├── BackendApplication.java
    │   │   │
    │   │   ├── config
    │   │   │   └── MybatisPlusConfig.java
    │   │   │
    │   │   ├── controller
    │   │   │   ├── MenuController.java
    │   │   │   ├── CartController.java
    │   │   │   ├── OrderController.java
    │   │   │   └── DashboardController.java
    │   │   │
    │   │   ├── entity
    │   │   │   ├── Drink.java
    │   │   │   ├── Topping.java  # 小料
    │   │   │   ├── Order.java    
    │   │   │   ├── OrderItem.java
    │   │   │   └── Promotion.java
    │   │   │
    │   │   ├── mapper       # DAO，负责数据库读写。
    │   │   │   ├── DrinkMapper.java
    │   │   │   ├── ToppingMapper.java
    │   │   │   ├── OrderMapper.java
    │   │   │   └── OrderItemMapper.java
    │   │   │
    │   │   ├── service
    │   │   │   ├── MenuService.java
    │   │   │   ├── CartService.java
    │   │   │   ├── OrderService.java
    │   │   │   └── DashboardService.java
    │   │   │
    │   │   ├── strategy
    │   │   │   ├── DiscountStrategy.java
    │   │   │   ├── DiscountStrategyImpl.java
    │   │   │   └── FullReductionStrategy.java
    │   │   │
    │   │   └── dto
    │   │       ├── CartRequest.java
    │   │       └── OrderResponse.java
    │   │
    │   └── resources
    │         ├── application.yml
    |         └─ db/migration/  # Flyway 可以理解成一个数据库版本管理工具
    |                 └─ V1__create_basic_tables.sql         
    │
    └── test
        └── java
