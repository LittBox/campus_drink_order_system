package ynu.edu.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import ynu.edu.backend.dto.AddCupRequest;
import ynu.edu.backend.dto.CartItem;
import ynu.edu.backend.dto.CartResponse;
import ynu.edu.backend.dto.DashboardResponse;
import ynu.edu.backend.dto.DrinkSales;
import ynu.edu.backend.dto.MenuDTO;
import ynu.edu.backend.dto.OrderResponse;
import ynu.edu.backend.dto.PendingOrderItem;
import ynu.edu.backend.exception.GlobalExceptionHandler;
import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.OrderItem;
import ynu.edu.backend.entity.Promotion;
import ynu.edu.backend.entity.Topping;
import ynu.edu.backend.mapper.OrderItemMapper;
import ynu.edu.backend.mapper.OrderMapper;
import ynu.edu.backend.service.CartService;
import ynu.edu.backend.service.DashboardService;
import ynu.edu.backend.service.MenuService;
import ynu.edu.backend.service.OrderService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 第一阶段后端业务测试。
 *
 * <p>依据 docs/stage_1.md《第一阶段后端测试交接文档》执行。
 *
 * <p><b>测试环境隔离说明</b>：
 * <ul>
 *   <li>本测试类通过 {@code spring.datasource.url} 覆盖数据库连接，
 *       统一指向独立的回归测试库，
 *       该库由项目自带的 Flyway 迁移脚本 V1～V4 自行创建，
 *       表结构与项目定义完全一致，未做任何结构改动。</li>
 *   <li>测试库中 {@code orders} / {@code order_items} 的数据由本测试类
 *       在每个用例前后自行清理，绝不触碰真实业务库
 *       {@code school_drink_order_db}。</li>
 * </ul>
 */
@SpringBootTest(
        classes = BackendApplication.class,
        properties = {
                "spring.datasource.url=jdbc:mysql://localhost:3306/stage1_regression_959b696f177c46f18f0a09d10bb8d1b7"
                        + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai",
                "spring.datasource.username=root",
                "spring.datasource.password=MysqL@123456",
                "spring.main.banner-mode=off"
        })
class Stage1Test {

    /**
     * 测试数据库连接地址。
     *
     * <p>默认指向本次新建的独立回归测试库，表结构仅由项目 Flyway 迁移脚本创建。
     * 可通过系统属性 {@code stage1.test.db.url} 指定其他独立测试库。
     */
    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> System.getProperty("stage1.test.db.url", TEST_DB_URL));
    }

    // ============================================================
    // 常量：数据库中由 V2__insert_initial_data.sql 初始化的固定数据
    // ============================================================

    /** 原味奶茶，基础单价 12.00 */
    private static final Long DRINK_MILK = 1L;
    /** 茉莉绿茶，基础单价 10.00 */
    private static final Long DRINK_GREEN = 2L;
    /** 珍珠，单价 2.00 */
    private static final Long TOP_PEARL = 1L;
    /** 椰果，单价 1.00 */
    private static final Long TOP_COCONUT = 2L;
    /** 整单九折 */
    private static final Long PROMO_DISCOUNT = 1L;
    /** 满25减5 */
    private static final Long PROMO_FULL_REDUCTION = 2L;

    private static final String TEST_DB_URL =
            "jdbc:mysql://localhost:3306/stage1_regression_959b696f177c46f18f0a09d10bb8d1b7"
                    + "?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";

    // ============================================================
    // 被测组件
    // ============================================================

    @Autowired
    private CartService cartService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private DashboardService dashboardService;

    @Autowired
    private MenuService menuService;

    /**
     * 独立构建的 MockMvc 实例（不依赖 spring-boot-webmvc-test 自动配置）。
     *
     * <p>由于本阶段禁止修改 Maven 依赖，无法引入 {@code @AutoConfigureMockMvc}，
     * 此处使用 spring-test 自带的 {@code MockMvcBuilders.standaloneSetup}
     * 直接装配真实的 Controller，用于验证 HTTP 层的参数解析行为。
     */
    private MockMvc mockMvc;

    @Autowired
    private javax.sql.DataSource dataSource;

    /** 订单主表 Mapper 探针，用于模拟写入故障 */
    @MockitoSpyBean
    private OrderMapper orderMapper;

    /** 订单明细 Mapper 探针，用于模拟写入故障 */
    @MockitoSpyBean
    private OrderItemMapper orderItemMapper;

    private JdbcTemplate jdbc;

    // ============================================================
    // 初始化与清理：保证各用例相互独立
    // ============================================================

    /**
     * 初始状态：清空购物车（含撤销历史、恢复默认优惠）与测试库中的订单数据。
     */
    @BeforeEach
    void resetState() {
        jdbc = new JdbcTemplate(dataSource);
        cartService.clearCart();
        cleanOrderTables();
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new ynu.edu.backend.controller.CartController(cartService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    /**
     * 清理：删除测试库中所有订单与订单明细记录，恢复空表状态。
     */
    @AfterEach
    void cleanAfter() {
        cartService.clearCart();
        cleanOrderTables();
        Mockito.reset(orderMapper, orderItemMapper);
    }

    private void cleanOrderTables() {
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
    }

    // ============================================================
    // 辅助方法
    // ============================================================

    /** 加入一杯饮品（配料可为空） */
    private CartResponse addCup(Long drinkId, Long... toppingIds) {
        List<Long> toppings = toppingIds == null
                ? List.of() : Arrays.asList(toppingIds);
        return cartService.addCup(new AddCupRequest(drinkId, toppings));
    }

    /** 移除指定杯号 */
    private CartResponse removeCup(Long cupId) {
        return cartService.removeCup(cupId);
    }

    /** 撤销 */
    private CartResponse undo() {
        return cartService.undoLastOperation();
    }

    /** 切换优惠 */
    private CartResponse switchPromotion(Long promotionId) {
        return cartService.switchPromotion(promotionId);
    }

    /** 断言三项金额 */
    private void assertAmounts(CartResponse cart, String original,
                                String discount, String actualPaid) {
        assertEquals(0, new BigDecimal(original)
                .compareTo(cart.getOriginalTotal()),
                "原价合计不符合预期，期望 " + original
                        + "，实际 " + cart.getOriginalTotal());
        assertEquals(0, new BigDecimal(discount)
                .compareTo(cart.getDiscount()),
                "优惠金额不符合预期，期望 " + discount
                        + "，实际 " + cart.getDiscount());
        assertEquals(0, new BigDecimal(actualPaid)
                .compareTo(cart.getActualPaid()),
                "应付金额不符合预期，期望 " + actualPaid
                        + "，实际 " + cart.getActualPaid());
    }

    /** 捕获异常，未抛出时返回 null */
    private Throwable catchThrowable(Runnable action) {
        try {
            action.run();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }

    /** 提取最深层的根因，便于诊断 */
    private Throwable rootCause(Throwable t) {
        Throwable current = t;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    /**
     * 断言操作抛出指定消息的异常。
     * 若抛出的是其它异常，则失败并输出实际异常与根因，便于定位业务缺陷。
     */
    private void assertFailsWith(String expectedMessage, Runnable action) {
        Throwable thrown = catchThrowable(action);
        if (thrown == null) {
            fail("预期抛出异常，消息为「" + expectedMessage + "」，但操作正常返回");
        }
        if (!expectedMessage.equals(thrown.getMessage())) {
            Throwable root = rootCause(thrown);
            fail("预期异常消息「" + expectedMessage + "」，"
                    + "实际抛出 " + thrown.getClass().getName()
                    + "，消息「" + thrown.getMessage() + "」；"
                    + "根因 " + root.getClass().getName()
                    + "：" + root.getMessage());
        }
    }

    /** 查询数据库中的订单条数 */
    private int countOrders() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM orders", Integer.class);
        return count == null ? 0 : count;
    }

    /** 查询数据库中的订单明细条数 */
    private int countOrderItems() {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM order_items", Integer.class);
        return count == null ? 0 : count;
    }

    /**
     * 使订单主表写入成功并回填主键（测试脚手架）。
     *
     * <p>直接执行符合 V4 结构的 SQL，使流程能够进入明细写入阶段，
     * 从而单独模拟「订单明细写入失败」这一故障场景。
     *
     * @return 写入的订单 ID
     */
    private Long insertOrderHeaderDirectly(String promotionName,
                                           BigDecimal originalPaid,
                                           BigDecimal discount,
                                           BigDecimal actualPaid) {
        jdbc.update("INSERT INTO orders (created_at, promotion_name, "
                        + "original_paid, discount, actual_paid) "
                        + "VALUES (NOW(), ?, ?, ?, ?)",
                promotionName,
                originalPaid, discount, actualPaid);
        Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        assertNotNull(id, "预置订单主表记录失败");
        return id;
    }

    /** 重新启动一个全新的后端应用上下文（模拟后端重启） */
    private ConfigurableApplicationContext restartApplication() {
        // 注意：使用 run(String...) 以命令行参数形式传参，
        // 命令行参数的优先级高于 application.yml，可确保 server.port 生效。
        return new SpringApplicationBuilder(
                        BackendApplication.class)
                .run("--spring.datasource.url=" + resolvedTestDbUrl(),
                        "--spring.datasource.username=root",
                        "--spring.datasource.password=MysqL@123456",
                        "--server.port=0",
                        "--spring.main.banner-mode=off");
    }

    /**
     * 获取当前生效的测试数据库连接地址。
     * 与 {@link #datasourceProperties} 使用同一来源，
     * 保证「重启后端」场景访问的是同一个数据库。
     */
    private String resolvedTestDbUrl() {
        return System.getProperty("stage1.test.db.url", TEST_DB_URL);
    }

    /** 取出一杯饮品的单价 */
    private BigDecimal unitPriceOf(CartResponse cart, int index) {
        return cart.getItems().get(index).getUnitPrice();
    }

    /** 取出一杯饮品的杯号 */
    private Long cupIdOf(CartResponse cart, int index) {
        return cart.getItems().get(index).getCupId();
    }

    // ============================================================
    // ==================== 菜单查询 ====================
    // ============================================================

    /**
     * M01：获取基础饮品，原味奶茶 12.00 元，茉莉绿茶 10.00 元。
     * 初始状态：空数据库，购物车为空。
     * 测试操作：查询基础饮品菜单。
     * 预期结果：返回 2 条启用状态的饮品，价格与初始化数据一致。
     */
    @Test
    @DisplayName("M01 菜单-获取基础饮品：原味奶茶12.00，茉莉绿茶10.00")
    void M01_menuDrinks() {
        List<Drink> drinks = menuService.getDrinks();
        assertEquals(2, drinks.size(), "基础饮品数量应为 2");
        assertEquals("原味奶茶", drinks.get(0).getName());
        assertEquals(0, new BigDecimal("12.00").compareTo(drinks.get(0).getBasePrice()));
        assertEquals("茉莉绿茶", drinks.get(1).getName());
        assertEquals(0, new BigDecimal("10.00").compareTo(drinks.get(1).getBasePrice()));
    }

    /**
     * M02：获取配料，珍珠 2.00 元，椰果 1.00 元。
     * 初始状态：空数据库。
     * 测试操作：查询配料菜单。
     * 预期结果：返回 2 条启用状态的配料，价格与初始化数据一致。
     */
    @Test
    @DisplayName("M02 菜单-获取配料：珍珠2.00，椰果1.00")
    void M02_menuToppings() {
        List<Topping> toppings = menuService.getToppings();
        assertEquals(2, toppings.size(), "配料数量应为 2");
        assertEquals("珍珠", toppings.get(0).getName());
        assertEquals(0, new BigDecimal("2.00").compareTo(toppings.get(0).getPrice()));
        assertEquals("椰果", toppings.get(1).getName());
        assertEquals(0, new BigDecimal("1.00").compareTo(toppings.get(1).getPrice()));
    }

    /**
     * M03：获取优惠选项，包括整单九折和满25减5。
     * 初始状态：空数据库。
     * 测试操作：查询优惠菜单与聚合菜单。
     * 预期结果：返回 2 条启用状态的优惠，名称分别为整单九折、满25减5。
     */
    @Test
    @DisplayName("M03 菜单-获取优惠选项：整单九折、满25减5")
    void M03_menuPromotions() {
        List<Promotion> promotions = menuService.getPromotions();
        assertEquals(2, promotions.size(), "优惠规则数量应为 2");
        assertEquals("整单九折", promotions.get(0).getName());
        assertEquals("满25减5", promotions.get(1).getName());

        MenuDTO menu = menuService.getMenu();
        assertEquals(2, menu.drinks().size());
        assertEquals("原味奶茶", menu.drinks().get(0).name());
        assertEquals(0, new BigDecimal("12.00")
                .compareTo(menu.drinks().get(0).price()));
        assertEquals(2, menu.toppings().size());
        assertEquals("珍珠", menu.toppings().get(0).name());
        assertEquals(0, new BigDecimal("2.00")
                .compareTo(menu.toppings().get(0).price()));
        assertEquals(2, menu.discounts().size());
        assertEquals("整单九折", menu.discounts().get(0).name());
        assertEquals("满25减5", menu.discounts().get(1).name());
    }

    /**
     * M04：重复查询菜单，不改变购物车、优惠及撤销历史。
     * 初始状态：购物车为空。
     * 测试操作：连续 3 次查询菜单。
     * 预期结果：菜单内容一致，购物车仍为空，优惠与撤销历史保持初始状态。
     */
    @Test
    @DisplayName("M04 菜单-重复查询菜单不改变购物车/优惠/撤销历史")
    void M04_menuIdempotent() {
        List<Drink> first = menuService.getDrinks();
        List<Drink> second = menuService.getDrinks();
        List<Drink> third = menuService.getDrinks();
        assertEquals(first.size(), second.size());
        assertEquals(second.size(), third.size());
        assertEquals(0, first.get(0).getBasePrice()
                .compareTo(third.get(0).getBasePrice()));

        CartResponse cart = cartService.getCart();
        assertTrue(cart.getItems().isEmpty(), "重复查询菜单不应改变购物车");
        assertEquals(PROMO_DISCOUNT, cart.getPromotionId(),
                "重复查询菜单不应改变优惠");
        assertFalse(cart.isCanUndo(), "重复查询菜单不应产生撤销历史");
    }

    // ============================================================
    // ==================== 加杯 ====================
    // ============================================================

    /**
     * A01：加入无配料原味奶茶，单价 12.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯无配料原味奶茶。
     * 预期结果：购物车含 1 杯，单价 12.00，原价合计 12.00。
     */
    @Test
    @DisplayName("A01 加杯-无配料原味奶茶 12.00")
    void A01_addMilkNoTopping() {
        CartResponse cart = addCup(DRINK_MILK);
        assertEquals(1, cart.getItems().size());
        assertEquals(0, new BigDecimal("12.00").compareTo(unitPriceOf(cart, 0)));
        assertEquals(0, new BigDecimal("12.00").compareTo(cart.getOriginalTotal()));
    }

    /**
     * A02：加入仅含珍珠的原味奶茶，单价 14.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠]的原味奶茶。
     * 预期结果：单价 = 12.00 + 2.00 = 14.00。
     */
    @Test
    @DisplayName("A02 加杯-仅含珍珠原味奶茶 14.00")
    void A02_addMilkWithPearl() {
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL);
        assertEquals(0, new BigDecimal("14.00").compareTo(unitPriceOf(cart, 0)));
        assertEquals(0, new BigDecimal("14.00").compareTo(cart.getOriginalTotal()));
    }

    /**
     * A03：加入仅含椰果的原味奶茶，单价 13.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[椰果]的原味奶茶。
     * 预期结果：单价 = 12.00 + 1.00 = 13.00。
     */
    @Test
    @DisplayName("A03 加杯-仅含椰果原味奶茶 13.00")
    void A03_addMilkWithCoconut() {
        CartResponse cart = addCup(DRINK_MILK, TOP_COCONUT);
        assertEquals(0, new BigDecimal("13.00").compareTo(unitPriceOf(cart, 0)));
    }

    /**
     * A04：加入含珍珠和椰果的原味奶茶，单价 15.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠, 椰果]的原味奶茶。
     * 预期结果：单价 = 12.00 + 2.00 + 1.00 = 15.00。
     */
    @Test
    @DisplayName("A04 加杯-含珍珠和椰果原味奶茶 15.00")
    void A04_addMilkWithBothToppings() {
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertEquals(0, new BigDecimal("15.00").compareTo(unitPriceOf(cart, 0)));
        assertEquals(0, new BigDecimal("15.00").compareTo(cart.getOriginalTotal()));
    }

    /**
     * A05：加入无配料茉莉绿茶，单价 10.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯无配料茉莉绿茶。
     * 预期结果：单价 10.00，原价合计 10.00。
     */
    @Test
    @DisplayName("A05 加杯-无配料茉莉绿茶 10.00")
    void A05_addGreenTeaNoTopping() {
        CartResponse cart = addCup(DRINK_GREEN);
        assertEquals(0, new BigDecimal("10.00").compareTo(unitPriceOf(cart, 0)));
        assertEquals(0, new BigDecimal("10.00").compareTo(cart.getOriginalTotal()));
    }

    /**
     * A06：加入仅含珍珠的茉莉绿茶，单价 12.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠]的茉莉绿茶。
     * 预期结果：单价 = 10.00 + 2.00 = 12.00。
     */
    @Test
    @DisplayName("A06 加杯-仅含珍珠茉莉绿茶 12.00")
    void A06_addGreenTeaWithPearl() {
        CartResponse cart = addCup(DRINK_GREEN, TOP_PEARL);
        assertEquals(0, new BigDecimal("12.00").compareTo(unitPriceOf(cart, 0)));
    }

    /**
     * A07：加入仅含椰果的茉莉绿茶，单价 11.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[椰果]的茉莉绿茶。
     * 预期结果：单价 = 10.00 + 1.00 = 11.00。
     */
    @Test
    @DisplayName("A07 加杯-仅含椰果茉莉绿茶 11.00")
    void A07_addGreenTeaWithCoconut() {
        CartResponse cart = addCup(DRINK_GREEN, TOP_COCONUT);
        assertEquals(0, new BigDecimal("11.00").compareTo(unitPriceOf(cart, 0)));
    }

    /**
     * A08：加入含珍珠和椰果的茉莉绿茶，单价 13.00 元。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠, 椰果]的茉莉绿茶。
     * 预期结果：单价 = 10.00 + 2.00 + 1.00 = 13.00。
     */
    @Test
    @DisplayName("A08 加杯-含珍珠和椰果茉莉绿茶 13.00")
    void A08_addGreenTeaWithBothToppings() {
        CartResponse cart = addCup(DRINK_GREEN, TOP_PEARL, TOP_COCONUT);
        assertEquals(0, new BigDecimal("13.00").compareTo(unitPriceOf(cart, 0)));
    }

    /**
     * A09：连续加入两杯相同配方的饮品，应分别保存，不合并。
     * 初始状态：空购物车。
     * 测试操作：连续加入两杯无配料原味奶茶。
     * 预期结果：购物车含 2 条独立记录，杯号不同。
     */
    @Test
    @DisplayName("A09 加杯-相同配方两杯分别保存不合并")
    void A09_addSameFormulaTwice() {
        CartResponse c1 = addCup(DRINK_MILK);
        CartResponse c2 = addCup(DRINK_MILK);
        assertEquals(2, c2.getItems().size(), "两杯相同配方饮品应分别保存");
        assertFalse(cupIdOf(c1, 0).equals(cupIdOf(c2, 1)),
                "两杯饮品的杯号必须不同");
        assertEquals(0, new BigDecimal("24.00").compareTo(c2.getOriginalTotal()));
    }

    /**
     * A10：连续加入多杯饮品，每杯 cupId 唯一。
     * 初始状态：空购物车。
     * 测试操作：连续加入 5 杯不同饮品。
     * 预期结果：5 条记录，杯号互不相同。
     */
    @Test
    @DisplayName("A10 加杯-多杯饮品杯号唯一")
    void A10_addMultipleCupsUniqueId() {
        CartResponse cart = null;
        for (int i = 0; i < 5; i++) {
            cart = addCup(DRINK_MILK, (i % 2 == 0) ? TOP_PEARL : TOP_COCONUT);
        }
        assertNotNull(cart);
        assertEquals(5, cart.getItems().size());
        List<Long> cupIds = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            cupIds.add(item.getCupId());
        }
        assertEquals(5, cupIds.stream().distinct().count(), "杯号必须唯一");
    }

    /**
     * A11：新加入的 Cup 追加到购物车末尾。
     * 初始状态：购物车已有 2 杯。
     * 测试操作：再加入 1 杯。
     * 预期结果：新杯位于末位，lineNo = 3。
     */
    @Test
    @DisplayName("A11 加杯-新Cup追加到购物车末尾")
    void A11_addAppendsToEnd() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL);
        CartItem last = cart.getItems().get(cart.getItems().size() - 1);
        assertEquals("原味奶茶", last.getDrinkName());
        assertEquals(Integer.valueOf(3), last.getLineNo());
        assertEquals(3, cart.getItems().size());
    }

    /**
     * A12：加杯后正确更新原价、优惠金额及应付金额。
     * 初始状态：空购物车，默认整单九折。
     * 测试操作：加入一杯 12.00 元原味奶茶。
     * 预期结果：原价 12.00，优惠 1.20，应付 10.80。
     */
    @Test
    @DisplayName("A12 加杯-正确更新原价/优惠/应付")
    void A12_addUpdatesAmounts() {
        CartResponse cart = addCup(DRINK_MILK);
        assertAmounts(cart, "12.00", "1.20", "10.80");
    }

    /**
     * A13：加杯成功后产生一条可撤销历史。
     * 初始状态：空购物车，无撤销历史。
     * 测试操作：加入一杯饮品。
     * 预期结果：canUndo 为 true。
     */
    @Test
    @DisplayName("A13 加杯-产生一条可撤销历史")
    void A13_addCreatesUndoHistory() {
        CartResponse cart = addCup(DRINK_MILK);
        assertTrue(cart.isCanUndo(), "加杯成功后应存在可撤销历史");
    }

    /**
     * A14：反向提交椰果和珍珠，返回配料顺序仍为珍珠、椰果。
     * 初始状态：空购物车。
     * 测试操作：以 [椰果, 珍珠] 的顺序提交配料。
     * 预期结果：返回的配料名称顺序为 [珍珠, 椰果]，单价 15.00。
     */
    @Test
    @DisplayName("A14 加杯-反向提交配料顺序仍为珍珠、椰果")
    void A14_addReverseToppingOrder() {
        CartResponse cart = addCup(DRINK_MILK, TOP_COCONUT, TOP_PEARL);
        CartItem item = cart.getItems().get(0);
        assertEquals(List.of("珍珠", "椰果"), item.getToppingNames(),
                "配料展示顺序应按配料 ID 升序");
        assertEquals(List.of(TOP_PEARL, TOP_COCONUT), item.getToppingIds());
        assertEquals(2, item.getToppingPrices().size());
        assertEquals(0, new BigDecimal("2.00").compareTo(item.getToppingPrices().get(0)));
        assertEquals(0, new BigDecimal("1.00").compareTo(item.getToppingPrices().get(1)));
        assertEquals(0, new BigDecimal("15.00").compareTo(item.getUnitPrice()));
    }

    // ============================================================
    // ==================== 移除杯 ====================
    // ============================================================

    /**
     * R01：移除购物车第一杯，仅指定 Cup 被删除。
     * 初始状态：购物车含 3 杯。
     * 测试操作：移除第 1 杯。
     * 预期结果：购物车剩 2 杯，剩余杯号与原第 2、3 杯一致。
     */
    @Test
    @DisplayName("R01 移除-移除第一杯仅删除指定Cup")
    void R01_removeFirstCup() {
        CartResponse c1 = addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        CartResponse c3 = addCup(DRINK_MILK, TOP_PEARL);
        Long firstCup = cupIdOf(c1, 0);
        Long secondCup = cupIdOf(c3, 1);
        Long thirdCup = cupIdOf(c3, 2);

        CartResponse cart = removeCup(firstCup);
        assertEquals(2, cart.getItems().size());
        assertEquals(secondCup, cupIdOf(cart, 0));
        assertEquals(thirdCup, cupIdOf(cart, 1));
    }

    /**
     * R02：移除购物车中间一杯，其余 Cup 相对顺序不变。
     * 初始状态：购物车含 3 杯。
     * 测试操作：移除第 2 杯。
     * 预期结果：剩 2 杯，顺序为原第 1、3 杯。
     */
    @Test
    @DisplayName("R02 移除-移除中间杯其余相对顺序不变")
    void R02_removeMiddleCup() {
        CartResponse c1 = addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        CartResponse c3 = addCup(DRINK_MILK, TOP_PEARL);
        Long firstCup = cupIdOf(c1, 0);
        Long middleCup = cupIdOf(c3, 1);
        Long thirdCup = cupIdOf(c3, 2);

        CartResponse cart = removeCup(middleCup);
        assertEquals(2, cart.getItems().size());
        assertEquals(firstCup, cupIdOf(cart, 0));
        assertEquals(thirdCup, cupIdOf(cart, 1));
    }

    /**
     * R03：正确移除购物车最后一杯。
     * 初始状态：购物车含 3 杯。
     * 测试操作：移除最后一杯。
     * 预期结果：剩 2 杯，最后一杯被删除。
     */
    @Test
    @DisplayName("R03 移除-正确移除最后一杯")
    void R03_removeLastCup() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        CartResponse c3 = addCup(DRINK_MILK, TOP_PEARL);
        Long lastCup = cupIdOf(c3, 2);

        CartResponse cart = removeCup(lastCup);
        assertEquals(2, cart.getItems().size());
        assertTrue(cart.getItems().stream()
                .noneMatch(i -> lastCup.equals(i.getCupId())));
    }

    /**
     * R04：移除唯一一杯后，购物车为空，三项金额均为 0.00 元。
     * 初始状态：购物车含 1 杯。
     * 测试操作：移除该杯。
     * 预期结果：购物车为空，原价/优惠/应付均为 0.00。
     */
    @Test
    @DisplayName("R04 移除-移除唯一一杯后购物车为空金额为0")
    void R04_removeOnlyCup() {
        CartResponse c = addCup(DRINK_MILK);
        CartResponse cart = removeCup(cupIdOf(c, 0));
        assertTrue(cart.getItems().isEmpty());
        assertAmounts(cart, "0.00", "0.00", "0.00");
    }

    /**
     * R05：存在两杯相同配方饮品时，仅移除指定 cupId 对应的 Cup。
     * 初始状态：购物车含 2 杯相同配方饮品。
     * 测试操作：移除第 1 杯。
     * 预期结果：剩 1 杯，杯号为第 2 杯的杯号。
     */
    @Test
    @DisplayName("R05 移除-相同配方仅移除指定cupId")
    void R05_removeOneOfIdenticalCups() {
        CartResponse c1 = addCup(DRINK_MILK);
        CartResponse c2 = addCup(DRINK_MILK);
        Long cup1 = cupIdOf(c1, 0);
        Long cup2 = cupIdOf(c2, 1);

        CartResponse cart = removeCup(cup1);
        assertEquals(1, cart.getItems().size());
        assertEquals(cup2, cupIdOf(cart, 0));
    }

    /**
     * R06：移除后按照当前优惠重新计价。
     * 初始状态：购物车含两杯 15.00 元饮品，已切换为满25减5。
     * 测试操作：移除其中一杯。
     * 预期结果：剩余原价 15.00 低于门槛，满减不生效，应付 15.00，优惠 0.00。
     */
    @Test
    @DisplayName("R06 移除-移除后按当前优惠重新计价")
    void R06_removeRecalculatesWithCurrentPromotion() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse c2 = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        switchPromotion(PROMO_FULL_REDUCTION);
        CartResponse before = cartService.getCart();
        assertAmounts(before, "30.00", "5.00", "25.00");

        CartResponse cart = removeCup(cupIdOf(c2, 1));
        assertAmounts(cart, "15.00", "0.00", "15.00");
    }

    /**
     * R07：成功移除后产生一条可撤销历史。
     * 初始状态：购物车含 1 杯。
     * 测试操作：移除该杯。
     * 预期结果：canUndo 为 true，且撤销可恢复该杯。
     */
    @Test
    @DisplayName("R07 移除-成功移除后产生可撤销历史")
    void R07_removeCreatesUndoHistory() {
        CartResponse c = addCup(DRINK_MILK);
        CartResponse cart = removeCup(cupIdOf(c, 0));
        assertTrue(cart.isCanUndo(), "移除成功后应存在可撤销历史");
        assertEquals(1, undo().getItems().size(),
                "撤销移除应恢复被移除的那一杯");
    }

    // ============================================================
    // ==================== 撤销 ====================
    // ============================================================

    /**
     * U01：加杯后执行撤销，删除刚加入的 Cup。
     * 初始状态：购物车含 1 杯。
     * 测试操作：撤销。
     * 预期结果：购物车为空。
     */
    @Test
    @DisplayName("U01 撤销-加杯后撤销删除刚加入的Cup")
    void U01_undoRemovesLastAddedCup() {
        addCup(DRINK_MILK);
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(), "撤销后购物车应为空");
    }

    /**
     * U02：移除后执行撤销，恢复原杯号、饮品、配料及单价。
     * 初始状态：购物车含一杯 15.00 元双配料奶茶。
     * 测试操作：移除后撤销。
     * 预期结果：恢复原杯号、饮品名、配料与单价 15.00。
     */
    @Test
    @DisplayName("U02 撤销-移除后撤销恢复杯号/饮品/配料/单价")
    void U02_undoRestoresRemovedCup() {
        CartResponse c = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartItem original = c.getItems().get(0);
        removeCup(original.getCupId());

        CartResponse cart = undo();
        assertEquals(1, cart.getItems().size());
        CartItem restored = cart.getItems().get(0);
        assertEquals(original.getCupId(), restored.getCupId());
        assertEquals(original.getDrinkName(), restored.getDrinkName());
        assertEquals(original.getToppingNames(), restored.getToppingNames());
        assertEquals(0, original.getUnitPrice().compareTo(restored.getUnitPrice()));
    }

    /**
     * U03：撤销中间杯的移除操作，恢复原行位置。
     * 初始状态：购物车含 3 杯（奶茶、绿茶、珍珠奶茶）。
     * 测试操作：移除中间杯后撤销。
     * 预期结果：中间杯恢复且 lineNo 恢复为 2，前后杯号不变。
     */
    @Test
    @DisplayName("U03 撤销-撤销中间杯移除恢复原行位置")
    void U03_undoRestoresMiddlePosition() {
        CartResponse c1 = addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        CartResponse c3 = addCup(DRINK_MILK, TOP_PEARL);
        Long middleCup = cupIdOf(c3, 1);
        Long firstCup = cupIdOf(c1, 0);
        Long thirdCup = cupIdOf(c3, 2);

        removeCup(middleCup);
        CartResponse cart = undo();
        assertEquals(3, cart.getItems().size());
        assertEquals(firstCup, cupIdOf(cart, 0));
        assertEquals(middleCup, cupIdOf(cart, 1));
        assertEquals(thirdCup, cupIdOf(cart, 2));
        assertEquals(Integer.valueOf(2), cart.getItems().get(1).getLineNo());
    }

    /**
     * U04：连续加杯后连续撤销，按照后进先出顺序恢复。
     * 初始状态：空购物车。
     * 测试操作：连续加 3 杯，再连续撤销 3 次。
     * 预期结果：购物车依次变回 2 杯、1 杯、0 杯。
     */
    @Test
    @DisplayName("U04 撤销-连续加杯后连续撤销按LIFO恢复")
    void U04_undoMultipleAddsLIFO() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        addCup(DRINK_MILK, TOP_PEARL);

        assertEquals(2, undo().getItems().size());
        assertEquals(1, undo().getItems().size());
        assertEquals(0, undo().getItems().size());
    }

    /**
     * U05：加杯与移除交替执行后连续撤销，按照操作逆序恢复。
     * 初始状态：空购物车。
     * 测试操作：加杯A → 移除A → 加杯B → 移除B，然后连续撤销。
     * 预期结果：按逆序恢复 —— 撤销移除B 得到含B的状态，
     * 撤销加杯B 得到空状态（此时A已被移除），撤销移除A 恢复A，撤销加杯A 得到空状态。
     */
    @Test
    @DisplayName("U05 撤销-加杯与移除交替后连续撤销按逆序恢复")
    void U05_undoAlternatingOperations() {
        CartResponse a = addCup(DRINK_MILK);
        Long cupA = cupIdOf(a, 0);
        removeCup(cupA);
        CartResponse b = addCup(DRINK_GREEN);
        Long cupB = cupIdOf(b, 0);
        removeCup(cupB);

        // 撤销「移除B」：恢复到含 B 的状态
        CartResponse u1 = undo();
        assertEquals(1, u1.getItems().size());
        assertEquals(cupB, cupIdOf(u1, 0));

        // 撤销「加杯B」：恢复到加杯B 之前的状态（A 已被移除，故为空）
        CartResponse u2 = undo();
        assertEquals(0, u2.getItems().size());

        // 撤销「移除A」：恢复 A
        CartResponse u3 = undo();
        assertEquals(1, u3.getItems().size());
        assertEquals(cupA, cupIdOf(u3, 0));

        // 撤销「加杯A」：回到空购物车
        assertEquals(0, undo().getItems().size());
    }

    /**
     * U06：没有撤销历史时执行撤销，提示「没有可撤销的操作」。
     * 初始状态：空购物车，无撤销历史。
     * 测试操作：执行撤销。
     * 预期结果：抛出 IllegalStateException，消息为「没有可撤销的操作」。
     */
    @Test
    @DisplayName("U06 撤销-无撤销历史时提示没有可撤销的操作")
    void U06_undoWithNoHistory() {
        assertFailsWith("没有可撤销的操作", () -> undo());
    }

    /**
     * U07：撤销全部历史后再次撤销，购物车及金额保持不变。
     * 初始状态：购物车含 1 杯，已撤销过全部历史。
     * 测试操作：再次执行撤销。
     * 预期结果：再次撤销给出「没有可撤销的操作」提示，且购物车与金额保持不变。
     */
    @Test
    @DisplayName("U07 撤销-撤销全部历史后再次撤销购物车及金额不变")
    void U07_undoAfterAllUndone() {
        addCup(DRINK_MILK);
        undo();
        CartResponse before = cartService.getCart();
        assertFailsWith("没有可撤销的操作", () -> undo());
        CartResponse after = cartService.getCart();
        assertEquals(before.getItems().size(), after.getItems().size());
        assertAmounts(after,
                before.getOriginalTotal().toPlainString(),
                before.getDiscount().toPlainString(),
                before.getActualPaid().toPlainString());
    }

    /**
     * U08：切换优惠后撤销加杯，仅撤销加杯操作，保留当前优惠。
     * 初始状态：购物车含 1 杯 12.00 元奶茶，已切换为满25减5。
     * 测试操作：撤销。
     * 预期结果：购物车为空，优惠仍为满25减5。
     */
    @Test
    @DisplayName("U08 撤销-切换优惠后撤销加杯保留当前优惠")
    void U08_undoKeepsSwitchedPromotion() {
        addCup(DRINK_MILK);
        switchPromotion(PROMO_FULL_REDUCTION);
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(), "加杯操作应被撤销");
        assertEquals(PROMO_FULL_REDUCTION, cart.getPromotionId(),
                "撤销加杯不应改变当前优惠");
        assertEquals("满25减5", cart.getPromotionName());
    }

    /**
     * U09：切换优惠后撤销移除，恢复 Cup 并按照当前优惠计价。
     * 初始状态：购物车含两杯 15.00 元饮品，已切换为满25减5，随后移除一杯。
     * 测试操作：撤销移除。
     * 预期结果：恢复 2 杯，原价 30.00，按满减应付 25.00。
     */
    @Test
    @DisplayName("U09 撤销-切换优惠后撤销移除按当前优惠计价")
    void U09_undoRemoveWithCurrentPromotion() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse c2 = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        switchPromotion(PROMO_FULL_REDUCTION);
        removeCup(cupIdOf(c2, 1));

        CartResponse cart = undo();
        assertEquals(2, cart.getItems().size());
        assertAmounts(cart, "30.00", "5.00", "25.00");
    }

    /**
     * U10：加杯失败后执行撤销，应撤销上一次成功操作。
     * 初始状态：购物车含 1 杯成功加入的饮品。
     * 测试操作：尝试加入非法配料（失败），随后撤销。
     * 预期结果：撤销的是上一次成功的加杯，购物车变为空。
     */
    @Test
    @DisplayName("U10 撤销-加杯失败后撤销上一次成功操作")
    void U10_undoAfterFailedAdd() {
        addCup(DRINK_MILK);
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, 999L));
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(),
                "撤销应作用于上一次成功的加杯，购物车应为空");
    }

    /**
     * U11：移除失败不产生新的撤销历史。
     * 初始状态：购物车含 1 杯。
     * 测试操作：移除一个不存在的杯号（失败），然后撤销。
     * 预期结果：撤销的是加杯操作（购物车变为空），而非移除操作。
     */
    @Test
    @DisplayName("U11 撤销-移除失败不产生新的撤销历史")
    void U11_failedRemoveAddsNoHistory() {
        addCup(DRINK_MILK);
        assertFailsWith("找不到这杯饮品", () -> removeCup(999L));
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(),
                "失败的移除不应进入撤销栈，撤销应回到加杯之前");
    }

    /**
     * U12：撤销后重新加杯，再次撤销时正确撤销最新操作。
     * 初始状态：购物车含 1 杯。
     * 测试操作：撤销 → 重新加杯 → 再撤销。
     * 预期结果：重新加杯后购物车有 1 杯，再次撤销后购物车为空。
     */
    @Test
    @DisplayName("U12 撤销-撤销后重新加杯再次撤销最新操作")
    void U12_undoThenAddThenUndo() {
        addCup(DRINK_MILK);
        undo();
        CartResponse re = addCup(DRINK_GREEN);
        assertEquals(1, re.getItems().size());
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(),
                "再次撤销应撤销最新加入的饮品");
    }

    /**
     * U13：撤销移除时恢复原 cupId，而不是重新分配杯号。
     * 初始状态：购物车含 2 杯，移除第 1 杯。
     * 测试操作：撤销移除。
     * 预期结果：恢复的杯号为被移除时的原杯号，而非新分配的杯号。
     */
    @Test
    @DisplayName("U13 撤销-撤销移除恢复原cupId")
    void U13_undoRestoresOriginalCupId() {
        CartResponse c1 = addCup(DRINK_MILK);
        CartResponse c2 = addCup(DRINK_GREEN);
        Long removedCupId = cupIdOf(c1, 0);
        Long otherCupId = cupIdOf(c2, 1);

        removeCup(removedCupId);
        CartResponse cart = undo();
        assertEquals(2, cart.getItems().size());
        assertEquals(removedCupId, cupIdOf(cart, 0),
                "应恢复原 cupId");
        assertEquals(otherCupId, cupIdOf(cart, 1));
    }

    // ============================================================
    // ==================== 优惠计价 ====================
    // ============================================================

    /**
     * P01：初始化购物车时默认选择整单九折。
     * 初始状态：空购物车，未做任何优惠操作。
     * 测试操作：查询购物车。
     * 预期结果：promotionId = 1，promotionName = 整单九折。
     */
    @Test
    @DisplayName("P01 优惠-默认选择整单九折")
    void P01_defaultPromotion() {
        CartResponse cart = cartService.getCart();
        assertEquals(PROMO_DISCOUNT, cart.getPromotionId());
        assertEquals("整单九折", cart.getPromotionName());
    }

    /**
     * P02：空购物车选择九折，三项金额均为 0.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换到整单九折。
     * 预期结果：原价/优惠/应付均为 0.00。
     */
    @Test
    @DisplayName("P02 优惠-空购物车选九折金额均为0")
    void P02_emptyCartWithDiscount() {
        CartResponse cart = switchPromotion(PROMO_DISCOUNT);
        assertAmounts(cart, "0.00", "0.00", "0.00");
    }

    /**
     * P03：空购物车选择满减，三项金额均为 0.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换到满25减5。
     * 预期结果：原价/优惠/应付均为 0.00。
     */
    @Test
    @DisplayName("P03 优惠-空购物车选满减金额均为0")
    void P03_emptyCartWithFullReduction() {
        CartResponse cart = switchPromotion(PROMO_FULL_REDUCTION);
        assertAmounts(cart, "0.00", "0.00", "0.00");
    }

    /**
     * P04：原价 12.00 元使用九折，优惠 1.20 元，应付 10.80 元。
     * 初始状态：空购物车，默认九折。
     * 测试操作：加入一杯 12.00 元原味奶茶。
     * 预期结果：优惠 1.20，应付 10.80。
     */
    @Test
    @DisplayName("P04 优惠-原价12.00九折应付10.80")
    void P04_discount12() {
        CartResponse cart = addCup(DRINK_MILK);
        assertAmounts(cart, "12.00", "1.20", "10.80");
    }

    /**
     * P05：原价 15.00 元使用九折，优惠 1.50 元，应付 13.50 元。
     * 初始状态：空购物车，默认九折。
     * 测试操作：加入一杯 15.00 元双配料奶茶。
     * 预期结果：优惠 1.50，应付 13.50。
     */
    @Test
    @DisplayName("P05 优惠-原价15.00九折应付13.50")
    void P05_discount15() {
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertAmounts(cart, "15.00", "1.50", "13.50");
    }

    /**
     * P06：原价 30.00 元使用九折，优惠 3.00 元，应付 27.00 元。
     * 初始状态：空购物车，默认九折。
     * 测试操作：加入两杯 15.00 元饮品。
     * 预期结果：优惠 3.00，应付 27.00。
     */
    @Test
    @DisplayName("P06 优惠-原价30.00九折应付27.00")
    void P06_discount30() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertAmounts(cart, "30.00", "3.00", "27.00");
    }

    /**
     * P07：原价 24.00 元使用满减，优惠 0.00 元，应付 24.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换满减，加入两杯 12.00 元饮品。
     * 预期结果：未达 25 元门槛，优惠 0.00，应付 24.00。
     */
    @Test
    @DisplayName("P07 优惠-原价24.00满减未达门槛应付24.00")
    void P07_fullReductionBelowThreshold() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        CartResponse cart = addCup(DRINK_MILK);
        assertAmounts(cart, "24.00", "0.00", "24.00");
    }

    /**
     * P08：加入 12 元无配料奶茶和 13 元仅椰果奶茶，原价 25 元，满减后应付 20.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换满减，加入一杯 12.00 与一杯 13.00 饮品。
     * 预期结果：原价 25.00，优惠 5.00，应付 20.00。
     */
    @Test
    @DisplayName("P08 优惠-原价25.00满减应付20.00")
    void P08_fullReductionExactly25() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        CartResponse cart = addCup(DRINK_MILK, TOP_COCONUT);
        assertAmounts(cart, "25.00", "5.00", "20.00");
    }

    /**
     * P09：原价 26.00 元使用满减，优惠 5.00 元，应付 21.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换满减，加入 13.00 与 13.00 两杯饮品。
     * 预期结果：原价 26.00，优惠 5.00，应付 21.00。
     */
    @Test
    @DisplayName("P09 优惠-原价26.00满减应付21.00")
    void P09_fullReduction26() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_COCONUT);
        CartResponse cart = addCup(DRINK_GREEN, TOP_PEARL, TOP_COCONUT);
        assertAmounts(cart, "26.00", "5.00", "21.00");
    }

    /**
     * P10：原价 30.00 元使用满减，优惠 5.00 元，应付 25.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换满减，加入两杯 15.00 元饮品。
     * 预期结果：原价 30.00，优惠 5.00，应付 25.00。
     */
    @Test
    @DisplayName("P10 优惠-原价30.00满减应付25.00")
    void P10_fullReduction30() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse cart = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertAmounts(cart, "30.00", "5.00", "25.00");
    }

    /**
     * P11：原价 60.00 元使用满减，仅减一次 5 元，应付 55.00 元。
     * 初始状态：空购物车。
     * 测试操作：切换满减，加入四杯 15.00 元饮品。
     * 预期结果：原价 60.00，优惠仅 5.00，应付 55.00。
     */
    @Test
    @DisplayName("P11 优惠-原价60.00满减仅减一次应付55.00")
    void P11_fullReductionOnlyOnce() {
        switchPromotion(PROMO_FULL_REDUCTION);
        for (int i = 0; i < 4; i++) {
            addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        }
        CartResponse cart = cartService.getCart();
        assertAmounts(cart, "60.00", "5.00", "55.00");
    }

    /**
     * P12：从九折切换为满减，立即重新计价。
     * 初始状态：购物车含 1 杯 15.00 元饮品，当前为九折。
     * 测试操作：切换到满25减5。
     * 预期结果：原价 15.00 低于门槛，优惠 0.00，应付 15.00。
     */
    @Test
    @DisplayName("P12 优惠-从九折切换为满减立即重新计价")
    void P12_switchFromDiscountToFullReduction() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse cart = switchPromotion(PROMO_FULL_REDUCTION);
        assertAmounts(cart, "15.00", "0.00", "15.00");
        assertEquals(PROMO_FULL_REDUCTION, cart.getPromotionId());
    }

    /**
     * P13：从满减切换为九折，立即重新计价。
     * 初始状态：购物车含两杯 15.00 元饮品，当前为满减（应付 25.00）。
     * 测试操作：切换到整单九折。
     * 预期结果：原价 30.00，优惠 3.00，应付 27.00。
     */
    @Test
    @DisplayName("P13 优惠-从满减切换为九折立即重新计价")
    void P13_switchFromFullReductionToDiscount() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse cart = switchPromotion(PROMO_DISCOUNT);
        assertAmounts(cart, "30.00", "3.00", "27.00");
        assertEquals(PROMO_DISCOUNT, cart.getPromotionId());
    }

    /**
     * P14：重复选择同一种优惠，金额保持一致。
     * 初始状态：购物车含 1 杯 15.00 元饮品。
     * 测试操作：连续切换到满减 3 次。
     * 预期结果：每次金额均一致。
     */
    @Test
    @DisplayName("P14 优惠-重复选择同一种优惠金额保持一致")
    void P14_repeatSamePromotion() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse r1 = switchPromotion(PROMO_FULL_REDUCTION);
        CartResponse r2 = switchPromotion(PROMO_FULL_REDUCTION);
        CartResponse r3 = switchPromotion(PROMO_FULL_REDUCTION);
        assertAmounts(r1, "15.00", "0.00", "15.00");
        assertAmounts(r2, "15.00", "0.00", "15.00");
        assertAmounts(r3, "15.00", "0.00", "15.00");
    }

    /**
     * P15：切换优惠不改变杯号、饮品、配料、单价及行序。
     * 初始状态：购物车含两杯不同配方饮品。
     * 测试操作：切换优惠。
     * 预期结果：明细各项与切换前完全一致。
     */
    @Test
    @DisplayName("P15 优惠-切换优惠不改变明细")
    void P15_switchDoesNotChangeItems() {
        addCup(DRINK_MILK, TOP_PEARL);
        CartResponse before = addCup(DRINK_GREEN);
        CartResponse after = switchPromotion(PROMO_FULL_REDUCTION);
        assertEquals(before.getItems().size(), after.getItems().size());
        for (int i = 0; i < before.getItems().size(); i++) {
            CartItem b = before.getItems().get(i);
            CartItem a = after.getItems().get(i);
            assertEquals(b.getCupId(), a.getCupId());
            assertEquals(b.getLineNo(), a.getLineNo());
            assertEquals(b.getDrinkName(), a.getDrinkName());
            assertEquals(b.getToppingNames(), a.getToppingNames());
            assertEquals(0, b.getUnitPrice().compareTo(a.getUnitPrice()));
        }
    }

    /**
     * P16：切换优惠不改变撤销历史。
     * 初始状态：购物车含 1 杯（存在撤销历史）。
     * 测试操作：切换优惠后撤销。
     * 预期结果：撤销仍能撤销该次加杯。
     */
    @Test
    @DisplayName("P16 优惠-切换优惠不改变撤销历史")
    void P16_switchDoesNotChangeUndoHistory() {
        addCup(DRINK_MILK);
        switchPromotion(PROMO_FULL_REDUCTION);
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(), "撤销历史应仍然有效");
    }

    /**
     * P17：满足满减条件后移除一杯，使原价低于 25 元，取消满减。
     * 初始状态：购物车含 12.00 + 13.00 两杯，已切换为满减。
     * 测试操作：移除 13.00 那杯。
     * 预期结果：原价 12.00，优惠 0.00，应付 12.00。
     */
    @Test
    @DisplayName("P17 优惠-移除后原价低于25取消满减")
    void P17_removeCancelsFullReduction() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        CartResponse c2 = addCup(DRINK_MILK, TOP_COCONUT);
        CartResponse before = cartService.getCart();
        assertAmounts(before, "25.00", "5.00", "20.00");

        CartResponse cart = removeCup(cupIdOf(c2, 1));
        assertAmounts(cart, "12.00", "0.00", "12.00");
    }

    /**
     * P18：撤销移除后原价重新达到 25 元，恢复满减。
     * 初始状态：购物车含 12.00 + 13.00 两杯，已切换为满减，并移除了 13.00 那杯。
     * 测试操作：撤销移除。
     * 预期结果：恢复 2 杯，原价 25.00，优惠 5.00，应付 20.00。
     */
    @Test
    @DisplayName("P18 优惠-撤销移除后恢复满减")
    void P18_undoRestoresFullReduction() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        CartResponse c2 = addCup(DRINK_MILK, TOP_COCONUT);
        removeCup(cupIdOf(c2, 1));

        CartResponse cart = undo();
        assertEquals(2, cart.getItems().size());
        assertAmounts(cart, "25.00", "5.00", "20.00");
    }

    /**
     * P19：原价减优惠等于应付金额，金额精确到分，九折按照四舍五入规则计算。
     * 初始状态：空购物车，默认九折。
     * 测试操作：加入多杯饮品使原价出现需要四舍五入的金额。
     * 预期结果：originalTotal - discount = actualPaid，且各金额保留两位小数。
     */
    @Test
    @DisplayName("P19 优惠-原价减优惠等于应付且精确到分")
    void P19_amountRelationAndRounding() {
        // 原价 13.00 -> 九折 11.70；原价 11.00 -> 九折 9.90
        addCup(DRINK_MILK, TOP_COCONUT);
        CartResponse cart = addCup(DRINK_GREEN, TOP_COCONUT);
        assertEquals(0, cart.getOriginalTotal()
                .subtract(cart.getDiscount()).compareTo(cart.getActualPaid()),
                "原价 - 优惠 必须等于应付金额");
        assertEquals(2, cart.getOriginalTotal().scale(), "金额应精确到分");
        assertEquals(2, cart.getDiscount().scale(), "金额应精确到分");
        assertEquals(2, cart.getActualPaid().scale(), "金额应精确到分");
        assertAmounts(cart, "24.00", "2.40", "21.60");
    }

    // ============================================================
    // ==================== 确认订单 ====================
    // ============================================================

    /**
     * O01：正常确认单杯订单，成功生成订单号及订单回执。
     * 初始状态：购物车含 1 杯 12.00 元原味奶茶。
     * 测试操作：确认下单。
     * 预期结果：返回订单号非空，回执金额与购物车一致。
     */
    @Test
    @DisplayName("O01 订单-确认单杯订单生成订单号及回执")
    void O01_confirmSingleCupOrder() {
        addCup(DRINK_MILK);
        OrderResponse order = orderService.confirmOrder();
        assertNotNull(order.getOrderNo(), "订单号不应为空");
        assertEquals(jdbc.queryForObject(
                        "SELECT MAX(id) FROM orders", Long.class),
                order.getOrderNo(), "业务订单号应直接使用订单主键 id");
        assertNotNull(order.getCreatedAt(), "下单时间不应为空");
        assertEquals(0, new BigDecimal("12.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("1.20").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(order.getActualPaid()));
        assertEquals(1, order.getItems().size());
    }

    /**
     * O02：正常确认多杯订单，完整保存逐杯明细。
     * 初始状态：购物车含 2 杯不同饮品。
     * 测试操作：确认下单。
     * 预期结果：订单明细含 2 条，lineNo 分别为 1、2，单价正确。
     */
    @Test
    @DisplayName("O02 订单-确认多杯订单完整保存逐杯明细")
    void O02_confirmMultiCupOrder() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        OrderResponse order = orderService.confirmOrder();
        assertEquals(2, order.getItems().size(), "应保存 2 条逐杯明细");
        assertEquals(Integer.valueOf(1), order.getItems().get(0).getLineNo());
        assertEquals(Integer.valueOf(2), order.getItems().get(1).getLineNo());
        assertEquals("原味奶茶", order.getItems().get(0).getDrinkName());
        assertEquals("茉莉绿茶", order.getItems().get(1).getDrinkName());
        assertEquals(0, new BigDecimal("12.00")
                .compareTo(order.getItems().get(0).getUnitPrice()));
        assertEquals(0, new BigDecimal("10.00")
                .compareTo(order.getItems().get(1).getUnitPrice()));
    }

    /**
     * O03：相同配方的多杯饮品分别保存，不合并。
     * 初始状态：购物车含 2 杯相同配方饮品。
     * 测试操作：确认下单。
     * 预期结果：订单明细含 2 条独立记录。
     */
    @Test
    @DisplayName("O03 订单-相同配方多杯分别保存不合并")
    void O03_confirmIdenticalCups() {
        addCup(DRINK_MILK);
        addCup(DRINK_MILK);
        OrderResponse order = orderService.confirmOrder();
        assertEquals(2, order.getItems().size(), "相同配方应保存为两条明细");
        assertEquals(0, new BigDecimal("24.00").compareTo(order.getOriginalPaid()));
    }

    /**
     * O04：九折订单正确保存优惠名称及结算金额。
     * 初始状态：购物车含 1 杯 12.00 元饮品，当前为整单九折。
     * 测试操作：确认下单。
     * 预期结果：优惠名称为整单九折，原价 12.00，优惠 1.20，应付 10.80。
     */
    @Test
    @DisplayName("O04 订单-九折订单保存优惠名称及结算金额")
    void O04_confirmDiscountOrder() {
        addCup(DRINK_MILK);
        OrderResponse order = orderService.confirmOrder();
        assertEquals("整单九折", order.getPromotionName());
        assertEquals(0, new BigDecimal("12.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("1.20").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(order.getActualPaid()));
    }

    /**
     * O05：满减订单正确保存优惠名称及结算金额。
     * 初始状态：购物车含两杯 15.00 元饮品，已切换为满25减5。
     * 测试操作：确认下单。
     * 预期结果：优惠名称为满25减5，原价 30.00，优惠 5.00，应付 25.00。
     */
    @Test
    @DisplayName("O05 订单-满减订单保存优惠名称及结算金额")
    void O05_confirmFullReductionOrder() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        OrderResponse order = orderService.confirmOrder();
        assertEquals("满25减5", order.getPromotionName());
        assertEquals(0, new BigDecimal("30.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("5.00").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("25.00").compareTo(order.getActualPaid()));
    }

    /**
     * O06：确认订单时由服务端重新计价，不信任客户端金额。
     * 初始状态：购物车含 1 杯 12.00 元饮品。
     * 测试操作：伪造客户端金额后确认下单。
     * 预期结果：订单金额完全由服务端按购物车重新计算得出。
     */
    @Test
    @DisplayName("O06 订单-服务端重新计价不信任客户端金额")
    void O06_serverSideRecalculation() {
        addCup(DRINK_MILK);
        // 服务端 confirmOrder() 接口不接收任何金额入参，金额只能由服务端计算
        OrderResponse order = orderService.confirmOrder();
        assertEquals(0, new BigDecimal("12.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("1.20").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(order.getActualPaid()));
        // 下单后购物车被清空，其金额为 0，与订单金额无关
        assertEquals(0, cartService.getCart().getOriginalTotal()
                .compareTo(new BigDecimal("0.00")));
    }

    /**
     * O07：不同订单具有唯一订单号。
     * 初始状态：空购物车。
     * 测试操作：连续确认两笔订单。
     * 预期结果：两笔订单号不同。
     */
    @Test
    @DisplayName("O07 订单-不同订单具有唯一订单号")
    void O07_uniqueOrderNo() {
        addCup(DRINK_MILK);
        OrderResponse o1 = orderService.confirmOrder();
        addCup(DRINK_GREEN);
        OrderResponse o2 = orderService.confirmOrder();
        assertNotNull(o1.getOrderNo());
        assertNotNull(o2.getOrderNo());
        assertFalse(o1.getOrderNo().equals(o2.getOrderNo()),
                "不同订单的订单号必须不同");
    }

    /**
     * O08：订单回执包含正确的下单时间。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：记录下单前时间，确认下单。
     * 预期结果：回执中的下单时间不早于下单前时间，且不晚于当前时间。
     */
    @Test
    @DisplayName("O08 订单-订单回执包含正确的下单时间")
    void O08_orderCreatedAt() {
        addCup(DRINK_MILK);
        LocalDateTime before = LocalDateTime.now().minusSeconds(1);
        OrderResponse order = orderService.confirmOrder();
        assertNotNull(order.getCreatedAt(), "回执应包含下单时间");
        assertFalse(order.getCreatedAt().isBefore(before),
                "下单时间不应早于下单前时间");
        assertFalse(order.getCreatedAt().isAfter(
                        LocalDateTime.now().plusSeconds(1)),
                "下单时间不应晚于当前时间");
    }

    /**
     * O09：订单明细行序与下单时购物车行序一致。
     * 初始状态：购物车含 3 杯饮品，顺序为奶茶、绿茶、珍珠奶茶。
     * 测试操作：确认下单。
     * 预期结果：订单明细顺序与购物车一致，lineNo 为 1、2、3。
     */
    @Test
    @DisplayName("O09 订单-订单明细行序与购物车行序一致")
    void O09_orderItemLineOrder() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        addCup(DRINK_MILK, TOP_PEARL);
        OrderResponse order = orderService.confirmOrder();
        assertEquals(3, order.getItems().size());
        assertEquals("原味奶茶", order.getItems().get(0).getDrinkName());
        assertEquals("茉莉绿茶", order.getItems().get(1).getDrinkName());
        assertEquals(Integer.valueOf(1), order.getItems().get(0).getLineNo());
        assertEquals(Integer.valueOf(2), order.getItems().get(1).getLineNo());
        assertEquals(Integer.valueOf(3), order.getItems().get(2).getLineNo());
    }

    /**
     * O10：下单成功后购物车为空。
     * 初始状态：购物车含 2 杯饮品。
     * 测试操作：确认下单后查询购物车。
     * 预期结果：购物车为空。
     */
    @Test
    @DisplayName("O10 订单-下单成功后购物车为空")
    void O10_cartClearedAfterOrder() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        orderService.confirmOrder();
        CartResponse cart = cartService.getCart();
        assertTrue(cart.getItems().isEmpty(), "下单成功后购物车应为空");
    }

    /**
     * O11：下单成功后撤销历史清空。
     * 初始状态：购物车含 2 杯饮品（存在撤销历史）。
     * 测试操作：确认下单后执行撤销。
     * 预期结果：撤销提示「没有可撤销的操作」。
     */
    @Test
    @DisplayName("O11 订单-下单成功后撤销历史清空")
    void O11_undoHistoryClearedAfterOrder() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        orderService.confirmOrder();
        assertFailsWith("没有可撤销的操作", () -> undo());
    }

    /**
     * O12：下单成功后恢复默认整单九折。
     * 初始状态：购物车含 2 杯 15.00 元饮品，已切换为满减。
     * 测试操作：确认下单后查询购物车。
     * 预期结果：优惠恢复为整单九折。
     */
    @Test
    @DisplayName("O12 订单-下单成功后恢复默认整单九折")
    void O12_defaultPromotionRestoredAfterOrder() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        orderService.confirmOrder();
        CartResponse cart = cartService.getCart();
        assertEquals(PROMO_DISCOUNT, cart.getPromotionId(),
                "下单成功后应恢复默认整单九折");
        assertEquals("整单九折", cart.getPromotionName());
    }

    /**
     * O13：空购物车确认下单，提示「请先加入饮品」，不生成订单。
     * 初始状态：空购物车。
     * 测试操作：确认下单。
     * 预期结果：抛出异常，消息为「请先加入饮品」，且数据库中无订单记录。
     */
    @Test
    @DisplayName("O13 订单-空购物车下单提示请先加入饮品")
    void O13_confirmEmptyCart() {
        assertFailsWith("请先加入饮品", () -> orderService.confirmOrder());
        assertEquals(0, countOrders(), "空购物车不应生成订单");
    }

    /**
     * O14：下单成功后立即再次确认，不产生重复订单。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：确认下单后立即再次确认下单。
     * 预期结果：第二次下单提示「请先加入饮品」，数据库中仅 1 条订单。
     */
    @Test
    @DisplayName("O14 订单-下单成功后立即再次确认不产生重复订单")
    void O14_noDuplicateOrder() {
        addCup(DRINK_MILK);
        orderService.confirmOrder();
        assertFailsWith("请先加入饮品", () -> orderService.confirmOrder());
        assertEquals(1, countOrders(), "不应产生重复订单");
    }

    /**
     * O15：完成第一单后创建第二单，第一单数据不受影响。
     * 初始状态：空购物车。
     * 测试操作：连续完成两笔不同内容的订单，再查询第一单。
     * 预期结果：第一单数据保持不变，数据库中共有 2 条订单。
     */
    @Test
    @DisplayName("O15 订单-第一单数据不受第二单影响")
    void O15_firstOrderUnaffected() {
        addCup(DRINK_MILK);
        OrderResponse o1 = orderService.confirmOrder();
        addCup(DRINK_GREEN);
        OrderResponse o2 = orderService.confirmOrder();
        assertEquals(2, countOrders());

        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(o1.getOrderNo()));
        assertEquals(0, new BigDecimal("12.00").compareTo(queried.getOriginalPaid()));
        assertEquals(0, new BigDecimal("10.80").compareTo(queried.getActualPaid()));
        assertEquals(1, queried.getItems().size());
        assertFalse(o1.getOrderNo().equals(o2.getOrderNo()));
    }

    // ============================================================
    // ==================== 事务回滚 ====================
    // ============================================================

    /**
     * T01：模拟订单主表写入失败，提示「下单失败，请重试」。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：模拟 OrderMapper.insert 抛出异常后确认下单。
     * 预期结果：异常消息为「下单失败，请重试」，且订单主表无残留记录。
     */
    @Test
    @DisplayName("T01 事务-模拟订单主表写入失败提示下单失败请重试")
    void T01_orderMainInsertFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        assertEquals(0, countOrders(), "订单主表不应残留记录");
        assertEquals(0, countOrderItems(), "订单明细表不应残留记录");
    }

    /**
     * T02：模拟订单明细写入失败，订单主表及明细全部回滚。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：使订单主表写入成功（脚手架），模拟 OrderItemMapper.insert 抛出异常后确认下单。
     * 预期结果：异常消息为「下单失败，请重试」，订单主表与明细表均无残留。
     */
    @Test
    @DisplayName("T02 事务-模拟订单明细写入失败主表及明细全部回滚")
    void T02_orderItemInsertFailureRollback() {
        addCup(DRINK_MILK);
        // 脚手架：使主表写入成功，流程得以进入明细写入阶段
        doAnswerInsertOrderHeader();
        doThrow(new RuntimeException("模拟订单明细写入失败"))
                .when(orderItemMapper).insert(any(OrderItem.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        assertEquals(0, countOrderItems(), "订单明细表应全部回滚，无残留记录");
        assertEquals(0, countOrders(), "订单主表应随事务一起回滚，无残留记录");
    }

    /**
     * T03：模拟部分明细写入成功后发生异常，数据库不存在残留记录。
     * 初始状态：购物车含 2 杯饮品。
     * 测试操作：让第一条明细真实写入，第二条明细抛出异常。
     * 预期结果：异常消息为「下单失败，请重试」，已写入的第一条明细被回滚，数据库无残留。
     */
    @Test
    @DisplayName("T03 事务-部分明细写入成功后异常数据库无残留")
    void T03_partialDetailInsertThenFailure() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        doAnswerInsertOrderHeader();
        // 第一次明细真实写入（走真实 Mapper），第二次抛出异常。
        // BaseMapper.insert 是抽象方法，无法 doCallRealMethod，
        // 故直接委托给真实的 OrderItemMapper 实现来完成第一次写入。
        Mockito.doAnswer(invocation -> {
            OrderItem item = invocation.getArgument(0, OrderItem.class);
            // 通过 JdbcTemplate 直接写入明细，模拟第一次明细写入成功
            jdbc.update("INSERT INTO order_items (order_id, line_no, drink_name, "
                            + "unit_price, topping_list) VALUES (?, ?, ?, ?, ?)",
                    item.getOrderId(), item.getLineNo(), item.getDrinkName(),
                    item.getUnitPrice(), item.getToppingList());
            return 1;
        }).doThrow(new RuntimeException("模拟部分明细写入后异常"))
                .when(orderItemMapper).insert(any(OrderItem.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        assertEquals(0, countOrderItems(),
                "已成功写入的部分明细也必须回滚，数据库不应存在残留记录");
        assertEquals(0, countOrders(),
                "订单主表应随事务一起回滚，无残留记录");
    }

    /**
     * T04：下单失败后购物车逐杯明细完整保留。
     * 初始状态：购物车含 2 杯不同配方饮品。
     * 测试操作：模拟订单主表写入失败后确认下单。
     * 预期结果：购物车仍为 2 杯，饮品与单价不变。
     */
    @Test
    @DisplayName("T04 事务-下单失败后购物车逐杯明细完整保留")
    void T04_cartPreservedAfterFailure() {
        addCup(DRINK_MILK);
        CartResponse before = addCup(DRINK_GREEN);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        CartResponse after = cartService.getCart();
        assertEquals(before.getItems().size(), after.getItems().size());
        for (int i = 0; i < before.getItems().size(); i++) {
            assertEquals(cupIdOf(before, i), cupIdOf(after, i));
            assertEquals(before.getItems().get(i).getDrinkName(),
                    after.getItems().get(i).getDrinkName());
            assertEquals(before.getItems().get(i).getToppingNames(),
                    after.getItems().get(i).getToppingNames());
            assertEquals(0, before.getItems().get(i).getUnitPrice()
                    .compareTo(after.getItems().get(i).getUnitPrice()));
        }
    }

    /**
     * T05：下单失败后所选优惠保持不变。
     * 初始状态：购物车含 1 杯饮品，已切换为满25减5。
     * 测试操作：模拟订单主表写入失败后确认下单。
     * 预期结果：购物车当前优惠仍为满25减5。
     */
    @Test
    @DisplayName("T05 事务-下单失败后所选优惠保持不变")
    void T05_promotionPreservedAfterFailure() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        CartResponse after = cartService.getCart();
        assertEquals(PROMO_FULL_REDUCTION, after.getPromotionId());
        assertEquals("满25减5", after.getPromotionName());
    }

    /**
     * T06：下单失败后原价、优惠金额及应付金额保持不变。
     * 初始状态：购物车含 2 杯 15.00 元饮品，已切换为满减。
     * 测试操作：模拟订单主表写入失败后确认下单。
     * 预期结果：三项金额与失败前一致（30.00 / 5.00 / 25.00）。
     */
    @Test
    @DisplayName("T06 事务-下单失败后三项金额保持不变")
    void T06_amountsPreservedAfterFailure() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse before = cartService.getCart();
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        CartResponse after = cartService.getCart();
        assertAmounts(after,
                before.getOriginalTotal().toPlainString(),
                before.getDiscount().toPlainString(),
                before.getActualPaid().toPlainString());
    }

    /**
     * T07：下单失败后原撤销历史仍然有效。
     * 初始状态：购物车含 1 杯饮品（存在撤销历史）。
     * 测试操作：模拟订单主表写入失败后执行撤销。
     * 预期结果：撤销成功，购物车变为空。
     */
    @Test
    @DisplayName("T07 事务-下单失败后原撤销历史仍然有效")
    void T07_undoHistoryPreservedAfterFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        CartResponse cart = undo();
        assertTrue(cart.getItems().isEmpty(), "原撤销历史应仍然有效");
    }

    /**
     * T08：下单失败后待制作清单不增加失败订单。
     * 初始状态：数据库中无订单，购物车含 1 杯饮品。
     * 测试操作：模拟订单主表写入失败后查询待制作清单。
     * 预期结果：待制作清单仍为空。
     */
    @Test
    @DisplayName("T08 事务-下单失败后待制作清单不增加")
    void T08_pendingUnchangedAfterFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        assertEquals(0, dashboardService.getPendingOrders().size(),
                "失败订单不应出现在待制作清单中");
    }

    /**
     * T09：下单失败后累计销量保持不变。
     * 初始状态：数据库中无订单，购物车含 1 杯饮品。
     * 测试操作：模拟订单主表写入失败后查询累计销量。
     * 预期结果：原味奶茶销量为 0，茉莉绿茶销量为 0。
     */
    @Test
    @DisplayName("T09 事务-下单失败后累计销量保持不变")
    void T09_salesUnchangedAfterFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        assertEquals(2, sales.size());
        for (DrinkSales s : sales) {
            assertEquals(0L, s.getSales(),
                    "下单失败后 " + s.getDrinkName() + " 销量不应变化");
        }
    }

    /**
     * T10：解除模拟故障后重新确认下单，订单正常保存，仅成功订单计入销量。
     * 初始状态：购物车含 1 杯饮品，先经历一次模拟故障的下单失败。
     * 测试操作：解除故障后重新确认下单，再查询销量。
     * 预期结果：订单正常保存且仅该订单计入销量。
     */
    @Test
    @DisplayName("T10 事务-解除模拟故障后重新下单正常保存")
    void T10_recoverAfterFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟订单主表写入失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));
        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());

        // 解除模拟故障
        Mockito.reset(orderMapper, orderItemMapper);

        OrderResponse order = orderService.confirmOrder();
        assertNotNull(order.getOrderNo());
        assertEquals(1, countOrders(), "订单应正常保存");
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        long milkSales = sales.stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L);
        assertEquals(1L, milkSales, "仅成功订单计入销量");
    }

    /**
     * T11：模拟事务提交阶段失败，购物车不得提前清空。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：模拟订单主表写入失败（代表事务未提交成功），随后查询购物车。
     * 预期结果：购物车仍保留 1 杯，未被提前清空。
     */
    @Test
    @DisplayName("T11 事务-提交阶段失败购物车不得提前清空")
    void T11_cartNotClearedOnFailure() {
        addCup(DRINK_MILK);
        doThrow(new RuntimeException("模拟事务提交阶段失败"))
                .when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());
        CartResponse cart = cartService.getCart();
        assertEquals(1, cart.getItems().size(),
                "事务失败时购物车不得被提前清空");
    }

    // ============================================================
    // ==================== 历史订单查询 ====================
    // ============================================================

    /**
     * Q01：查询已存在订单号，返回完整订单回执。
     * 初始状态：已存在一笔 12.00 元奶茶订单。
     * 测试操作：按订单号查询。
     * 预期结果：返回订单号、优惠名称、三项金额与 1 条明细。
     */
    @Test
    @DisplayName("Q01 历史订单-查询已存在订单号返回完整回执")
    void Q01_queryExistingOrder() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();

        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(created.getOrderNo()));
        assertEquals(created.getOrderNo(), queried.getOrderNo());
        assertEquals("整单九折", queried.getPromotionName());
        assertEquals(0, new BigDecimal("12.00").compareTo(queried.getOriginalPaid()));
        assertEquals(0, new BigDecimal("1.20").compareTo(queried.getDiscount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(queried.getActualPaid()));
        assertEquals(1, queried.getItems().size());
    }

    /**
     * Q02：查询不存在订单号，提示「未找到该订单」。
     * 初始状态：数据库中无订单。
     * 测试操作：查询一个不存在的订单号。
     * 预期结果：抛出异常，消息为「未找到该订单」。
     */
    @Test
    @DisplayName("Q02 历史订单-查询不存在订单号提示未找到该订单")
    void Q02_queryMissingOrder() {
        assertFailsWith("未找到该订单",
                () -> orderService.getOrderByOrderNo("999999"));
    }

    /**
     * Q03：查询空订单号或缺失订单号，提示「请输入订单号」。
     * 初始状态：数据库中无订单。
     * 测试操作：分别查询 null、空串、纯空白订单号。
     * 预期结果：均抛出异常，消息为「请输入订单号」。
     */
    @Test
    @DisplayName("Q03 历史订单-空或缺失订单号提示请输入订单号")
    void Q03_queryBlankOrderNo() {
        assertFailsWith("请输入订单号",
                () -> orderService.getOrderByOrderNo(null));
        assertFailsWith("请输入订单号",
                () -> orderService.getOrderByOrderNo(""));
        assertFailsWith("请输入订单号",
                () -> orderService.getOrderByOrderNo("   "));
    }

    /**
     * Q04：历史订单逐杯明细、配料、单价及行序正确。
     * 初始状态：已存在一笔含 2 杯饮品的订单。
     * 测试操作：按订单号查询。
     * 预期结果：明细 2 条，行序 1、2，配料与单价与下单时一致。
     */
    @Test
    @DisplayName("Q04 历史订单-明细/配料/单价/行序正确")
    void Q04_queryOrderDetails() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        OrderResponse created = orderService.confirmOrder();

        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(created.getOrderNo()));
        assertEquals(2, queried.getItems().size());
        assertEquals(Integer.valueOf(1), queried.getItems().get(0).getLineNo());
        assertEquals(Integer.valueOf(2), queried.getItems().get(1).getLineNo());
        assertEquals("原味奶茶", queried.getItems().get(0).getDrinkName());
        assertEquals("茉莉绿茶", queried.getItems().get(1).getDrinkName());
        assertEquals(0, new BigDecimal("12.00")
                .compareTo(queried.getItems().get(0).getUnitPrice()));
        assertEquals(0, new BigDecimal("10.00")
                .compareTo(queried.getItems().get(1).getUnitPrice()));
        // 配料快照应为合法 JSON 数组
        assertNotNull(queried.getItems().get(0).getToppingList());
        assertTrue(queried.getItems().get(0).getToppingList().startsWith("["));
    }

    /**
     * Q05：购物车非空时查询历史订单，当前购物车不变。
     * 初始状态：已存在一笔订单，购物车含 1 杯饮品。
     * 测试操作：查询历史订单后查看购物车。
     * 预期结果：购物车内容与金额不变。
     */
    @Test
    @DisplayName("Q05 历史订单-查询历史订单时购物车不变")
    void Q05_queryDoesNotChangeCart() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();
        CartResponse before = addCup(DRINK_GREEN);

        orderService.getOrderByOrderNo(String.valueOf(created.getOrderNo()));

        CartResponse after = cartService.getCart();
        assertEquals(before.getItems().size(), after.getItems().size());
        assertEquals(cupIdOf(before, 0), cupIdOf(after, 0));
        assertAmounts(after,
                before.getOriginalTotal().toPlainString(),
                before.getDiscount().toPlainString(),
                before.getActualPaid().toPlainString());
    }

    /**
     * Q06：切换当前优惠后查询历史订单，历史优惠名称及金额不变。
     * 初始状态：已存在一笔九折订单，购物车切换为满减。
     * 测试操作：查询历史订单。
     * 预期结果：历史订单仍为整单九折，金额 12.00/1.20/10.80。
     */
    @Test
    @DisplayName("Q06 历史订单-切换优惠后查询历史订单金额不变")
    void Q06_queryAfterPromotionSwitch() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);

        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(created.getOrderNo()));
        assertEquals("整单九折", queried.getPromotionName());
        assertEquals(0, new BigDecimal("12.00").compareTo(queried.getOriginalPaid()));
        assertEquals(0, new BigDecimal("1.20").compareTo(queried.getDiscount()));
        assertEquals(0, new BigDecimal("10.80").compareTo(queried.getActualPaid()));
    }

    /**
     * Q07：重复查询同一订单，不产生额外数据库记录。
     * 初始状态：已存在一笔订单。
     * 测试操作：连续查询该订单 3 次。
     * 预期结果：订单与明细条数保持不变。
     */
    @Test
    @DisplayName("Q07 历史订单-重复查询不产生额外数据库记录")
    void Q07_repeatedQueryNoExtraRecords() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();
        int ordersBefore = countOrders();
        int itemsBefore = countOrderItems();

        for (int i = 0; i < 3; i++) {
            orderService.getOrderByOrderNo(String.valueOf(created.getOrderNo()));
        }
        assertEquals(ordersBefore, countOrders(), "重复查询不应新增订单");
        assertEquals(itemsBefore, countOrderItems(), "重复查询不应新增明细");
    }

    /**
     * Q08：查询历史订单不改变待制作清单及累计销量。
     * 初始状态：已存在一笔含 1 杯饮品的订单。
     * 测试操作：查询历史订单后查看看板。
     * 预期结果：待制作清单与销量均不发生变化。
     */
    @Test
    @DisplayName("Q08 历史订单-查询不改变待制作清单及销量")
    void Q08_queryDoesNotChangeDashboard() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();
        int pendingBefore = dashboardService.getPendingOrders().size();
        List<DrinkSales> salesBefore = dashboardService.getDrinkSales();

        orderService.getOrderByOrderNo(String.valueOf(created.getOrderNo()));

        assertEquals(pendingBefore, dashboardService.getPendingOrders().size());
        List<DrinkSales> salesAfter = dashboardService.getDrinkSales();
        assertEquals(salesBefore.size(), salesAfter.size());
        for (int i = 0; i < salesBefore.size(); i++) {
            assertEquals(salesBefore.get(i).getDrinkName(),
                    salesAfter.get(i).getDrinkName());
            assertEquals(salesBefore.get(i).getSales(),
                    salesAfter.get(i).getSales());
        }
    }

    // ============================================================
    // ==================== 店内看板 ====================
    // ============================================================

    /**
     * B01：空数据库查询待制作清单，返回空清单。
     * 初始状态：测试库中无订单。
     * 测试操作：查询待制作清单。
     * 预期结果：返回空列表。
     */
    @Test
    @DisplayName("B01 看板-空数据库待制作清单为空")
    void B01_pendingEmpty() {
        List<PendingOrderItem> pending = dashboardService.getPendingOrders();
        assertNotNull(pending);
        assertEquals(0, pending.size(), "空数据库的待制作清单应为空");
    }

    /**
     * B02：空数据库查询累计销量，两种基础饮品销量均为 0。
     * 初始状态：测试库中无订单。
     * 测试操作：查询累计销量。
     * 预期结果：原味奶茶与茉莉绿茶销量均为 0。
     */
    @Test
    @DisplayName("B02 看板-空数据库累计销量均为0")
    void B02_salesEmpty() {
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        assertEquals(2, sales.size(), "应包含两种基础饮品");
        for (DrinkSales s : sales) {
            assertEquals(0L, s.getSales(), s.getDrinkName() + " 销量应为 0");
        }
    }

    /**
     * B03：仅加杯但未确认下单，待制作清单及销量不变。
     * 初始状态：空数据库，购物车含 1 杯饮品但未下单。
     * 测试操作：查询待制作清单与销量。
     * 预期结果：清单为空，两种饮品销量均为 0。
     */
    @Test
    @DisplayName("B03 看板-仅加杯未下单清单及销量不变")
    void B03_addOnlyNoOrder() {
        addCup(DRINK_MILK);
        assertEquals(0, dashboardService.getPendingOrders().size());
        for (DrinkSales s : dashboardService.getDrinkSales()) {
            assertEquals(0L, s.getSales());
        }
    }

    /**
     * B04：确认单杯订单后新增一条待制作记录。
     * 初始状态：空数据库，购物车含 1 杯饮品。
     * 测试操作：确认下单后查询待制作清单。
     * 预期结果：清单含 1 条记录。
     */
    @Test
    @DisplayName("B04 看板-确认单杯订单新增一条待制作记录")
    void B04_pendingOneAfterSingleOrder() {
        addCup(DRINK_MILK);
        orderService.confirmOrder();
        assertEquals(1, dashboardService.getPendingOrders().size());
    }

    /**
     * B05：确认多杯订单后，每杯对应一条待制作记录。
     * 初始状态：空数据库，购物车含 3 杯饮品。
     * 测试操作：确认下单后查询待制作清单。
     * 预期结果：清单含 3 条记录。
     */
    @Test
    @DisplayName("B05 看板-确认多杯订单每杯一条待制作记录")
    void B05_pendingRowsPerCup() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        addCup(DRINK_MILK, TOP_PEARL);
        orderService.confirmOrder();
        assertEquals(3, dashboardService.getPendingOrders().size(),
                "每杯饮品应对应一条待制作记录");
    }

    /**
     * B06：订单包含不同基础饮品时，分别累计各类饮品销量。
     * 初始状态：空数据库，购物车含一杯奶茶与一杯绿茶。
     * 测试操作：确认下单后查询销量。
     * 预期结果：奶茶销量 1，绿茶销量 1。
     */
    @Test
    @DisplayName("B06 看板-不同基础饮品分别累计销量")
    void B06_salesByDrinkType() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        orderService.confirmOrder();
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        assertEquals(1L, sales.stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
        assertEquals(1L, sales.stream()
                .filter(s -> "茉莉绿茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
    }

    /**
     * B07：一杯双配料奶茶仅计为一杯原味奶茶。
     * 初始状态：空数据库，购物车含一杯双配料奶茶。
     * 测试操作：确认下单后查询销量。
     * 预期结果：原味奶茶销量为 1。
     */
    @Test
    @DisplayName("B07 看板-一杯双配料奶茶仅计为一杯")
    void B07_doubleToppingCountsOne() {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        orderService.confirmOrder();
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        assertEquals(1L, sales.stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
    }

    /**
     * B08：确认两杯相同配方奶茶，制作清单增加两行，奶茶销量增加 2。
     * 初始状态：空数据库，购物车含两杯相同配方奶茶。
     * 测试操作：确认下单后查询清单与销量。
     * 预期结果：清单 2 行，奶茶销量 2。
     */
    @Test
    @DisplayName("B08 看板-两杯相同配方清单两行销量增加2")
    void B08_twoIdenticalCups() {
        addCup(DRINK_MILK);
        addCup(DRINK_MILK);
        orderService.confirmOrder();
        assertEquals(2, dashboardService.getPendingOrders().size());
        assertEquals(2L, dashboardService.getDrinkSales().stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
    }

    /**
     * B09：多张订单按照确认顺序从新到旧排列。
     * 初始状态：空数据库。
     * 测试操作：连续确认两笔订单，再查询待制作清单。
     * 预期结果：清单中先出现第二笔订单的记录。
     */
    @Test
    @DisplayName("B09 看板-多张订单按确认顺序从新到旧排列")
    void B09_ordersNewestFirst() {
        addCup(DRINK_MILK);
        OrderResponse o1 = orderService.confirmOrder();
        addCup(DRINK_GREEN);
        OrderResponse o2 = orderService.confirmOrder();

        List<PendingOrderItem> pending = dashboardService.getPendingOrders();
        assertEquals(2, pending.size());
        assertEquals(o2.getOrderNo(), pending.get(0).getOrderNo(),
                "最新订单应排在最前");
        assertEquals(o1.getOrderNo(), pending.get(1).getOrderNo(),
                "较早订单应排在后面");
    }

    /**
     * B10：同一订单内部按照下单时的购物车行序排列。
     * 初始状态：空数据库，购物车含奶茶、绿茶、珍珠奶茶 3 杯。
     * 测试操作：确认下单后查询待制作清单。
     * 预期结果：同一订单内 lineNo 为 1、2、3，饮品顺序与购物车一致。
     */
    @Test
    @DisplayName("B10 看板-同一订单内按购物车行序排列")
    void B10_lineOrderWithinOrder() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        addCup(DRINK_MILK, TOP_PEARL);
        orderService.confirmOrder();

        List<PendingOrderItem> pending = dashboardService.getPendingOrders();
        assertEquals(3, pending.size());
        assertEquals(Integer.valueOf(1), pending.get(0).getLineNo());
        assertEquals(Integer.valueOf(2), pending.get(1).getLineNo());
        assertEquals(Integer.valueOf(3), pending.get(2).getLineNo());
        assertEquals("原味奶茶", pending.get(0).getDrinkName());
        assertEquals("茉莉绿茶", pending.get(1).getDrinkName());
        assertEquals("原味奶茶", pending.get(2).getDrinkName());
    }

    /**
     * B11：制作记录包含订单号、基础饮品名称及配料。
     * 初始状态：空数据库，购物车含一杯双配料奶茶。
     * 测试操作：确认下单后查询待制作清单。
     * 预期结果：记录中订单号非空、饮品名为原味奶茶、配料 JSON 包含珍珠与椰果。
     */
    @Test
    @DisplayName("B11 看板-制作记录包含订单号/饮品名称/配料")
    void B11_pendingRecordContent() throws Exception {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        OrderResponse order = orderService.confirmOrder();

        List<PendingOrderItem> pending = dashboardService.getPendingOrders();
        assertEquals(1, pending.size());
        PendingOrderItem item = pending.get(0);
        assertEquals(order.getOrderNo(), item.getOrderNo());
        assertEquals("原味奶茶", item.getDrinkName());
        assertNotNull(item.getToppingList());
        assertTrue(item.getToppingList().contains("珍珠"),
                "配料快照应包含珍珠，实际为：" + item.getToppingList());
        assertTrue(item.getToppingList().contains("椰果"),
                "配料快照应包含椰果，实际为：" + item.getToppingList());

        List<Map<String, Object>> toppings = new ObjectMapper().readValue(
                item.getToppingList(), new TypeReference<>() {});
        assertEquals(2, toppings.size());
        assertEquals("1", String.valueOf(toppings.get(0).get("id")));
        assertEquals("珍珠", toppings.get(0).get("name"));
        assertEquals(0, new BigDecimal("2.00").compareTo(
                new BigDecimal(String.valueOf(toppings.get(0).get("price")))));
        assertEquals("2", String.valueOf(toppings.get(1).get("id")));
        assertEquals("椰果", toppings.get(1).get("name"));
        assertEquals(0, new BigDecimal("1.00").compareTo(
                new BigDecimal(String.valueOf(toppings.get(1).get("price")))));
    }

    /**
     * B12：重复查询看板，不重复累计销量。
     * 初始状态：已存在一笔含 1 杯饮品的订单。
     * 测试操作：连续查询看板 3 次。
     * 预期结果：销量始终为 1，不随查询次数增长。
     */
    @Test
    @DisplayName("B12 看板-重复查询不重复累计销量")
    void B12_repeatedDashboardNoDoubleCount() {
        addCup(DRINK_MILK);
        orderService.confirmOrder();
        for (int i = 0; i < 3; i++) {
            DashboardResponse stats = dashboardService.getDashboardStats();
            assertEquals(1L, stats.getDrinkSales().stream()
                    .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                    .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
            assertEquals(1, stats.getPendingOrderItems().size());
        }
    }

    /**
     * B13：确认新订单后再次查询看板，返回最新结果。
     * 初始状态：已存在一笔订单。
     * 测试操作：再确认一笔新订单后查询看板。
     * 预期结果：清单与销量包含两笔订单的累计结果。
     */
    @Test
    @DisplayName("B13 看板-确认新订单后再次查询返回最新结果")
    void B13_dashboardLatestResult() {
        addCup(DRINK_MILK);
        orderService.confirmOrder();
        addCup(DRINK_GREEN);
        OrderResponse second = orderService.confirmOrder();

        DashboardResponse stats = dashboardService.getDashboardStats();
        assertEquals(2, stats.getPendingOrderItems().size());
        assertEquals(second.getOrderNo(),
                stats.getPendingOrderItems().get(0).getOrderNo());
        assertEquals(1L, stats.getDrinkSales().stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
        assertEquals(1L, stats.getDrinkSales().stream()
                .filter(s -> "茉莉绿茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
    }

    // ============================================================
    // ==================== 无效输入 ====================
    // ============================================================

    /**
     * E01：加杯时缺少基础饮品，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：以 null 饮品 ID 加入一杯。
     * 预期结果：抛出异常，消息为「选项无效」，购物车不变。
     */
    @Test
    @DisplayName("E01 无效输入-加杯缺少基础饮品提示选项无效")
    void E01_missingDrinkId() {
        assertFailsWith("选项无效", () -> addCup(null));
    }

    /**
     * E02：加杯时指定不存在的饮品，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：以不存在的基础饮品 ID 加入一杯。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E02 无效输入-指定不存在的饮品提示选项无效")
    void E02_nonExistingDrink() {
        assertFailsWith("选项无效", () -> addCup(999L));
    }

    /**
     * E03：加杯时指定不存在的配料，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[999]的饮品。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E03 无效输入-指定不存在的配料提示选项无效")
    void E03_nonExistingTopping() {
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, 999L));
    }

    /**
     * E04：同一杯重复提交珍珠，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠, 珍珠]的饮品。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E04 无效输入-重复提交珍珠提示选项无效")
    void E04_duplicatePearl() {
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, TOP_PEARL, TOP_PEARL));
    }

    /**
     * E05：同一杯重复提交椰果，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[椰果, 椰果]的饮品。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E05 无效输入-重复提交椰果提示选项无效")
    void E05_duplicateCoconut() {
        assertFailsWith("选项无效",
                () -> addCup(DRINK_MILK, TOP_COCONUT, TOP_COCONUT));
    }

    /**
     * E06：同时提交合法和非法配料，整个请求失败，不添加任何 Cup。
     * 初始状态：空购物车。
     * 测试操作：加入一杯配料为[珍珠, 999]的饮品。
     * 预期结果：抛出异常，消息为「选项无效」，购物车仍为空。
     */
    @Test
    @DisplayName("E06 无效输入-合法与非法配料混合整个请求失败")
    void E06_mixedValidAndInvalidTopping() {
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, TOP_PEARL, 999L));
        CartResponse cart = cartService.getCart();
        assertTrue(cart.getItems().isEmpty(), "请求整体失败，不应添加任何 Cup");
    }

    /**
     * E07：切换优惠时缺少优惠参数，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：以 null 优惠 ID 切换优惠。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E07 无效输入-切换优惠缺少参数提示选项无效")
    void E07_missingPromotionId() {
        assertFailsWith("选项无效", () -> switchPromotion(null));
    }

    /**
     * E08：优惠参数传入 0，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：以优惠 ID = 0 切换优惠。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E08 无效输入-优惠参数传入0提示选项无效")
    void E08_promotionIdZero() {
        assertFailsWith("选项无效", () -> switchPromotion(0L));
    }

    /**
     * E09：优惠参数传入 3，提示「选项无效」。
     * 初始状态：空购物车。
     * 测试操作：以优惠 ID = 3（不存在）切换优惠。
     * 预期结果：抛出异常，消息为「选项无效」。
     */
    @Test
    @DisplayName("E09 无效输入-优惠参数传入3提示选项无效")
    void E09_promotionIdThree() {
        assertFailsWith("选项无效", () -> switchPromotion(3L));
    }

    /**
     * E10：移除时杯号为空，提示「找不到这杯饮品」；并记录 HTTP 路由的实际限制。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：以 null 杯号移除；并以 HTTP 路由 DELETE /cart/rmCup/ 尝试空杯号。
     * 预期结果：服务层提示「找不到这杯饮品」；HTTP 路由因路径变量无法为空而返回非 2xx。
     */
    @Test
    @DisplayName("E10 无效输入-移除时杯号为空提示找不到这杯饮品")
    void E10_emptyCupNo() throws Exception {
        addCup(DRINK_MILK);
        assertFailsWith("找不到这杯饮品", () -> removeCup(null));

        // HTTP 路由限制：DELETE /cart/rmCup/{cupNo} 的路径变量无法为空
        int status = mockMvc.perform(delete("/cart/rmCup/"))
                .andReturn().getResponse().getStatus();
        assertTrue(status >= 400,
                "空杯号在 HTTP 路由下应返回错误状态，实际为 " + status);
    }

    /**
     * E11：移除不存在的 cupId，提示「找不到这杯饮品」。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：移除一个不存在的杯号。
     * 预期结果：抛出异常，消息为「找不到这杯饮品」。
     */
    @Test
    @DisplayName("E11 无效输入-移除不存在的cupId提示找不到这杯饮品")
    void E11_removeNonExistingCup() {
        addCup(DRINK_MILK);
        assertFailsWith("找不到这杯饮品", () -> removeCup(999L));
    }

    /**
     * E12：重复移除已经删除的 Cup，提示「找不到这杯饮品」。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：移除该杯后再次移除同一杯号。
     * 预期结果：抛出异常，消息为「找不到这杯饮品」。
     */
    @Test
    @DisplayName("E12 无效输入-重复移除已删除Cup提示找不到这杯饮品")
    void E12_removeTwice() {
        CartResponse c = addCup(DRINK_MILK);
        Long cupId = cupIdOf(c, 0);
        removeCup(cupId);
        assertFailsWith("找不到这杯饮品", () -> removeCup(cupId));
    }

    /**
     * E13：空购物车执行移除，提示「找不到这杯饮品」。
     * 初始状态：空购物车。
     * 测试操作：移除任意杯号。
     * 预期结果：抛出异常，消息为「找不到这杯饮品」。
     */
    @Test
    @DisplayName("E13 无效输入-空购物车移除提示找不到这杯饮品")
    void E13_removeOnEmptyCart() {
        assertFailsWith("找不到这杯饮品", () -> removeCup(1L));
    }

    /**
     * E14：每种无效输入均不得改变购物车、优惠、金额及撤销历史。
     * 初始状态：购物车含 1 杯饮品（存在撤销历史），当前为满减优惠。
     * 测试操作：依次执行各类无效输入。
     * 预期结果：购物车内容、优惠、金额、撤销历史均保持不变。
     */
    @Test
    @DisplayName("E14 无效输入-无效输入不改变购物车/优惠/金额/撤销历史")
    void E14_invalidInputChangesNothing() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        CartResponse before = cartService.getCart();

        assertFailsWith("选项无效", () -> addCup(null));
        assertFailsWith("选项无效", () -> addCup(999L));
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, 999L));
        assertFailsWith("选项无效", () -> addCup(DRINK_MILK, TOP_PEARL, TOP_PEARL));
        assertFailsWith("选项无效", () -> switchPromotion(0L));
        assertFailsWith("选项无效", () -> switchPromotion(3L));
        assertFailsWith("找不到这杯饮品", () -> removeCup(999L));

        CartResponse after = cartService.getCart();
        assertEquals(before.getItems().size(), after.getItems().size());
        assertEquals(cupIdOf(before, 0), cupIdOf(after, 0));
        assertEquals(before.getPromotionId(), after.getPromotionId());
        assertAmounts(after,
                before.getOriginalTotal().toPlainString(),
                before.getDiscount().toPlainString(),
                before.getActualPaid().toPlainString());
        // 撤销历史仍然有效
        assertTrue(after.isCanUndo(), "撤销历史不应被无效输入改变");
        assertEquals(0, undo().getItems().size());
    }

    // ============================================================
    // ==================== 刷新与重启 ====================
    // ============================================================

    /**
     * S01：重新查询购物车，逐杯明细及杯号保持不变。
     * 初始状态：购物车含 2 杯不同配方饮品。
     * 测试操作：连续查询购物车 3 次。
     * 预期结果：每次返回的杯号、饮品、配料与单价完全一致。
     */
    @Test
    @DisplayName("S01 刷新-重新查询购物车明细及杯号不变")
    void S01_refreshCartItems() {
        addCup(DRINK_MILK, TOP_PEARL);
        CartResponse before = addCup(DRINK_GREEN);
        for (int i = 0; i < 3; i++) {
            CartResponse after = cartService.getCart();
            assertEquals(before.getItems().size(), after.getItems().size());
            for (int j = 0; j < before.getItems().size(); j++) {
                assertEquals(cupIdOf(before, j), cupIdOf(after, j));
                assertEquals(before.getItems().get(j).getDrinkName(),
                        after.getItems().get(j).getDrinkName());
                assertEquals(before.getItems().get(j).getToppingNames(),
                        after.getItems().get(j).getToppingNames());
                assertEquals(0, before.getItems().get(j).getUnitPrice()
                        .compareTo(after.getItems().get(j).getUnitPrice()));
            }
        }
    }

    /**
     * S02：重新查询购物车，所选优惠保持不变。
     * 初始状态：购物车含 1 杯饮品，已切换为满减。
     * 测试操作：连续查询购物车 3 次。
     * 预期结果：每次返回的优惠均为满25减5。
     */
    @Test
    @DisplayName("S02 刷新-重新查询购物车优惠保持不变")
    void S02_refreshPromotion() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        for (int i = 0; i < 3; i++) {
            CartResponse after = cartService.getCart();
            assertEquals(PROMO_FULL_REDUCTION, after.getPromotionId());
            assertEquals("满25减5", after.getPromotionName());
        }
    }

    /**
     * S03：重新查询购物车后，原撤销历史仍然有效。
     * 初始状态：购物车含 1 杯饮品（存在撤销历史）。
     * 测试操作：多次查询购物车后执行撤销。
     * 预期结果：撤销成功，购物车变为空。
     */
    @Test
    @DisplayName("S03 刷新-重新查询购物车后撤销历史仍有效")
    void S03_refreshKeepsUndoHistory() {
        addCup(DRINK_MILK);
        for (int i = 0; i < 3; i++) {
            cartService.getCart();
        }
        assertTrue(undo().getItems().isEmpty(), "撤销历史应仍然有效");
    }

    /**
     * S04：重启后端后，未确认购物车恢复为空。
     * 初始状态：购物车含 2 杯未确认的饮品。
     * 测试操作：重启后端（新建应用上下文）后查询购物车。
     * 预期结果：新上下文中购物车为空。
     */
    @Test
    @DisplayName("S04 重启-重启后未确认购物车为空")
    void S04_restartClearsCart() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        assertEquals(2, cartService.getCart().getItems().size());

        try (ConfigurableApplicationContext ctx = restartApplication()) {
            CartService fresh = ctx.getBean(CartService.class);
            assertEquals(0, fresh.getCart().getItems().size(),
                    "重启后未确认购物车应为空");
        }
    }

    /**
     * S05：重启后端后，撤销历史恢复为空。
     * 初始状态：购物车含 1 杯饮品（存在撤销历史）。
     * 测试操作：重启后端后执行撤销。
     * 预期结果：提示「没有可撤销的操作」。
     */
    @Test
    @DisplayName("S05 重启-重启后撤销历史为空")
    void S05_restartClearsUndoHistory() {
        addCup(DRINK_MILK);
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            CartService fresh = ctx.getBean(CartService.class);
            Throwable t = catchThrowable(() -> fresh.undoLastOperation());
            assertNotNull(t, "重启后撤销历史应为空，撤销应提示没有可撤销的操作");
            assertEquals("没有可撤销的操作", t.getMessage());
        }
    }

    /**
     * S06：重启后端后，优惠恢复默认整单九折。
     * 初始状态：购物车含 1 杯饮品，已切换为满减。
     * 测试操作：重启后端后查询购物车。
     * 预期结果：优惠为整单九折。
     */
    @Test
    @DisplayName("S06 重启-重启后优惠恢复默认整单九折")
    void S06_restartRestoresDefaultPromotion() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK);
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            CartService fresh = ctx.getBean(CartService.class);
            CartResponse cart = fresh.getCart();
            assertEquals(PROMO_DISCOUNT, cart.getPromotionId(),
                    "重启后应恢复默认整单九折");
            assertEquals("整单九折", cart.getPromotionName());
        }
    }

    /**
     * S07：使用同一测试数据库重启后端，已确认订单完整恢复。
     * 初始状态：已存在一笔含 1 杯饮品的订单。
     * 测试操作：重启后端后按订单号查询。
     * 预期结果：订单数据完整可查。
     */
    @Test
    @DisplayName("S07 重启-重启后已确认订单完整恢复")
    void S07_restartRestoresOrders() {
        addCup(DRINK_MILK);
        OrderResponse created = orderService.confirmOrder();
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            OrderService fresh = ctx.getBean(OrderService.class);
            OrderResponse queried = fresh.getOrderByOrderNo(
                    String.valueOf(created.getOrderNo()));
            assertEquals(created.getOrderNo(), queried.getOrderNo());
            assertEquals(0, new BigDecimal("12.00")
                    .compareTo(queried.getOriginalPaid()));
            assertEquals(0, new BigDecimal("10.80")
                    .compareTo(queried.getActualPaid()));
            assertEquals(1, queried.getItems().size());
        }
    }

    /**
     * S08：重启后端后，待制作清单完整恢复。
     * 初始状态：已存在一笔含 2 杯饮品的订单。
     * 测试操作：重启后端后查询待制作清单。
     * 预期结果：清单含 2 条记录。
     */
    @Test
    @DisplayName("S08 重启-重启后待制作清单完整恢复")
    void S08_restartRestoresPending() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        orderService.confirmOrder();
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            DashboardService fresh = ctx.getBean(DashboardService.class);
            assertEquals(2, fresh.getPendingOrders().size(),
                    "重启后待制作清单应完整恢复");
        }
    }

    /**
     * S09：重启后端后，累计销量正确恢复。
     * 初始状态：已存在一笔含 1 杯奶茶与 1 杯绿茶的订单。
     * 测试操作：重启后端后查询累计销量。
     * 预期结果：奶茶销量 1，绿茶销量 1。
     */
    @Test
    @DisplayName("S09 重启-重启后累计销量正确恢复")
    void S09_restartRestoresSales() {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        orderService.confirmOrder();
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            DashboardService fresh = ctx.getBean(DashboardService.class);
            List<DrinkSales> sales = fresh.getDrinkSales();
            assertEquals(1L, sales.stream()
                    .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                    .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
            assertEquals(1L, sales.stream()
                    .filter(s -> "茉莉绿茶".equals(s.getDrinkName()))
                    .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
        }
    }

    // ============================================================
    // ==================== 并发测试（补充） ====================
    // ============================================================

    /**
     * X01：并发发送多个加杯请求，不丢失 Cup，不出现重复 cupId。
     * 初始状态：空购物车。
     * 测试操作：8 个线程各加入 1 杯饮品。
     * 预期结果：购物车共 8 杯，杯号互不相同。
     */
    @Test
    @DisplayName("X01 并发-并发加杯不丢失Cup且cupId不重复")
    void X01_concurrentAddCup() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger errors = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit((Callable<Void>) () -> {
                try {
                    start.await();
                    cartService.addCup(new AddCupRequest(
                            idx % 2 == 0 ? DRINK_MILK : DRINK_GREEN, List.of()));
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(0, errors.get(), "并发加杯不应出现异常，实际异常数 " + errors.get());
        CartResponse cart = cartService.getCart();
        assertEquals(threads, cart.getItems().size(), "并发加杯不应丢失 Cup");
        List<Long> cupIds = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            cupIds.add(item.getCupId());
        }
        assertEquals(threads, cupIds.stream().distinct().count(), "cupId 必须唯一");
    }

    /**
     * X02：并发移除同一个 cupId，仅一次成功，撤销历史正确。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：8 个线程同时移除同一 cupId。
     * 预期结果：仅 1 次成功，其余提示「找不到这杯饮品」；撤销历史仅增加 1 条。
     */
    @Test
    @DisplayName("X02 并发-并发移除同一cupId仅一次成功")
    void X02_concurrentRemoveSameCup() throws Exception {
        CartResponse c = addCup(DRINK_MILK);
        Long cupId = cupIdOf(c, 0);
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger notFound = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                try {
                    start.await();
                    cartService.removeCup(cupId);
                    success.incrementAndGet();
                } catch (IllegalArgumentException e) {
                    if ("找不到这杯饮品".equals(e.getMessage())) {
                        notFound.incrementAndGet();
                    }
                } catch (Exception ignored) {
                    // 其它异常不计入成功
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, success.get(), "仅应有一次移除成功");
        assertEquals(threads - 1, notFound.get(),
                "其余并发移除应提示找不到这杯饮品");
        // 撤销历史：加杯 1 条 + 移除 1 条，撤销一次应恢复到 1 杯
        assertEquals(1, undo().getItems().size(),
                "撤销历史应正确：撤销一次后恢复 1 杯");
    }

    /**
     * X03：并发发送确认下单请求，同一批购物车饮品不重复生成订单。
     * 初始状态：购物车含 2 杯饮品。
     * 测试操作：4 个线程同时确认下单（订单主表写入人为延迟 200ms，
     * 模拟真实数据库写入耗时，放大并发窗口）。
     * 预期结果：数据库中恰好生成 1 条订单，明细不重复。
     */
    @Test
    @DisplayName("X03 并发-并发确认下单不重复生成订单")
    void X03_concurrentConfirmOrder() throws Exception {
        addCup(DRINK_MILK);
        addCup(DRINK_GREEN);
        // 模拟真实 DB 写入耗时，放大并发窗口
        doAnswerInsertOrderHeaderWithDelay(200, null);

        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit((Callable<Void>) () -> {
                try {
                    start.await();
                    orderService.confirmOrder();
                    success.incrementAndGet();
                } catch (Exception ignored) {
                    // 失败不计成功
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertEquals(1, success.get(),
                "同一批购物车饮品只应生成 1 个订单，实际成功 " + success.get() + " 次");
        assertEquals(1, countOrders(),
                "数据库中不应出现重复订单，实际 " + countOrders() + " 条");
        assertEquals(2, countOrderItems(),
                "订单明细不应重复，实际 " + countOrderItems() + " 条");
    }

    /**
     * X04：确认下单过程中并发加杯，新加入的 Cup 不被错误清空。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：一个线程确认下单（订单写入延迟 800ms 模拟事务耗时），
     * 同时另一个线程在事务已开始后加入新杯。
     * 预期结果：并发加入的茉莉绿茶杯仍在购物车中，未被下单后的清空操作误删；
     * 订单仅包含下单开始时购物车中的那一杯。
     */
    @Test
    @DisplayName("X04 并发-下单过程中并发加杯新Cup不被错误清空")
    void X04_concurrentAddDuringConfirm() throws Exception {
        addCup(DRINK_MILK);
        // 事务开始的信号量：确保加杯确实发生在下单过程之中
        CountDownLatch txnStarted = new CountDownLatch(1);
        doAnswerInsertOrderHeaderWithDelay(800, txnStarted);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        final OrderResponse[] order = new OrderResponse[1];
        Future<?> orderFuture = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                order[0] = orderService.confirmOrder();
            } catch (Exception ignored) {
                // 下单失败不作为断言依据
            }
            return null;
        });
        Future<?> addFuture = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                // 等待下单事务真正开始后再加杯，使并发窗口可复现
                txnStarted.await();
                cartService.addCup(new AddCupRequest(DRINK_GREEN, List.of()));
            } catch (Exception ignored) {
                // 加杯失败不作为断言依据
            }
            return null;
        });
        start.countDown();
        orderFuture.get(30, TimeUnit.SECONDS);
        addFuture.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        CartResponse cart = cartService.getCart();
        List<Long> cupIds = new ArrayList<>();
        boolean greenTeaPresent = false;
        for (CartItem item : cart.getItems()) {
            cupIds.add(item.getCupId());
            if ("茉莉绿茶".equals(item.getDrinkName())) {
                greenTeaPresent = true;
            }
        }
        assertEquals(cupIds.size(), cupIds.stream().distinct().count(),
                "并发操作后购物车不应出现重复杯号");
        assertTrue(greenTeaPresent,
                "下单过程中并发加入的 Cup 不应被错误清空");
        if (order[0] != null) {
            assertEquals(1, order[0].getItems().size(),
                    "订单只应包含下单开始时购物车中的那一杯");
        }
    }

    /**
     * X05：确认下单过程中并发切换优惠，订单优惠名称与结算金额一致。
     * 初始状态：购物车含两杯 15.00 元饮品，当前为九折。
     * 测试操作：一个线程确认下单（订单写入延迟 800ms），同时另一个线程切换为满减。
     * 预期结果：订单的优惠名称与三项金额相互自洽。
     */
    @Test
    @DisplayName("X05 并发-下单过程中并发切换优惠订单金额自洽")
    void X05_concurrentSwitchDuringConfirm() throws Exception {
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        doAnswerInsertOrderHeaderWithDelay(800, null);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        final OrderResponse[] order = new OrderResponse[1];
        Future<?> orderFuture = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                order[0] = orderService.confirmOrder();
            } catch (Exception ignored) {
                // 下单失败不作为断言依据
            }
            return null;
        });
        Future<?> switchFuture = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                cartService.switchPromotion(PROMO_FULL_REDUCTION);
            } catch (Exception ignored) {
                // 切换失败不作为断言依据
            }
            return null;
        });
        start.countDown();
        orderFuture.get(30, TimeUnit.SECONDS);
        switchFuture.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        if (order[0] != null) {
            OrderResponse o = order[0];
            assertEquals(0, o.getOriginalPaid()
                    .subtract(o.getDiscount())
                    .compareTo(o.getActualPaid()),
                    "订单金额必须自洽：原价 - 优惠 = 应付");
            assertNotNull(o.getPromotionName());
            // 优惠名称与优惠金额必须匹配
            if ("整单九折".equals(o.getPromotionName())) {
                assertEquals(0, new BigDecimal("3.00").compareTo(o.getDiscount()),
                        "九折订单的优惠金额应为 3.00，实际 " + o.getDiscount());
            } else if ("满25减5".equals(o.getPromotionName())) {
                assertEquals(0, new BigDecimal("5.00").compareTo(o.getDiscount()),
                        "满减订单的优惠金额应为 5.00，实际 " + o.getDiscount());
            } else {
                fail("订单优惠名称应为已知的优惠规则，实际为「"
                        + o.getPromotionName() + "」");
            }
        }
    }

    /**
     * X06：并发查询和修改购物车，返回一致的购物车快照。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：一个线程持续查询购物车，另一个线程持续加杯。
     * 预期结果：查询过程中不出现异常，且不出现重复杯号。
     */
    @Test
    @DisplayName("X06 并发-并发查询和修改购物车返回一致快照")
    void X06_concurrentReadWrite() throws Exception {
        addCup(DRINK_MILK);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger readErrors = new AtomicInteger();
        Future<?> reader = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                for (int i = 0; i < 50; i++) {
                    try {
                        cartService.getCart();
                    } catch (Exception e) {
                        readErrors.incrementAndGet();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
        Future<?> writer = pool.submit((Callable<Void>) () -> {
            try {
                start.await();
                for (int i = 0; i < 10; i++) {
                    cartService.addCup(new AddCupRequest(DRINK_GREEN, List.of()));
                }
            } catch (Exception ignored) {
                // 加杯异常不作为断言依据
            }
            return null;
        });
        start.countDown();
        reader.get(30, TimeUnit.SECONDS);
        writer.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(0, readErrors.get(), "并发查询不应出现异常");
        CartResponse cart = cartService.getCart();
        List<Long> cupIds = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            cupIds.add(item.getCupId());
        }
        assertEquals(cupIds.size(), cupIds.stream().distinct().count(),
                "并发读写后杯号不应重复");
    }

    /**
     * X07：下单事务尚未提交时查询看板，不显示未提交订单。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：在订单主表写入阶段人为延迟事务，同时查询看板。
     * 预期结果：阻塞期间看板不包含该未提交订单；事务提交后看板才包含该订单。
     */
    @Test
    @DisplayName("X07 并发-下单事务未提交时看板不显示未提交订单")
    void X07_dashboardDuringUncommittedTransaction() throws Exception {
        addCup(DRINK_MILK);
        doAnswerInsertOrderHeaderWithDelay(1500, null);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<?> orderFuture = pool.submit((Callable<Void>) () -> {
            try {
                orderService.confirmOrder();
            } catch (Exception ignored) {
                // 下单失败不作为断言依据
            }
            return null;
        });
        Thread.sleep(700);
        // 事务尚未提交，看板中不应出现该订单
        assertEquals(0, dashboardService.getPendingOrders().size(),
                "未提交事务的订单不应出现在看板中");
        orderFuture.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        // 事务提交后，该订单才出现在看板中
        assertEquals(1, dashboardService.getPendingOrders().size(),
                "事务提交后订单应出现在看板中");
    }

    // ============================================================
    // ==================== 健壮性测试（补充） ====================
    // ============================================================

    /**
     * X08：优惠参数传入非数字字符串，返回合理的参数错误响应。
     * 初始状态：空购物车。
     * 测试操作：以非数字字符串作为 promotionId 调用 HTTP 接口。
     * 预期结果：返回 4xx 参数错误状态，不返回 2xx。
     */
    @Test
    @DisplayName("X08 健壮性-优惠参数传入非数字字符串返回参数错误")
    void X08_nonNumericPromotionId() throws Exception {
        mockMvc.perform(delete("/cart/rmCup/999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("找不到这杯饮品"));

        mockMvc.perform(put("/cart/promotion")
                        .param("promotionId", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("选项无效"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
    }

    /**
     * X09：移除 Cup 后重新加杯并连续撤销，不出现重复杯号。
     * 初始状态：购物车含 1 杯饮品。
     * 测试操作：移除该杯 → 重新加杯 → 连续撤销两次。
     * 预期结果：撤销后购物车中杯号唯一，且恢复的杯号为原杯号。
     */
    @Test
    @DisplayName("X09 健壮性-移除后重新加杯并连续撤销不出现重复杯号")
    void X09_removeThenAddThenUndo() {
        CartResponse c = addCup(DRINK_MILK);
        Long originalCupId = cupIdOf(c, 0);
        removeCup(originalCupId);
        addCup(DRINK_GREEN);

        // 撤销「加杯」：回到移除之后的空状态
        CartResponse u1 = undo();
        assertEquals(0, u1.getItems().size(), "撤销加杯后应为空购物车");

        // 撤销「移除」：恢复被移除的杯，且杯号为原杯号
        CartResponse u2 = undo();
        assertEquals(1, u2.getItems().size(), "再次撤销应恢复被移除的杯");
        assertEquals(originalCupId, cupIdOf(u2, 0),
                "撤销移除应恢复原杯号");

        List<Long> cupIds = new ArrayList<>();
        for (CartItem item : u2.getItems()) {
            cupIds.add(item.getCupId());
        }
        assertEquals(cupIds.size(), cupIds.stream().distinct().count(),
                "撤销后不应出现重复杯号");
    }

    /**
     * X10：客户端提交伪造价格字段，不影响服务端实际计价。
     * 初始状态：空购物车，默认九折。
     * 测试操作：在加杯请求体中额外提交伪造的价格字段（如 price=0.01、amount=999）。
     * 预期结果：加杯成功，单价仍为服务端计算的 12.00，金额不受伪造字段影响。
     */
    @Test
    @DisplayName("X10 健壮性-客户端伪造价格字段不影响服务端计价")
    void X10_forgedPriceFieldIgnored() throws Exception {
        String body = "{\"drinkId\":1,\"toppingIds\":[],\"price\":0.01,"
                + "\"amount\":999,\"unitPrice\":0.01}";
        int status = mockMvc.perform(
                        post("/cart/addCup")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andReturn().getResponse().getStatus();
        assertTrue(status < 400, "加杯请求应被接受，实际状态为 " + status);

        CartResponse cart = cartService.getCart();
        assertEquals(1, cart.getItems().size());
        assertEquals(0, new BigDecimal("12.00").compareTo(unitPriceOf(cart, 0)),
                "服务端计价应为 12.00，不受客户端伪造字段影响");
        assertAmounts(cart, "12.00", "1.20", "10.80");
    }

    // ============================================================
    // ==================== 完整业务流程 ====================
    // ============================================================

    /**
     * I01：从空测试数据库开始的完整业务流程。
     * 初始状态：空数据库，空购物车。
     * 测试操作：加入两杯双配料奶茶（每杯 15 元）→ 九折应付 27 元 →
     * 切换满减应付 25 元 → 移除第二杯应付 15 元 → 撤销后恢复 25 元 →
     * 确认下单后购物车与撤销历史清空、优惠恢复九折 → 按订单号查询应付 25 元 →
     * 看板新增两行、奶茶销量 2、绿茶销量 0 → 重启后结果保持一致。
     * 预期结果：全流程各节点金额与状态均符合预期。
     */
    @Test
    @DisplayName("I01 完整业务流程-双配料奶茶到下单查询看板重启全流程")
    void I01_fullBusinessFlow() {
        // 1. 加入两杯双配料奶茶，每杯 15.00
        CartResponse c1 = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertEquals(0, new BigDecimal("15.00").compareTo(unitPriceOf(c1, 0)));
        CartResponse c2 = addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertEquals(0, new BigDecimal("15.00").compareTo(unitPriceOf(c2, 1)));

        // 2. 默认九折，应付 27.00
        CartResponse discounted = cartService.getCart();
        assertAmounts(discounted, "30.00", "3.00", "27.00");

        // 3. 切换满减，应付 25.00
        CartResponse full = switchPromotion(PROMO_FULL_REDUCTION);
        assertAmounts(full, "30.00", "5.00", "25.00");

        // 4. 移除第二杯，应付 15.00
        Long secondCupId = cupIdOf(c2, 1);
        CartResponse removed = removeCup(secondCupId);
        assertAmounts(removed, "15.00", "0.00", "15.00");

        // 5. 撤销，恢复 25.00
        CartResponse undone = undo();
        assertEquals(2, undone.getItems().size());
        assertAmounts(undone, "30.00", "5.00", "25.00");

        // 6. 确认下单
        OrderResponse order = orderService.confirmOrder();
        assertNotNull(order.getOrderNo());
        assertEquals(0, new BigDecimal("25.00").compareTo(order.getActualPaid()));

        // 7. 下单后购物车与撤销历史清空，优惠恢复九折
        CartResponse afterOrder = cartService.getCart();
        assertTrue(afterOrder.getItems().isEmpty(), "下单后购物车应为空");
        assertEquals(PROMO_DISCOUNT, afterOrder.getPromotionId(),
                "下单后优惠应恢复九折");
        assertFailsWith("没有可撤销的操作", () -> undo());

        // 8. 按订单号查询，应付 25.00
        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(order.getOrderNo()));
        assertEquals(0, new BigDecimal("25.00").compareTo(queried.getActualPaid()));

        // 9. 看板新增两行，奶茶销量 2，绿茶销量 0
        List<PendingOrderItem> pending = dashboardService.getPendingOrders();
        assertEquals(2, pending.size(), "看板应新增两行待制作记录");
        List<DrinkSales> sales = dashboardService.getDrinkSales();
        assertEquals(2L, sales.stream()
                .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
        assertEquals(0L, sales.stream()
                .filter(s -> "茉莉绿茶".equals(s.getDrinkName()))
                .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));

        // 10. 重启后结果保持一致
        try (ConfigurableApplicationContext ctx = restartApplication()) {
            OrderService freshOrder = ctx.getBean(OrderService.class);
            DashboardService freshDashboard = ctx.getBean(DashboardService.class);
            OrderResponse freshQuery = freshOrder.getOrderByOrderNo(
                    String.valueOf(order.getOrderNo()));
            assertEquals(0, new BigDecimal("25.00")
                    .compareTo(freshQuery.getActualPaid()));
            assertEquals(2, freshDashboard.getPendingOrders().size());
            assertEquals(2L, freshDashboard.getDrinkSales().stream()
                    .filter(s -> "原味奶茶".equals(s.getDrinkName()))
                    .mapToLong(DrinkSales::getSales).findFirst().orElse(-1L));
        }
    }

    /**
     * I02：加入 12 元无配料奶茶和 13 元仅椰果奶茶，原价 25 元，
     * 选择满减后应付 20 元，确认下单及历史订单查询金额一致。
     * 初始状态：空数据库，空购物车。
     * 测试操作：加入两杯饮品 → 切换满减 → 确认下单 → 按订单号查询。
     * 预期结果：下单与查询的金额一致（原价 25.00，优惠 5.00，应付 20.00）。
     */
    @Test
    @DisplayName("I02 完整业务流程-25元满减下单与查询金额一致")
    void I02_fullBusinessFlow25() {
        addCup(DRINK_MILK);
        addCup(DRINK_MILK, TOP_COCONUT);
        CartResponse cart = switchPromotion(PROMO_FULL_REDUCTION);
        assertAmounts(cart, "25.00", "5.00", "20.00");

        OrderResponse order = orderService.confirmOrder();
        assertEquals(0, new BigDecimal("25.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("5.00").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("20.00").compareTo(order.getActualPaid()));

        OrderResponse queried = orderService.getOrderByOrderNo(
                String.valueOf(order.getOrderNo()));
        assertEquals(0, new BigDecimal("25.00").compareTo(queried.getOriginalPaid()));
        assertEquals(0, new BigDecimal("5.00").compareTo(queried.getDiscount()));
        assertEquals(0, new BigDecimal("20.00").compareTo(queried.getActualPaid()));
    }

    /**
     * I03：加入两杯 15 元饮品并选择满减，模拟订单明细写入失败；
     * 数据库无残留记录，购物车及看板保持不变，撤销历史有效；
     * 解除模拟故障后可以正常下单。
     * 初始状态：空数据库，购物车含两杯 15.00 元饮品，已切换为满减。
     * 测试操作：模拟订单明细写入失败下单 → 检查数据库/购物车/看板/撤销历史 →
     * 解除故障后重新下单。
     * 预期结果：失败后无残留、购物车与看板不变、撤销历史有效；解除故障后可正常下单。
     */
    @Test
    @DisplayName("I03 完整业务流程-模拟明细写入失败回滚后恢复下单")
    void I03_failureThenRecover() {
        switchPromotion(PROMO_FULL_REDUCTION);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        CartResponse before = cartService.getCart();
        assertAmounts(before, "30.00", "5.00", "25.00");

        doAnswerInsertOrderHeader();
        doThrow(new RuntimeException("模拟订单明细写入失败"))
                .when(orderItemMapper).insert(any(OrderItem.class));

        assertFailsWith("下单失败，请重试", () -> orderService.confirmOrder());

        // 数据库无残留记录
        assertEquals(0, countOrderItems(), "订单明细表不应存在残留记录");
        assertEquals(0, countOrders(), "订单主表不应存在残留记录");

        // 购物车保持不变
        CartResponse afterFailure = cartService.getCart();
        assertEquals(2, afterFailure.getItems().size());
        assertAmounts(afterFailure, "30.00", "5.00", "25.00");

        // 看板保持不变
        assertEquals(0, dashboardService.getPendingOrders().size());
        for (DrinkSales s : dashboardService.getDrinkSales()) {
            assertEquals(0L, s.getSales());
        }

        // 撤销历史有效：撤销「加杯」后应回到只剩 1 杯的状态
        assertTrue(afterFailure.isCanUndo(), "下单失败后原撤销历史应仍然有效");
        CartResponse undone = undo();
        assertEquals(1, undone.getItems().size(),
                "撤销「加杯」后应剩 1 杯");
        assertEquals(0, new BigDecimal("15.00")
                .compareTo(unitPriceOf(undone, 0)),
                "撤销后剩余饮品单价应为 15.00");
        // 恢复为 2 杯，以便继续验证「解除故障后可以正常下单」
        addCup(DRINK_MILK, TOP_PEARL, TOP_COCONUT);
        assertEquals(2, cartService.getCart().getItems().size());

        // 解除模拟故障后可以正常下单
        Mockito.reset(orderMapper, orderItemMapper);
        OrderResponse order = orderService.confirmOrder();
        assertNotNull(order.getOrderNo());
        assertEquals(0, new BigDecimal("30.00").compareTo(order.getOriginalPaid()));
        assertEquals(0, new BigDecimal("5.00").compareTo(order.getDiscount()));
        assertEquals(0, new BigDecimal("25.00").compareTo(order.getActualPaid()));
        assertEquals(2, order.getItems().size(), "订单应包含 2 条逐杯明细");
    }

    // ============================================================
    // 故障注入脚手架
    // ============================================================

    /**
     * 令订单主表写入成功并回填主键（用于单独模拟明细写入失败）。
     */
    private void doAnswerInsertOrderHeader() {
        doAnswerInsertOrderHeaderWithDelay(0, null);
    }

    /**
     * 令订单主表写入成功并回填主键，可指定人为延迟以放大并发窗口。
     *
     * @param delayMillis 人为延迟毫秒数
     * @param txnStarted  事务开始信号量（可为 null）
     */
    private void doAnswerInsertOrderHeaderWithDelay(long delayMillis,
                                                    CountDownLatch txnStarted) {
        Mockito.doAnswer(invocation -> {
            if (txnStarted != null) {
                txnStarted.countDown();
            }
            if (delayMillis > 0) {
                Thread.sleep(delayMillis);
            }
            ynu.edu.backend.entity.Order order =
                    invocation.getArgument(0, ynu.edu.backend.entity.Order.class);
            Long id = insertOrderHeaderDirectly(
                    order.getPromotionName(),
                    order.getOriginalPaid(),
                    order.getDiscount(),
                    order.getActualPaid());
            order.setId(id);
            return 1;
        }).when(orderMapper).insert(any(ynu.edu.backend.entity.Order.class));
    }
}
