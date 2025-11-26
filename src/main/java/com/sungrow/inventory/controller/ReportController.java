package com.sungrow.inventory.controller;

import com.sungrow.inventory.dto.report.InventoryReportResponse;
import com.sungrow.inventory.dto.report.SalesReportResponse;
import com.sungrow.inventory.dto.report.SalesReportResponseTest;
import com.sungrow.inventory.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Tag(name = "Reports", description = "APIs for generating sales and inventory reports")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/sales")
    @Operation(summary = "Get sales report by date range")
    public ResponseEntity<List<SalesReportResponse>> getSalesReport(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        List<SalesReportResponse> response = reportService.getSalesReport(start, end);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/inventory")
    @Operation(summary = "Get inventory report")
    public ResponseEntity<InventoryReportResponse> getInventoryReport(
            @RequestParam(defaultValue = "10") Integer lowStockThreshold) {
        InventoryReportResponse response = reportService.getInventoryReport(lowStockThreshold);
        return ResponseEntity.ok(response);
    }
}
