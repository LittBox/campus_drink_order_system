package ynu.edu.backend.service;

import java.math.BigDecimal;

import java.util.function.Supplier;

import ynu.edu.backend.dto.AddCupRequest;
import ynu.edu.backend.dto.CartResponse;

public interface CartService {

    /**
     * 查询当前购物车明细及结算信息
     *
     * @return 购物车信息
     */
    CartResponse getCart();

    /**
     * 将一杯饮品加入购物车
     *
     * @param drinkId    饮品 ID
     * @param toppingIds 配料 ID 列表
     * @return 更新后的购物车信息
     */
    CartResponse addCup(AddCupRequest request);

    /**
     * 移除购物车中的指定饮品
     *
     * @param cupNo 杯号
     * @return 更新后的购物车信息
     */
    CartResponse removeCup(Long cupNo);

    /**
     * 撤销最近一次成功的加杯或移除操作
     *
     * @return 更新后的购物车信息
     */
    CartResponse undoLastOperation();
    CartResponse redoLastOperation();

    /**
     * 计算购物车原价合计
     *
     * @return 原价合计
     */
    BigDecimal calculateOriginalTotal();

    /**
     * 切换当前整单优惠规则
     *
     * @param promotionId 优惠规则 ID
     * @return 更新后的购物车信息
     */
    CartResponse switchPromotion(Long promotionId);

    /**
     * 清空购物车及撤销历史，恢复默认优惠
     */
    void clearCart();

    /**
     * 在购物车锁保护下执行业务操作
     *
     * @param action 待执行的业务操作
     * @param <T>    业务返回类型
     * @return 业务执行结果
     */
    <T> T withCartLock(Supplier<T> action);
}
