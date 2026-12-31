package ynu.edu.backend.dto;

import lombok.Data;

/**
 * 待制作饮品明细 DTO
 * 每个对象代表一杯待制作的饮品
 */
@Data
public class PendingOrderItem {

    /** 订单号，直接使用 Order 的主键 ID */
    private Long orderNo;

    /** 饮品在所属订单中的行序 */
    private Integer lineNo;

    /** 基础饮品名称 */
    private String drinkName;

    /** 下单时保存的配料 JSON 快照 */
    private String toppingList;
}