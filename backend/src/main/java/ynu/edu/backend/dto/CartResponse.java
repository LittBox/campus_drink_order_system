package ynu.edu.backend.dto;

import java.math.BigDecimal;
import java.util.List;

import lombok.Data;

/**
 * 购物车响应 DTO
 * 用于向前端返回当前购物车明细、优惠信息及结算结果。
 */
@Data
public class CartResponse {
    private boolean canRedo;
    private String revision;

    /**
     * 购物车饮品明细列表，每个 CartItem 代表一杯饮品
     */
    private List<CartItem> items;

    /**
     * 当前选中的整单优惠规则 ID
     */
    private Long promotionId;

    /**
     * 当前选中的优惠名称，例如整单九折、满25减5
     */
    private String promotionName;

    /**
     * 原价合计：购物车中所有饮品含配料的单价之和
     */
    private BigDecimal originalTotal;

    /**
     * 优惠金额：原价合计减去实际应付金额
     */
    private BigDecimal discount;

    /**
     * 实际应付金额：应用整单优惠后的最终金额
     * 单位为元，保留两位小数
     */
    private BigDecimal actualPaid;

    /**
     * 是否存在可撤销的操作
     * true：撤销栈非空，可以撤销上一步操作
     * false：撤销栈为空，没有可撤销的操作
     */
    private boolean canUndo;
}