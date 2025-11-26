package com.sungrow.inventory.dto.report;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryReportResponse {

    private Integer totalProducts;
    private Integer lowStockProducts;
    private BigDecimal totalInventoryValue;
    private List<ProductStockInfo> lowStockItems;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ProductStockInfo {
        private Long productId;
        private String productName;
        private Integer currentStock;
        private BigDecimal price;
    }
}
