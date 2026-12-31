package ynu.edu.backend.service.impl;

import ynu.edu.backend.exception.BusinessException;
import ynu.edu.backend.store.OrderExpiry;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import tools.jackson.databind.ObjectMapper;

import ynu.edu.backend.dto.CartItem;
import ynu.edu.backend.dto.CartResponse;
import ynu.edu.backend.dto.OrderResponse;

import ynu.edu.backend.entity.Order;
import ynu.edu.backend.entity.OrderItem;
import ynu.edu.backend.entity.Promotion;
import ynu.edu.backend.mapper.OrderMapper;
import ynu.edu.backend.mapper.PromotionMapper;
import ynu.edu.backend.mapper.OrderItemMapper;

import ynu.edu.backend.service.CartService;
import ynu.edu.backend.service.OrderService;

/**
 * 订单业务实现类
 */
@Service
public class OrderServiceimpl implements OrderService {

    private final ynu.edu.backend.store.CheckoutPolicy checkout;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final CartService cartService;
    private final PromotionMapper promotionMapper;

    /** Spring 提供的事务管理模板 */
    private final TransactionTemplate transactionTemplate;

    /** JSON 序列化工具 */
    private final ObjectMapper objectMapper;

    /**
     * 构造器注入
     */
    public OrderServiceimpl(
            ynu.edu.backend.store.CheckoutPolicy checkout,
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            CartService cartService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper,
            PromotionMapper promotionMapper) {

        this.checkout=checkout;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.cartService = cartService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.promotionMapper = promotionMapper;
    }

    /**
     * 确认下单
     */
    @Override
    public OrderResponse confirmOrder() {

        // 锁定购物车，防止下单期间发生加杯、移除等操作
        return cartService.withCartLock(() -> {

            // 1. 获取购物车最新状态，并重新计价
            CartResponse cart = cartService.getCart();

            // 2. 校验购物车是否为空
            if (cart.getItems().isEmpty()) {
                throw new IllegalArgumentException("请先加入饮品");
            }

            OrderResponse response;

            try {

                // 3. 在同一个数据库事务中保存订单及明细
                response = transactionTemplate.execute(status -> {

                    // 根据购物车中的优惠ID查询优惠规则
                    Promotion promotion = promotionMapper.selectById(
                            cart.getPromotionId());

                    if (promotion == null) {
                        throw new IllegalArgumentException("选项无效");
                    }
                    // 3.1 保存订单主信息
                    Order order = new Order();

                    order.setStage("PENDING");
                    order.setCreatedAt(LocalDateTime.now());
                    order.setPromotionName(cart.getPromotionName());
                    order.setPromotionType(promotion.getType());
                    order.setOriginalPaid(cart.getOriginalTotal());
                    order.setDiscount(cart.getDiscount());
                    order.setActualPaid(cart.getActualPaid());

                    // 插入成功后，MyBatis-Plus 自动回填主键
                    if (orderMapper.insert(order) != 1
                            || order.getId() == null) {
                        throw new IllegalStateException("订单保存失败");
                    }

                    // 3.2 保存逐杯订单明细
                    List<OrderItem> orderItems = new ArrayList<>();

                    for (CartItem cartItem : cart.getItems()) {

                        OrderItem orderItem = new OrderItem();

                        checkout.verifyAndSnapshot(cartItem,orderItem);
                        orderItem.setOrderId(order.getId());
                        orderItem.setLineNo(cartItem.getLineNo());
                        orderItem.setDrinkName(cartItem.getDrinkName());
                        orderItem.setUnitPrice(cartItem.getUnitPrice());

                        // 保存下单时的配料 JSON 快照
                        orderItem.setToppingList(
                                buildToppingSnapshot(cartItem));

                        if (orderItemMapper.insert(orderItem) != 1) {
                            throw new IllegalStateException(
                                    "订单明细保存失败");
                        }

                        orderItems.add(orderItem);
                    }

                    // 3.3 构建订单回执
                    return buildOrderResponse(order, orderItems);
                });

            } catch (RuntimeException e) {
                if(e instanceof IllegalArgumentException) throw e;

                // 事务自动回滚，购物车及撤销历史保持不变
                BusinessException failure = new BusinessException("下单失败，请重试");
                failure.initCause(e);
                throw failure;
            }

            // 4. 数据库事务成功提交后，清空购物车
            cartService.clearCart();

            // 5. 返回订单回执
            return response;
        });
    }

    /**
     * 根据订单号查询历史订单
     */
    @Override
    public OrderResponse getOrderByOrderNo(String orderNo) {

        // 1. 校验订单号是否为空
        if (orderNo == null || orderNo.isBlank()) {
            throw new IllegalArgumentException("请输入订单号");
        }

        // 2. 将订单号转换为主键 ID
        Long orderId;

        try {
            orderId = Long.valueOf(orderNo.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("未找到该订单");
        }

        // 3. 根据主键查询订单
        Order order = orderMapper.selectById(orderId);

        if (order == null) {
            throw new IllegalArgumentException("未找到该订单");
        }

        // 4. 查询订单所属的逐杯明细
        List<OrderItem> items = orderItemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, orderId)
                        .orderByAsc(OrderItem::getLineNo));

        // 5. 返回历史订单快照，不重新计价
        return buildOrderResponse(order, items);
    }

    /**
     * 构建配料 JSON 快照
     * 保存下单时的配料 ID、名称及单份价格
     */
    private String buildToppingSnapshot(CartItem item) {

        List<Map<String, Object>> toppings = new ArrayList<>();

        for (int i = 0; i < item.getToppingIds().size(); i++) {

            toppings.add(Map.of(
                    "id", item.getToppingIds().get(i),
                    "name", item.getToppingNames().get(i),
                    "price", item.getToppingPrices().get(i)));
        }

        return objectMapper.writeValueAsString(toppings);
    }

    /**
     * 封装订单回执
     * 确认下单和历史订单查询共用
     */
    private OrderResponse buildOrderResponse(
            Order order,
            List<OrderItem> items) {

        OrderResponse response = new OrderResponse();

        response.setStage(OrderExpiry.effectiveStage(order, OrderExpiry.today()));
        response.setOrderNo(order.getId());
        response.setCreatedAt(order.getCreatedAt());
        response.setPromotionName(order.getPromotionName());
        response.setOriginalPaid(order.getOriginalPaid());
        response.setDiscount(order.getDiscount());
        response.setActualPaid(order.getActualPaid());
        response.setItems(items);

        return response;
    }
}