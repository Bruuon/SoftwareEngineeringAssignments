package elm.trade.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/** 商家端单店经营数据看板汇总视图。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MerchantAnalyticsVO {
    private Long shopId;
    private int days;
    private BigDecimal totalTurnover;
    private BigDecimal todayTurnover;
    private int totalOrders;
    private int validOrders;
    private int completedOrders;
    private int cancelledOrders;
    private int pendingOrders;
    private int todayOrders;
    private BigDecimal avgOrderAmount;
    private double completionRate;
    private List<DailyTrend> dailyTrends;
    private List<TopItem> topItems;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DailyTrend {
        private String date;
        private BigDecimal turnover;
        private int validOrders;
        private int cancelledOrders;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TopItem {
        private String itemName;
        private Integer itemType;
        private int quantity;
        private BigDecimal salesAmount;
    }
}
