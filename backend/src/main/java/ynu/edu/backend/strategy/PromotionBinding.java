package ynu.edu.backend.strategy;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 通过增加同类型的 Bean 注册新策略，不需要编辑购物车业务。 */
public record PromotionBinding(int type, DiscountStrategy strategy) {
  @Configuration(proxyBeanMethods = false)
  public static class Defaults {
    @Bean
    PromotionBinding percentage() {
      return new PromotionBinding(1, new DiscountStrategyImpl());
    }

    @Bean
    PromotionBinding threshold() {
      return new PromotionBinding(2, new FullReductionStrategy());
    }
  }
}
