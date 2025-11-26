package com.sungrow.inventory.dto.report;

import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalesReportResponse {

    private Long productId;
    private String productName;
    private BigDecimal totalQuantitySold;
    private BigDecimal totalRevenue;
}
