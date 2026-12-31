package ynu.edu.backend;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("ynu.edu.backend.mapper")
public class BackendApplication {
	/**
	 * 校园饮品订单后端启动类 - Spring Boot 4
	 * 
	 * @author xiangyu zeng
	 */
	public static void main(String[] args) {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
		SpringApplication.run(BackendApplication.class, args);
		System.out.println("========================================");
		System.out.println("🎉 Spring Boot 4 饮品订单系统后端启动成功！");
		System.out.println("========================================");
	}

}
