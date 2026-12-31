package ynu.edu.backend.service;

import ynu.edu.backend.dto.OrderResponse;

/**
 * 订单业务接口
 */
public interface OrderService {

    /**
     * 确认下单并返回订单回执
     */
    OrderResponse confirmOrder();

    /**
     * 根据订单号查询历史订单
     *
     * @param orderNo 订单号，对应订单主键 ID
     * @return 历史订单回执
     */
    OrderResponse getOrderByOrderNo(String orderNo);
}