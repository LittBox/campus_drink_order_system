package ynu.edu.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;


@Data
@TableName("order_items")
public class OrderItem {
    private Long drinkId;
    private String category;
    private String image;

    //自增主键
    @TableId(value = "id", type = IdType.AUTO) 
    private Long id;

    private Long orderId;

    private Integer lineNo;

    private String drinkName;

    private BigDecimal unitPrice;

    private String toppingList;
}
