package ynu.edu.backend.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import ynu.edu.backend.entity.OrderItem;

/**
 * 订单回执 DTO
 * 用于返回确认下单及历史订单查询结果
 */
@Data
public class OrderResponse {
    private String stage;

    /** 订单号，直接使用订单主键 ID */
    private Long orderNo;

    /** 订单确认时间 */
    private LocalDateTime createdAt;

    /** 下单时选中的优惠名称 */
    private String promotionName;

    /** 原价合计 */
    private BigDecimal originalPaid;

    /** 优惠金额 */
    private BigDecimal discount;

    /** 实际应付金额 */
    private BigDecimal actualPaid;

    /** 下单时的逐杯饮品明细 */
    private List<OrderItem> items;
}