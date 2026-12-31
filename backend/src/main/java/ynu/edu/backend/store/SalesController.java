package ynu.edu.backend.store;

import java.math.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/staff")
@RequiredArgsConstructor
public class SalesController {
  private final JdbcTemplate db;

  public record Product(String name, String category, Long drinkId, String image, long cups) {}

  public record Point(String label, BigDecimal paid, long orders, long cups) {
    Point plus(BigDecimal amount, long count) {
      return new Point(label, paid.add(amount), orders + 1, cups + count);
    }
  }

  private List<Product> products(String filter, Object... args) {
    String sql =
        """
        select i.drink_name,i.category,i.drink_id,max(i.image),count(*) as units
        from order_items i join orders o on o.id=i.order_id
        """
            + filter
            + " group by i.drink_id,i.drink_name,i.category order by units desc,i.drink_name";
    return db.query(
        sql,
        (rs, n) ->
            new Product(
                rs.getString(1),
                rs.getString(2),
                rs.getObject(3, Long.class),
                rs.getString(4),
                rs.getLong(5)),
        args);
  }

  @GetMapping("/cumulative")
  public List<Product> cumulative() {
    return products("");
  }

  @GetMapping("/sales")
  @Transactional(readOnly = true)
  public Object report(@RequestParam LocalDate start, @RequestParam LocalDate end) {
    long days = ChronoUnit.DAYS.between(start, end);
    if (days < 0 || days > 365) throw new IllegalArgumentException("请选择 1 至 366 天的日期范围");
    boolean hourly = days == 0;
    int size =
        hourly
            ? (start.equals(LocalDate.now()) ? LocalTime.now().getHour() + 1 : 24)
            : (int) days + 1;
    var points = new ArrayList<Point>();
    for (int i = 0; i < size; i++) {
      String label = hourly ? String.format("%02d:00", i) : start.plusDays(i).toString();
      points.add(new Point(label, BigDecimal.ZERO, 0, 0));
    }
    var from = start.atStartOfDay();
    var until = end.plusDays(1).atStartOfDay();
    var total = new Point("合计", BigDecimal.ZERO, 0, 0);
    String sql =
        """
        select o.created_at,o.actual_paid,count(i.id)
        from orders o join order_items i on i.order_id=o.id
        where o.created_at>=? and o.created_at<?
        group by o.id,o.created_at,o.actual_paid
        """;
    record Payment(LocalDateTime at, BigDecimal paid, long cups) {}
    for (var p :
        db.query(
            sql,
            (r, n) ->
                new Payment(r.getTimestamp(1).toLocalDateTime(), r.getBigDecimal(2), r.getLong(3)),
            from,
            until)) {
      int index =
          hourly ? p.at.getHour() : (int) ChronoUnit.DAYS.between(start, p.at.toLocalDate());
      if (index >= size) continue;
      points.set(index, points.get(index).plus(p.paid, p.cups));
      total = total.plus(p.paid, p.cups);
    }
    return Map.of(
        "total",
        total,
        "points",
        points,
        "products",
        products("where o.created_at>=? and o.created_at<?", from, until),
        "average",
        total.orders == 0
            ? BigDecimal.ZERO
            : total.paid.divide(BigDecimal.valueOf(total.orders), 2, RoundingMode.HALF_UP));
  }
}
