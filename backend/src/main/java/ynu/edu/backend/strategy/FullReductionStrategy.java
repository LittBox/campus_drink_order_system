package ynu.edu.backend.strategy;

import java.math.BigDecimal;
import java.math.RoundingMode;

import ynu.edu.backend.entity.Promotion;

/**
 * 整单满减策略
 *
 * 计算规则：
 * 原价合计达到满减门槛时，减去指定优惠金额；
 * 未达到满减门槛时，按照原价结算。
 */
public class FullReductionStrategy implements DiscountStrategy {

    @Override
    public BigDecimal calculate(
            BigDecimal originalTotal,
            Promotion promotion) {

        // 获取满减门槛
        BigDecimal threshold = promotion.getThreshold();

        // 获取减免金额
        BigDecimal reduction = promotion.getReduction();

        // 校验满减规则是否合法
        if (threshold == null
                || reduction == null
                || threshold.compareTo(BigDecimal.ZERO) <= 0
                || reduction.compareTo(BigDecimal.ZERO) < 0
                || reduction.compareTo(threshold) > 0) {

            throw new IllegalArgumentException("满减规则无效");
        }

        // 判断是否达到满减门槛
        if (originalTotal.compareTo(threshold) >= 0) {

            return originalTotal
                    .subtract(reduction)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        // 未达到门槛，按照原价结算
        return originalTotal.setScale(2, RoundingMode.HALF_UP);
    }
}