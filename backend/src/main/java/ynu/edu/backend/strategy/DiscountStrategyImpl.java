package ynu.edu.backend.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import ynu.edu.backend.entity.Promotion;

/**
 * 整单折扣策略
 *
 * 计算规则：
 * 实际应付金额 = 原价合计 × 折扣率
 */
public class DiscountStrategyImpl implements DiscountStrategy {

    @Override
    public BigDecimal calculate(
            BigDecimal originalTotal,
            Promotion promotion) {

        // 获取数据库中配置的折扣率
        BigDecimal discountRate = promotion.getDiscountRate();

        // 校验折扣率是否合法
        if (discountRate == null
                || discountRate.compareTo(BigDecimal.ZERO) <= 0
                || discountRate.compareTo(BigDecimal.ONE) > 0) {

            throw new IllegalArgumentException("折扣率无效");
        }

        // 计算折扣后的实际应付金额
        return originalTotal
                .multiply(discountRate)
                .setScale(2, RoundingMode.HALF_UP);
    }
}