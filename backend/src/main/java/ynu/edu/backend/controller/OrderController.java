package ynu.edu.backend.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ynu.edu.backend.common.Result;
import ynu.edu.backend.dto.AddCupRequest;
import ynu.edu.backend.dto.CartResponse;
import ynu.edu.backend.dto.MenuDTO;
import ynu.edu.backend.dto.OrderResponse;
import ynu.edu.backend.service.CartService;
import ynu.edu.backend.service.MenuService;
import ynu.edu.backend.service.OrderService;

@RestController
@RequestMapping("/order")
@Tag(name = "订单管理", description = "订单相关操作接口")
public class OrderController {

  private final MenuService menuService;

  private final CartService cartService;

  private final OrderService orderService;

  // 构造器依赖注入
  public OrderController(
      MenuService menuService, CartService cartService, OrderService orderService) {
    this.menuService = menuService;
    this.cartService = cartService;
    this.orderService = orderService;
  }

  /** 获取菜单 GET /api/order/menu */
  @GetMapping("/menu")
  public Result<MenuDTO> getMenu() {
    return Result.success(menuService.getMenu());
  }

  /** 2. 获取当前购物车 GET /api/order/cart */
  @GetMapping("/cart")
  public Result<CartResponse> getCart() {
    return Result.success(cartService.getCart());
  }

  /** 3. 加入一杯饮品 POST /api/order/cart/items */
  @PostMapping("/cart/items")
  public Result<CartResponse> addCup(@RequestBody AddCupRequest request) {

    CartResponse cart = cartService.addCup(request);
    return Result.success(cart);
  }

  /** 4. 移除指定饮品 DELETE /api/order/cart/items/{cupId} */
  @DeleteMapping({ "/cart/items", "/cart/items/", "/cart/items/{cupId}" })
  public Result<CartResponse> removeCup(
      @PathVariable(value = "cupId", required = false) Long cupId) {

    CartResponse cart = cartService.removeCup(cupId);
    return Result.success(cart);
  }

  /** 5. 撤销上一步操作 POST /api/order/cart/undo */
  @PostMapping("/cart/redo")
  public Result<CartResponse> redo() {
    return Result.success(cartService.redoLastOperation());
  }

  @PostMapping("/cart/undo")
  public Result<CartResponse> undo() {

    CartResponse cart = cartService.undoLastOperation();
    return Result.success(cart);
  }

  /** 6. 切换优惠 PUT /api/order/cart/discount */
  @PutMapping("/cart/discount")
  public Result<CartResponse> switchPromotion(@RequestParam("promotionId") Long promotionId) {

    CartResponse cart = cartService.switchPromotion(promotionId);
    return Result.success(cart);
  }

  /** 7. 确认下单 POST /api/order/confirm */
  @PostMapping("/confirm")
  public Result<OrderResponse> confirmOrder(
      @org.springframework.web.bind.annotation.RequestHeader(value = "X-Cart-Revision", required = false) String revision) {
    if (revision != null) {
      return cartService.withCartLock(
          () -> {
            if (!revision.equals(cartService.getCart().getRevision())) {
              throw new ynu.edu.backend.exception.BusinessException(409, "购物车已变化，请刷新核对后再下单");
            }
            return Result.success(orderService.confirmOrder());
          });
    }

    OrderResponse order = orderService.confirmOrder();
    return Result.success(order);
  }

  /** 8. 根据订单号查询订单 GET /api/order/query?orderNo=xxx */
  @GetMapping("/query")
  public Result<OrderResponse> getOrder(
      @RequestParam(value = "orderNo", required = false) String orderNo) {

    OrderResponse order = orderService.getOrderByOrderNo(orderNo);
    return Result.success(order);
  }
}
