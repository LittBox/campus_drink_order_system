package ynu.edu.backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import io.swagger.v3.oas.annotations.tags.Tag;
import ynu.edu.backend.dto.AddCupRequest;
import ynu.edu.backend.dto.CartResponse;
import ynu.edu.backend.service.CartService;

import java.math.BigDecimal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/cart")
@Tag(name = "购物车管理", description = "购物车相关操作接口")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    @Operation(summary = "查询当前购物车")
    public CartResponse getCart() {
        return cartService.getCart();
    }

    @PostMapping("/addCup")
    @Operation(summary = "加入一杯饮品")
    public CartResponse addCup(@RequestBody AddCupRequest request) {
        return cartService.addCup(
                request);
    }

    @PostMapping("/undo")
    @Operation(summary = "撤销上一步操作")
    public CartResponse undoLastOperation() {
        return cartService.undoLastOperation();
    }

    @DeleteMapping("/rmCup/{cupNo}")
    @Operation(summary = "移除指定杯号的饮品")
    public CartResponse removeCup(@PathVariable("cupNo") Long cupNo) {
        return cartService.removeCup(cupNo);
    }

    @GetMapping("/total")
    @Operation(summary = "计算购物车原价合计")
    public BigDecimal calculateOriginalTotal() {
        return cartService.calculateOriginalTotal();
    }

    @PutMapping("/promotion")
    @Operation(summary = "切换整单优惠")
    public CartResponse switchPromotion(
            @RequestParam("promotionId") Long promotionId) {
        return cartService.switchPromotion(promotionId);
    }

}