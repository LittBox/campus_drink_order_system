package ynu.edu.backend.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;

import ynu.edu.backend.dto.CartResponse;
import ynu.edu.backend.dto.AddCupRequest;
import ynu.edu.backend.dto.CartItem;

import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.Topping;
import ynu.edu.backend.entity.Promotion;

import ynu.edu.backend.mapper.DrinkMapper;
import ynu.edu.backend.mapper.ToppingMapper;
import ynu.edu.backend.mapper.PromotionMapper;

import ynu.edu.backend.service.CartService;
import ynu.edu.backend.strategy.*;

@Service
public class CartServiceimpl implements CartService {

    private final DrinkMapper drinkMapper;
    private final ToppingMapper toppingMapper;
    private final PromotionMapper promotionMapper;

    /** 当前购物车饮品列表，保存在后端内存中 */
    private final List<CartItem> items = new ArrayList<>();

    /** 购物车历史快照栈，用于实现连续撤销 */
    private final Deque<List<CartItem>> history = new ArrayDeque<>();//使用double-end queue实现，支持在两端进行插入和删除操作


    /** 默认优惠规则 ID：整单九折 */
    private static final Long DEFAULT_PROMOTION_ID = 1L;

    /** 当前选中的优惠规则 ID */
    private Long promotionId = DEFAULT_PROMOTION_ID;

    /** 杯号生成序列 */
    private Long nextCupId = 1L;

    /** 优惠策略注册表 */
    private final Map<Integer, DiscountStrategy> strategies = Map.of(
            1, new DiscountStrategyImpl(),
            2, new FullReductionStrategy()
    );

    /**
     * 构造器注入
     */
    public CartServiceimpl(
            DrinkMapper drinkMapper,
            ToppingMapper toppingMapper,
            PromotionMapper promotionMapper) {

        this.drinkMapper = drinkMapper;
        this.toppingMapper = toppingMapper;
        this.promotionMapper = promotionMapper;
    }

    /**
     * 查询当前购物车及结算信息
     */
    @Override
    public synchronized CartResponse getCart() {

        return buildCartResponse(items, promotionId, !history.isEmpty());
    }

    /**
     * 加入一杯饮品
     */
    @Override
    public synchronized CartResponse addCup(
            AddCupRequest request) {

        Long drinkId = request.drinkId();
        List<Long> toppingIds = request.toppingIds();

        // 1. 校验基础饮品
        if (drinkId == null) {
            throw new IllegalArgumentException("选项无效");
        }

        Drink drink = drinkMapper.selectById(drinkId);

        if (drink == null || !Objects.equals(drink.getStatus(), 1)) {
            throw new IllegalArgumentException("选项无效");
        }

        // 2. 未选择配料时使用空列表
        if (toppingIds == null) {
            toppingIds = Collections.emptyList();
        }

        // 3. 校验配料是否重复或包含空值
        Set<Long> uniqueIds = new HashSet<>(toppingIds);

        if (uniqueIds.size() != toppingIds.size()
                || uniqueIds.contains(null)) {
            throw new IllegalArgumentException("选项无效");
        }

        // 4. 查询配料并计算配料合计价格
        BigDecimal toppingPrice = BigDecimal.ZERO;

        List<Long> selectedIds = new ArrayList<>(toppingIds);
        List<String> toppingNames = new ArrayList<>();
        List<BigDecimal> toppingPrices = new ArrayList<>();

        // 保证配料展示顺序一致
        selectedIds.sort(Long::compareTo);

        for (Long toppingId : selectedIds) {

            Topping topping = toppingMapper.selectById(toppingId);

            if (topping == null
                    || !Objects.equals(topping.getStatus(), 1)) {
                throw new IllegalArgumentException("选项无效");
            }

            toppingPrice = toppingPrice.add(topping.getPrice());
            toppingPrices.add(topping.getPrice());
            toppingNames.add(topping.getName());
        }

        // 5. 创建购物车杯项
        CartItem item = new CartItem();

        item.setCupId(nextCupId);
        item.setLineNo(items.size() + 1);
        item.setDrinkId(drink.getId());
        item.setDrinkName(drink.getName());
        item.setBasePrice(drink.getBasePrice());
        item.setToppingIds(selectedIds);
        item.setToppingNames(toppingNames);
        item.setToppingPrices(toppingPrices);
        item.setToppingPrice(toppingPrice);

        // 6. 构造操作后的购物车状态
        List<CartItem> updatedItems = copyItems(items);
        updatedItems.add(item);

        // 7. 提前完成计价，避免计价失败后购物车状态被修改
        CartResponse response =
                buildCartResponse(updatedItems, promotionId, true);

        // 8. 保存操作前的购物车快照
        saveSnapshot();

        // 9. 更新购物车状态
        items.add(item);
        nextCupId++;

        return response;
    }

    /**
     * 移除指定杯号的饮品
     */
    @Override
    public synchronized CartResponse removeCup(Long cupNo) {

        // 1. 校验杯号
        if (cupNo == null || cupNo <= 0) {
            throw new IllegalArgumentException("找不到这杯饮品");
        }

        // 2. 查找饮品所在位置
        int index = -1;

        for (int i = 0; i < items.size(); i++) {

            if (Objects.equals(items.get(i).getCupId(), cupNo)) {
                index = i;
                break;
            }
        }

        // 3. 校验饮品是否存在
        if (index == -1) {
            throw new IllegalArgumentException("找不到这杯饮品");
        }

        // 4. 构造移除后的购物车状态
        List<CartItem> updatedItems = copyItems(items);
        updatedItems.remove(index);

        // 5. 重新计算行序
        refreshLineNumbers(updatedItems);

        // 6. 提前完成计价
        CartResponse response =
                buildCartResponse(updatedItems, promotionId, true);

        // 7. 保存移除前的购物车快照
        saveSnapshot();

        // 8. 更新购物车状态
        items.clear();
        items.addAll(updatedItems);

        return response;
    }

    /**
     * 撤销最近一次成功的加杯或移除操作
     */
    @Override
    public synchronized CartResponse undoLastOperation() {

        // 1. 判断是否存在可撤销操作
        if (history.isEmpty()) {
            throw new IllegalStateException("没有可撤销的操作");
        }

        // 2. 获取最近一次操作前的购物车快照
        List<CartItem> previousItems = copyItems(history.peek());

        // 3. 按当前优惠规则重新计价
        CartResponse response = buildCartResponse(
                previousItems,
                promotionId,
                history.size() > 1
        );

        // 4. 恢复购物车状态
        items.clear();
        items.addAll(previousItems);

        // 5. 撤销成功后，历史快照出栈
        history.pop();

        return response;
    }

    /**
     * 计算当前购物车原价合计
     */
    @Override
    public synchronized BigDecimal calculateOriginalTotal() {

        return calculateTotal(items);
    }

    /**
     * 切换整单优惠规则
     * 不改变购物车明细及撤销历史
     */
    @Override
    public synchronized CartResponse switchPromotion(Long promotionId) {

        // 1. 校验优惠规则 ID
        if (promotionId == null) {
            throw new IllegalArgumentException("选项无效");
        }

        // 2. 查询优惠规则
        Promotion promotion = promotionMapper.selectById(promotionId);

        // 3. 校验优惠规则是否合法
        if (promotion == null
                || !Objects.equals(promotion.getStatus(), 1)
                || !strategies.containsKey(promotion.getType())) {

            throw new IllegalArgumentException("选项无效");
        }

        // 4. 使用新优惠规则重新计价
        CartResponse response = buildCartResponse(
                items,
                promotionId,
                !history.isEmpty()
        );

        // 5. 计价成功后切换优惠
        this.promotionId = promotionId;

        return response;
    }

    /**
     * 清空购物车
     * 仅在订单事务成功提交后调用
     */
    @Override
    public synchronized void clearCart() {

        items.clear();

        history.clear();

        promotionId = DEFAULT_PROMOTION_ID;

        nextCupId = 1L;
    }

    @Override
    public synchronized <T> T withCartLock(Supplier<T> action) {
        return Objects.requireNonNull(action, "action").get();
    }

    /**
     * 保存当前购物车快照
     *
     * 备忘录模式：
     * 在修改购物车之前保存其完整状态，
     * 以便后续执行撤销操作。
     */
    private void saveSnapshot() {

        history.push(copyItems(items));
    }

    /**
     * 深拷贝购物车饮品列表
     *
     * 防止当前购物车与历史快照共享可变对象，
     * 导致修改行序时影响历史记录。
     */
    private List<CartItem> copyItems(List<CartItem> source) {

        List<CartItem> result = new ArrayList<>();

        for (CartItem item : source) {

            CartItem copy = new CartItem();

            copy.setCupId(item.getCupId());
            copy.setLineNo(item.getLineNo());
            copy.setDrinkId(item.getDrinkId());
            copy.setDrinkName(item.getDrinkName());
            copy.setBasePrice(item.getBasePrice());
            copy.setToppingPrice(item.getToppingPrice());

            copy.setToppingIds(
                    new ArrayList<>(item.getToppingIds())
            );

            copy.setToppingNames(
                    new ArrayList<>(item.getToppingNames())
            );

            copy.setToppingPrices(
                    new ArrayList<>(item.getToppingPrices())
            );

            result.add(copy);
        }

        return result;
    }

    /**
     * 重新计算购物车饮品行序
     * 不改变每杯饮品的唯一杯号
     */
    private void refreshLineNumbers(List<CartItem> cartItems) {

        for (int i = 0; i < cartItems.size(); i++) {

            cartItems.get(i).setLineNo(i + 1);
        }
    }

    /**
     * 计算指定购物车明细的原价合计
     */
    private BigDecimal calculateTotal(List<CartItem> cartItems) {

        BigDecimal total = BigDecimal.ZERO;

        for (CartItem item : cartItems) {

            total = total.add(item.getUnitPrice());
        }

        return total.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 构建购物车响应对象
     * 统一处理优惠计价及 DTO 封装
     */
    private CartResponse buildCartResponse(
            List<CartItem> cartItems,
            Long selectedPromotionId,
            boolean canUndo) {

        // 1. 查询当前优惠规则
        Promotion promotion =
                promotionMapper.selectById(selectedPromotionId);

        if (promotion == null
                || !Objects.equals(promotion.getStatus(), 1)) {

            throw new IllegalStateException("优惠规则不存在或不可用");
        }

        // 2. 计算原价合计
        BigDecimal originalTotal = calculateTotal(cartItems);

        // 3. 根据优惠类型选择计价策略
        DiscountStrategy strategy =
                strategies.get(promotion.getType());

        if (strategy == null) {
            throw new IllegalStateException("不支持的优惠类型");
        }

        // 4. 计算实际应付金额
        BigDecimal actualPaid = strategy.calculate(
                originalTotal,
                promotion
        ).setScale(2, RoundingMode.HALF_UP);

        // 5. 封装购物车响应 DTO
        CartResponse response = new CartResponse();

        response.setItems(copyItems(cartItems));
        response.setPromotionId(selectedPromotionId);
        response.setPromotionName(promotion.getName());
        response.setOriginalTotal(originalTotal);
        response.setActualPaid(actualPaid);
        response.setDiscount(originalTotal.subtract(actualPaid));
        response.setCanUndo(canUndo);

        return response;
    }
}