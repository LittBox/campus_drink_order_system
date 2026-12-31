package ynu.edu.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ynu.edu.backend.entity.Drink;
import ynu.edu.backend.entity.Promotion;
import ynu.edu.backend.entity.Topping;
import ynu.edu.backend.service.impl.MenuServiceimpl;

import java.util.List;

@RestController
@RequestMapping("/menu")
@Tag(name = "菜单管理", description = "饮品、配料及优惠规则查询接口")
public class MenuController {

    private final MenuServiceimpl menuService;

    // 构造器注入
    public MenuController(MenuServiceimpl menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/drinks")
    @Operation(
        summary = "查询饮品菜单",
        description = "获取所有状态为1的基础饮品及价格"
    )
    public List<Drink> getDrinks() {
        return menuService.getDrinks();
    }

    @GetMapping("/toppings")
    @Operation(
        summary = "查询配料菜单",
        description = "获取所有状态为1的配料及价格"
    )
    public List<Topping> getToppings() {
        return menuService.getToppings();
    }

    @GetMapping("/promotions")
    @Operation(
        summary = "查询促销活动",
        description = "获取所有状态为1的促销活动"
    )
    public List<Promotion> getPromotions() {
        return menuService.getPromotions();
    }

}