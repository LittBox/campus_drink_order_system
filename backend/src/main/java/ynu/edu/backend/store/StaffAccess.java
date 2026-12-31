package ynu.edu.backend.store;

import jakarta.servlet.http.*;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;
import ynu.edu.backend.exception.BusinessException;

@Configuration
public class StaffAccess implements WebMvcConfigurer, HandlerInterceptor {
  private final String key;

  public StaffAccess() {
    String configured = System.getenv("TEA_ADMIN_KEY");
    if (configured == null || configured.isBlank()) {
      key = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
      System.out.println("店员登录码 / Staff code: " + key);
    } else key = configured;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this).addPathPatterns("/staff/**", "/dashboard/**");
  }

  @Override
  public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) {
    if (!key.equals(req.getHeader("X-Staff-Key")))
      throw new BusinessException(401, "请输入后端启动窗口中的店员登录码");
    return true;
  }
}
