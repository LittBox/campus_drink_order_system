package ynu.edu.backend.store;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import ynu.edu.backend.dto.CartItem;
import ynu.edu.backend.entity.OrderItem;
import ynu.edu.backend.mapper.*;

@Component
@RequiredArgsConstructor
public class CheckoutPolicy {
  private final DrinkMapper drinks;
  private final ToppingMapper toppings;

  public void verifyAndSnapshot(CartItem cup, OrderItem item) {
    var d = drinks.selectById(cup.getDrinkId());
    if (d == null
        || d.getStatus() != 1
        || !d.getName().equals(cup.getDrinkName())
        || d.getBasePrice().compareTo(cup.getBasePrice()) != 0) changed(cup);
    for (int i = 0; i < cup.getToppingIds().size(); i++) {
      var t = toppings.selectById(cup.getToppingIds().get(i));
      if (t == null
          || t.getStatus() != 1
          || !t.getName().equals(cup.getToppingNames().get(i))
          || t.getPrice().compareTo(cup.getToppingPrices().get(i)) != 0) changed(cup);
    }
    item.setDrinkId(d.getId());
    item.setCategory(d.getCategory());
    item.setImage(d.getImage());
  }

  private void changed(CartItem cup) {
    throw new IllegalArgumentException("第 " + cup.getLineNo() + " 杯的菜单已变更，请移除后重新选择");
  }
}
