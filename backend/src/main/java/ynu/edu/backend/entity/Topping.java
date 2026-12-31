package ynu.edu.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;


@Data
@TableName("toppings")
public class Topping {

    //自增主键，不使用UUID
    //JPA 可以直接自动生成 UUID 类型的主键，而 MyBatis-Plus 默认的 ASSIGN_UUID 策略生成的是 String 类型的 UUID
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String name;

    private BigDecimal price;

    private Integer status;
}
