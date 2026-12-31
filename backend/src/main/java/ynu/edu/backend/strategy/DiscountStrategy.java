package ynu.edu.backend.strategy;



import java.math.BigDecimal;
import ynu.edu.backend.entity.Promotion;

/**
 * 整单优惠策略接口
 * 定义所有优惠计价算法的统一规范。
 */
public interface DiscountStrategy {

    /**
     * 根据原价合计和优惠规则计算实际应付金额
     *
     * @param originalTotal 购物车原价合计
     * @param promotion 当前选中的优惠规则
     * @return 优惠后的实际应付金额
     */
    BigDecimal calculate(
            BigDecimal originalTotal,
            Promotion promotion
    );
}