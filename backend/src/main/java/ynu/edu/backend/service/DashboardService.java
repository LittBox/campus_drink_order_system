package ynu.edu.backend.service;

import java.util.List;
import ynu.edu.backend.dto.DashboardResponse;
import ynu.edu.backend.dto.PendingOrderItem;
import ynu.edu.backend.dto.DrinkSales;

public interface DashboardService {

    /**
     * 获取店内看板数据
     * 包含待制作清单和累计销量
     */
    DashboardResponse getDashboardStats();

    /**
     * 获取待制作清单
     * 按订单确认顺序倒序排列，
     * 同一订单内按饮品行序升序排列
     */
    List<PendingOrderItem> getPendingOrders();

    /**
     * 获取各基础饮品的累计销售杯数
     * 仅统计已确认订单，无销量的饮品显示为0
     */
    List<DrinkSales> getDrinkSales();
}