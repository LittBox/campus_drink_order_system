package ynu.edu.backend.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import ynu.edu.backend.dto.DashboardResponse;
import ynu.edu.backend.dto.PendingOrderItem;
import ynu.edu.backend.dto.DrinkSales;
import ynu.edu.backend.service.DashboardService;

@RestController
@RequestMapping("/dashboard")
@Tag(name = "看板管理", description = "待制作清单及累计销量查询接口")
public class DashboardController {

    private final DashboardService dashboardService;

    /**
     * 构造器注入
     */
    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /**
     * 查询店内看板汇总数据
     */
    @GetMapping("/stats")
    @Operation(
        summary = "查询店内看板",
        description = "获取待制作清单及各基础饮品累计销量"
    )
    public DashboardResponse getDashboardStats() {
        return dashboardService.getDashboardStats();
    }

    /**
     * 查询待制作清单
     */
    @GetMapping("/pending")
    @Operation(
        summary = "查询待制作清单",
        description = "按订单确认时间倒序、同一订单内饮品行序升序展示"
    )
    public List<PendingOrderItem> getPendingOrders() {
        return dashboardService.getPendingOrders();
    }

    /**
     * 查询各基础饮品累计销量
     */
    @GetMapping("/sales")
    @Operation(
        summary = "查询累计销量",
        description = "统计已确认订单中各基础饮品的销售杯数"
    )
    public List<DrinkSales> getDrinkSales() {
        return dashboardService.getDrinkSales();
    }
}