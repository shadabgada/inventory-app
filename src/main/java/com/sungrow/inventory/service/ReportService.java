package com.sungrow.inventory.service;

import com.sungrow.inventory.dto.report.InventoryReportResponse;
import com.sungrow.inventory.dto.report.SalesReportResponse;
import com.sungrow.inventory.entity.Product;
import com.sungrow.inventory.repository.OrderItemRepository;
import com.sungrow.inventory.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReportService {

    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;

    @Transactional(readOnly = true)
    public List<SalesReportResponse> getSalesReport(LocalDateTime start, LocalDateTime end) {
        log.info("Generating sales report from {} to {}", start, end);
        List<Object[]> results = orderItemRepository.getSalesReport(start, end);

        return results.stream()
                .map(row -> SalesReportResponse.builder()
                        .productId(((Number) row[0]).longValue())
                        .productName((String) row[1])
                        .totalQuantitySold(((Number) row[2]).longValue())
                        .totalRevenue((BigDecimal) row[3])
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public InventoryReportResponse getInventoryReport(Integer lowStockThreshold) {
        log.info("Generating inventory report with low stock threshold: {}", lowStockThreshold);
        List<Product> allProducts = productRepository.findByActiveTrue();
        BigDecimal totalInventoryValue = allProducts.stream()
                .map(p -> p.getPrice().multiply(BigDecimal.valueOf(p.getStockQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<Product> lowStockProducts = productRepository.findLowStockProducts(lowStockThreshold);
        List<InventoryReportResponse.ProductStockInfo> lowStockItems = lowStockProducts.stream()
                .map(p -> InventoryReportResponse.ProductStockInfo.builder()
                        .productId(p.getId())
                        .productName(p.getName())
                        .currentStock(p.getStockQuantity())
                        .price(p.getPrice())
                        .build())
                .collect(Collectors.toList());

        return InventoryReportResponse.builder()
                .totalProducts(allProducts.size())
                .lowStockProducts(lowStockProducts.size())
                .totalInventoryValue(totalInventoryValue)
                .lowStockItems(lowStockItems)
                .build();
    }
}
