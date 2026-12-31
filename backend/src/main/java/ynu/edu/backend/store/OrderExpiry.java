package ynu.edu.backend.store;

import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ynu.edu.backend.entity.Order;
import ynu.edu.backend.mapper.OrderMapper;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class OrderExpiry {
  private static final String ZONE = "Asia/Shanghai";
  static final Set<String> ACTIVE = Set.of("PENDING", "MAKING", "READY");
  private final OrderMapper orders;

  public static LocalDate today() {
    return LocalDate.now(ZoneId.of(ZONE));
  }

  // 即使定时任务尚未完成，读接口也按营业日返回状态。
  public static String effectiveStage(Order order, LocalDate today) {
    return ACTIVE.contains(order.getStage()) && order.getCreatedAt().isBefore(today.atStartOfDay())
        ? "EXPIRED" : order.getStage();
  }

  @EventListener(ApplicationReadyEvent.class)
  @Scheduled(cron = "0 0 0 * * *", zone = ZONE)
  public void expirePreviousDays() {
    orders.update(null, new UpdateWrapper<Order>()
        .in("stage", ACTIVE)
        .lt("created_at", today().atStartOfDay())
        .set("stage", "EXPIRED"));
  }
}
