package ynu.edu.backend.dto;

import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 店内看板响应 DTO
 * 用于封装待制作清单和累计销量数据
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DashboardResponse {

    /** 待制作订单项列表 */
    private List<PendingOrderItem> pendingOrderItems;

    /** 各基础饮品累计销售数据列表 */
    private List<DrinkSales> drinkSales;
}