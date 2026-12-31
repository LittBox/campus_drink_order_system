package ynu.edu.backend.store;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import ynu.edu.backend.entity.*;
import ynu.edu.backend.mapper.*;

@RestController
@RequestMapping("/staff")
@RequiredArgsConstructor
public class StockController {
  private final DrinkMapper drinks;
  private final ToppingMapper toppings;

  @GetMapping("/menu")
  public Object menu() {
    return Map.of(
        "drinks",
        drinks.selectList(new QueryWrapper<Drink>().orderByAsc("id")),
        "toppings",
        toppings.selectList(new QueryWrapper<Topping>().orderByAsc("id")));
  }

  private void validate(String name, BigDecimal price, Integer status) {
    if (name == null
        || name.isBlank()
        || name.strip().length() > 50
        || price == null
        || price.signum() < 0
        || price.scale() > 2
        || price.compareTo(new BigDecimal("99999999.99")) > 0
        || status == null
        || (status != 0 && status != 1)) throw new IllegalArgumentException("请检查名称、价格和上架状态");
  }

  @PostMapping("/drinks")
  @Transactional
  public Drink drink(@RequestBody Drink d) {
    validate(d.getName(), d.getBasePrice(), d.getStatus());
    d.setName(d.getName().strip());
    if (d.getCategory() == null || d.getCategory().isBlank() || d.getCategory().length() > 30)
      throw new IllegalArgumentException("请填写有效分类");
    if (d.getImage() != null && !d.getImage().matches("[a-f0-9-]{36}\\.png"))
      throw new IllegalArgumentException("图片无效");
    if (drinks.selectCount(
            new QueryWrapper<Drink>()
                .eq("name", d.getName())
                .ne(d.getId() != null, "id", d.getId()))
        > 0) throw new IllegalArgumentException("饮品名称已存在");
    if (d.getId() == null) drinks.insert(d);
    else if (drinks.updateById(d) != 1) throw new IllegalArgumentException("没有该饮品");
    return d;
  }

  @PostMapping("/toppings")
  @Transactional
  public Topping topping(@RequestBody Topping t) {
    validate(t.getName(), t.getPrice(), t.getStatus());
    t.setName(t.getName().strip());
    if (toppings.selectCount(
            new QueryWrapper<Topping>()
                .eq("name", t.getName())
                .ne(t.getId() != null, "id", t.getId()))
        > 0) throw new IllegalArgumentException("配料名称已存在");
    if (t.getId() == null) toppings.insert(t);
    else if (toppings.updateById(t) != 1) throw new IllegalArgumentException("没有该配料");
    return t;
  }
}
