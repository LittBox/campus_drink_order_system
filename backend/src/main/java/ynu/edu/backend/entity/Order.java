package ynu.edu.backend.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;


@Data
@TableName("orders")
public class Order {
    private String stage;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private LocalDateTime createdAt;

    private String promotionName;

    private Integer promotionType;

    private BigDecimal originalPaid;

    private BigDecimal discount;

    private BigDecimal actualPaid;
}
