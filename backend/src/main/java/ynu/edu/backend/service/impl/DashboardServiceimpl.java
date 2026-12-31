package ynu.edu.backend.service.impl;

import ynu.edu.backend.store.OrderExpiry;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import ynu.edu.backend.dto.DashboardResponse;
import ynu.edu.backend.dto.PendingOrderItem;
import ynu.edu.backend.dto.DrinkSales;

import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.Order;
import ynu.edu.backend.entity.OrderItem;

import ynu.edu.backend.mapper.DrinkMapper;
import ynu.edu.backend.mapper.OrderMapper;
import ynu.edu.backend.mapper.OrderItemMapper;

import ynu.edu.backend.service.DashboardService;

import java.util.ArrayList;
import java.util.List;

@Service
public class DashboardServiceimpl implements DashboardService {

    private final DrinkMapper drinkMapper;
    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;

    /**
     * 构造器注入
     */
    public DashboardServiceimpl(
            DrinkMapper drinkMapper,
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper) {
        this.drinkMapper = drinkMapper;
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
    }

    /**
     * 获取店内看板数据
     * 包含待制作清单和累计销量
     */
    @Override
    public DashboardResponse getDashboardStats() {
        return new DashboardResponse(
                getPendingOrders(),
                getDrinkSales()
        );
    }

    /**
     * 获取待制作清单
     * 按订单确认时间倒序排列，
     * 同一订单内按饮品行序升序排列
     */
    @Override
    public List<PendingOrderItem> getPendingOrders() {

        // 1. 仅查询今日待制作订单
        var today = OrderExpiry.today();
        List<Order> orders = orderMapper.selectList(
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getStage,"PENDING")
                        .ge(Order::getCreatedAt, today.atStartOfDay())
                        .lt(Order::getCreatedAt, today.plusDays(1).atStartOfDay())
                        .orderByDesc(Order::getCreatedAt)
                        .orderByDesc(Order::getId)
        );

        List<PendingOrderItem> result = new ArrayList<>();

        // 2. 遍历每张订单
        for (Order order : orders) {

            // 3. 查询当前订单的逐杯明细
            List<OrderItem> items = orderItemMapper.selectList(
                    new LambdaQueryWrapper<OrderItem>()
                            .eq(OrderItem::getOrderId, order.getId())
                            .orderByAsc(OrderItem::getLineNo)
            );

            // 4. 将订单明细转换为待制作 DTO
            for (OrderItem item : items) {

                PendingOrderItem pending = new PendingOrderItem();

                pending.setOrderNo(order.getId());
                pending.setLineNo(item.getLineNo());
                pending.setDrinkName(item.getDrinkName());
                pending.setToppingList(item.getToppingList());

                result.add(pending);
            }
        }

        // 5. 返回待制作清单
        return result;
    }

    /**
     * 获取各基础饮品的累计销售杯数
     * 仅统计已确认订单，无销量的饮品显示为0
     */
    @Override
    public List<DrinkSales> getDrinkSales() {

        // 1. 查询所有基础饮品
        List<Drink> drinks = drinkMapper.selectList(
                new LambdaQueryWrapper<Drink>()
                        .orderByAsc(Drink::getId)
        );

        List<DrinkSales> result = new ArrayList<>();

        // 2. 遍历每种基础饮品
        for (Drink drink : drinks) {

            // 3. 统计该饮品在订单明细中的出现次数
            Long sales = orderItemMapper.selectCount(
                    new LambdaQueryWrapper<OrderItem>()
                            .eq(OrderItem::getDrinkName, drink.getName())
            );

            // 4. 封装销量 DTO
            DrinkSales drinkSales = new DrinkSales();

            drinkSales.setDrinkName(drink.getName());
            drinkSales.setSales(sales);

            result.add(drinkSales);
        }

        // 5. 返回累计销量
        return result;
    }
}