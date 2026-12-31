package ynu.edu.backend.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;


/**
 * 基础饮品实体类
 */
@Data
@TableName("drinks")
public class Drink {
    private String image;

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 饮品名称
     */
    private String name;

    /**
     * 饮品分类
     */
    private String category;

    /**
     * 基础价格
     */
    private BigDecimal basePrice;

    /**
     * 是否启用：0-禁用，1-启用
     */
    private Integer status;
}
