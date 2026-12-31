package ynu.edu.backend.store;

import java.util.*;
import ynu.edu.backend.dto.CartItem;

/** 快照由调用方深拷贝。成功的新操作才会清空重做分支。 */
public final class CartHistory {
  public record State(List<CartItem> items, Long promotion) {}

  private final Deque<State> past = new ArrayDeque<>();
  private final Deque<State> future = new ArrayDeque<>();

  public boolean canUndo() {
    return !past.isEmpty();
  }

  public boolean canRedo() {
    return !future.isEmpty();
  }

  public void remember(State current) {
    past.push(current);
    if (past.size() > 100) past.removeLast();
    future.clear();
  }

  public State peek(boolean redo) {
    State s = (redo ? future : past).peek();
    if (s == null) throw new IllegalArgumentException(redo ? "没有可重做的操作" : "没有可撤销的操作");
    return s;
  }

  public void move(boolean redo, State current) {
    (redo ? past : future).push(current);
    (redo ? future : past).pop();
  }

  public void clear() {
    past.clear();
    future.clear();
  }
}
