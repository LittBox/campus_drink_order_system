package ynu.edu.backend.store;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ynu.edu.backend.entity.*;
import ynu.edu.backend.exception.BusinessException;
import ynu.edu.backend.mapper.*;

@RestController
@RequestMapping("/staff/orders")
@RequiredArgsConstructor
public class QueueController {
  private final OrderMapper orders;
  private final OrderItemMapper items;

  public record Row(Order order, List<OrderItem> items) {}

  public record Advance(String from) {}

  private static final Map<String, String> NEXT =
      Map.of("PENDING", "MAKING", "MAKING", "READY", "READY", "DONE");

  @GetMapping
  @Transactional(readOnly = true)
  public List<Row> list(
      @RequestParam(required = false) LocalDate date,
      @RequestParam(required = false) Long number,
      @RequestParam(defaultValue = "false") boolean open) {
    var query = new QueryWrapper<Order>();
    LocalDate today = OrderExpiry.today();
    if (number != null) query.eq("id", number);
    if (open) query.in("stage", OrderExpiry.ACTIVE);
    if (open || number == null) {
      if (open || date == null) date = today;
      query.ge("created_at", date.atStartOfDay()).lt("created_at", date.plusDays(1).atStartOfDay());
    }
    var selected = orders.selectList(query.orderByAsc("created_at", "id"));
    if (selected.isEmpty()) return List.of();
    selected.forEach(o -> o.setStage(OrderExpiry.effectiveStage(o, today)));
    var grouped =
        items
            .selectList(
                new QueryWrapper<OrderItem>()
                    .in("order_id", selected.stream().map(Order::getId).toList())
                    .orderByAsc("line_no"))
            .stream()
            .collect(Collectors.groupingBy(OrderItem::getOrderId));
    return selected.stream()
        .map(o -> new Row(o, grouped.getOrDefault(o.getId(), List.of())))
        .toList();
  }

  @PostMapping("/{id}/advance")
  public Map<String, String> advance(@PathVariable long id, @RequestBody Advance body) {
    if (body.from() == null || !NEXT.containsKey(body.from()))
      throw new IllegalArgumentException("订单无法继续流转");
    LocalDate today = OrderExpiry.today();
    String next = NEXT.get(body.from());
    if (orders.update(
            null,
            new UpdateWrapper<Order>().eq("id", id).eq("stage", body.from())
                .ge("created_at", today.atStartOfDay())
                .lt("created_at", today.plusDays(1).atStartOfDay()).set("stage", next))
        != 1) throw new BusinessException(409, "订单已过期或状态已变化，请刷新列表");
    return Map.of("stage", next);
  }
}
