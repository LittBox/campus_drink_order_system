package ynu.edu.backend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import ynu.edu.backend.dto.MenuDTO;
import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.Promotion;
import ynu.edu.backend.entity.Topping;
import ynu.edu.backend.mapper.DrinkMapper;
import ynu.edu.backend.mapper.PromotionMapper;
import ynu.edu.backend.mapper.ToppingMapper;
import ynu.edu.backend.service.MenuService;

import java.util.List;

@Service
public class MenuServiceimpl implements MenuService {

    private final DrinkMapper drinkMapper;
    private final ToppingMapper toppingMapper;
    private final PromotionMapper promotionMapper;

    // 构造器注入
    public MenuServiceimpl(DrinkMapper drinkMapper, ToppingMapper toppingMapper, PromotionMapper promotionMapper) {
        this.drinkMapper = drinkMapper;
        this.toppingMapper = toppingMapper;
        this.promotionMapper = promotionMapper;
    }

    /**
     * 查询所有可选基础饮品
     *
     * @return 可选饮品列表
     */
    public List<Drink> getDrinks() {
        return drinkMapper.selectList(
                new LambdaQueryWrapper<Drink>()
                        .eq(Drink::getStatus, 1)
                        .orderByAsc(Drink::getId));
    }

    /**
     * 查询所有可选配料
     *
     * @return 可选配料列表
     */
    public List<Topping> getToppings() {
        return toppingMapper.selectList(
                new LambdaQueryWrapper<Topping>()
                        .eq(Topping::getStatus, 1)
                        .orderByAsc(Topping::getId));
    }

    /**
     * 查询所有可用的促销活动
     *
     * @return 可用促销活动列表
     */
    public List<Promotion> getPromotions() {
        return promotionMapper.selectList(
                new LambdaQueryWrapper<Promotion>()
                        .eq(Promotion::getStatus, 1)
                        .orderByAsc(Promotion::getId));
    }

    @Override
    public MenuDTO getMenu() {
        // 基础饮品实体转换为饮品选项 DTO
    List<MenuDTO.DrinkOption> drinks = getDrinks()
            .stream()
            .map(drink -> new MenuDTO.DrinkOption(
                    String.valueOf(drink.getId()),
                    drink.getName(),
                    drink.getBasePrice()
            ))
            .toList();

    // 配料实体转换为配料选项 DTO
    List<MenuDTO.ToppingOption> toppings = getToppings()
            .stream()
            .map(topping -> new MenuDTO.ToppingOption(
                    String.valueOf(topping.getId()),
                    topping.getName(),
                    topping.getPrice()
            ))
            .toList();

    // 优惠实体转换为优惠选项 DTO
    List<MenuDTO.DiscountOption> discounts = getPromotions()
            .stream()
            .map(promotion -> new MenuDTO.DiscountOption(
                    String.valueOf(promotion.getId()),
                    promotion.getName()
            ))
            .toList();

    // 聚合菜单数据
    return new MenuDTO(drinks, toppings, discounts);
    }
}