package ynu.edu.backend.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 购物车杯项
 * 用于表示购物车中的每一杯饮品及其配料、价格信息。
 * 保存在后端内存中，不直接持久化到数据库。
 */
@Data
@NoArgsConstructor
public class CartItem {

    /**
     * 杯号：当前购物车内唯一标识
     */
    private Long cupId;

    /**
     * 行序：当前饮品在购物车中的展示顺序
     */
    private Integer lineNo;

    /**
     * 基础饮品 ID
     */
    private Long drinkId;

    /**
     * 基础饮品名称
     */
    private String drinkName;

    /**
     * 基础饮品单价，不包含配料价格
     */
    private BigDecimal basePrice = BigDecimal.ZERO;

    /**
     * 所选配料 ID 列表
     */
    private List<Long> toppingIds = new ArrayList<>();

    /** 所选配料名称列表 */
    private List<String> toppingNames = new ArrayList<>();

    /**
     * 所选配料的单份价格列表
     * 与 toppingIds、toppingNames 的顺序保持一致
     */
    private List<BigDecimal> toppingPrices = new ArrayList<>();


    /**
     * 所选配料的价格合计
     */
    private BigDecimal toppingPrice = BigDecimal.ZERO;

    public CartItem(Long cupId,
            Integer lineNo,
            Long drinkId,
            String drinkName,
            BigDecimal basePrice,
            List<Long> toppings,
            BigDecimal toppingPrice) {

        this.cupId = cupId;
        this.lineNo = lineNo;
        this.drinkId = drinkId;
        this.drinkName = drinkName;
        this.basePrice = basePrice;
        this.toppingIds = toppings == null
                ? new ArrayList<>()
                : new ArrayList<>(toppings);
        this.toppingPrice = toppingPrice;
    }

    /**
     * 单杯总价 = 基础饮品单价 + 所有配料价格之和
     * 不包含整单优惠
     */
    public BigDecimal getUnitPrice() {
        return basePrice.add(toppingPrice);
    }
}