package ynu.edu.backend.dto;

import java.math.BigDecimal;
import java.util.List;

public record MenuDTO(
        List<DrinkOption> drinks,
        List<ToppingOption> toppings,
        List<DiscountOption> discounts
) {

    // 基础饮品选项
    public record DrinkOption(
            String type,
            String name,
            BigDecimal price
    ) {}

    // 配料选项
    public record ToppingOption(
            String type,
            String name,
            BigDecimal price
    ) {}

    // 优惠选项
    public record DiscountOption(
            String type,
            String name
    ) {}
}