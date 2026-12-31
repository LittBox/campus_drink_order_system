package ynu.edu.backend.entity;

import java.math.BigDecimal;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;



@Data
@TableName("promotions")
public class Promotion {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private String name;

    private Integer type;

    private Integer status;

    private BigDecimal threshold;// 达到这个值才能获得减免优惠

    private BigDecimal reduction;// 减免金额

    private BigDecimal discountRate;// 折扣率
}
