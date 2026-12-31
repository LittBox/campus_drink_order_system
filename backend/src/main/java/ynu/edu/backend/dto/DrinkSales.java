package ynu.edu.backend.dto;

import lombok.Data;

@Data 
public class DrinkSales {
    /** 基础饮品名称 */
    private String drinkName;

    /** 累计销售杯数 */
    private Long sales;
}
